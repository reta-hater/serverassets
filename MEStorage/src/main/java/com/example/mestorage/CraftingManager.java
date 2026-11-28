package com.example.mestorage;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.BlastingRecipe;
import org.bukkit.inventory.CookingRecipe;
import org.bukkit.inventory.FurnaceRecipe;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.RecipeChoice;
import org.bukkit.inventory.SmokingRecipe;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Plans and runs crafting jobs. Ingredients are taken from the network just before each craft, so
 * nothing is ever held "inside" a job and cancelling can't lose items.
 */
public final class CraftingManager implements Runnable {

    /** One pattern that has to be run a number of times. */
    public static final class Step {
        public final Pattern pattern;
        public final int total;
        public int remaining;
        /** Machine steps: output items we're still waiting for. */
        public int awaiting;
        public String blocked;
        /** Round robin: the machine that gets the next craft is searched from here. */
        int cursor;
        /** The providers this step has pushed ingredients through (used to tell which are busy). */
        final Set<NodeKey> usedProviders = new HashSet<>();

        Step(Pattern pattern, int crafts) {
            this.pattern = pattern;
            this.total = crafts;
            this.remaining = crafts;
        }

        public boolean done() {
            return remaining <= 0 && awaiting <= 0;
        }

        /** Crafts finished so far. */
        public int finished() {
            int perCraft = Math.max(1, pattern.outputs.get(0).amount());
            int pending = awaiting <= 0 ? 0 : (awaiting + perCraft - 1) / perCraft;
            return Math.max(0, total - remaining - pending);
        }
    }

    public static final class Job {
        public final UUID owner;
        public final String ownerName;
        public final NodeKey origin;
        public final ItemKey target;
        public final int amount;
        public final List<Step> steps;
        public boolean cancelled;

        Job(UUID owner, String ownerName, NodeKey origin, ItemKey target, int amount, List<Step> steps) {
            this.owner = owner;
            this.ownerName = ownerName;
            this.origin = origin;
            this.target = target;
            this.amount = amount;
            this.steps = steps;
        }

        public String status() {
            for (Step step : steps) {
                if (!step.done() && step.blocked != null) return step.blocked;
            }
            return "Working";
        }

        public int percent() {
            long total = 0;
            long done = 0;
            for (Step step : steps) {
                total += step.total;
                done += step.finished();
            }
            return total <= 0 ? 100 : (int) (done * 100 / total);
        }
    }

    public static final class Plan {
        public final List<Step> steps = new ArrayList<>();
        public final Map<ItemKey, Long> missing = new LinkedHashMap<>();
    }

    private final NetworkManager manager;
    private final List<Job> jobs = new ArrayList<>();

    public CraftingManager(NetworkManager manager) {
        this.manager = manager;
    }

    // ------------------------------------------------------------------ planning

    /** Works out which patterns to run, and what is missing, to craft {@code amount} of the target. */
    public Plan plan(Network network, ItemKey target, int amount) {
        Plan plan = new Plan();
        Map<ItemKey, Pattern> patterns = network.craftables();
        Map<ItemKey, Long> available = new LinkedHashMap<>(network.snapshot());
        LinkedHashMap<Pattern, Integer> crafts = new LinkedHashMap<>();
        resolve(target, amount, true, patterns, available, crafts, plan.missing, new ArrayDeque<>());
        for (Map.Entry<Pattern, Integer> entry : crafts.entrySet()) {
            plan.steps.add(new Step(entry.getKey(), entry.getValue()));
        }
        return plan;
    }

    private void resolve(ItemKey key, long amount, boolean forceCraft, Map<ItemKey, Pattern> patterns,
                         Map<ItemKey, Long> available, LinkedHashMap<Pattern, Integer> crafts,
                         Map<ItemKey, Long> missing, Deque<Pattern> path) {
        long need = amount;
        if (!forceCraft) {
            long have = available.getOrDefault(key, 0L);
            long use = Math.min(have, amount);
            if (use > 0) available.put(key, have - use);
            need = amount - use;
        }
        if (need <= 0) return;

        Pattern pattern = patterns.get(key);
        if (pattern == null || path.contains(pattern) || path.size() >= 16) {
            missing.merge(key, need, Long::sum);
            return;
        }
        int perCraft = Math.max(1, pattern.outputAmount(key));
        long count = (need + perCraft - 1) / perCraft;

        path.push(pattern);
        for (Pattern.Part input : pattern.inputs) {
            resolve(input.key(), input.amount() * count, false, patterns, available, crafts, missing, path);
        }
        path.pop();

        crafts.merge(pattern, (int) Math.min(count, (long) Integer.MAX_VALUE), Integer::sum);
        // Anything the crafts make beyond what was needed ends up in storage and can be reused
        for (Pattern.Part output : pattern.outputs) {
            long produced = (long) output.amount() * count;
            if (output.key().equals(key)) produced -= need;
            if (produced > 0) available.merge(output.key(), produced, Long::sum);
        }
    }

    public Job start(Player owner, NodeKey origin, ItemKey target, int amount, Plan plan) {
        Job job = new Job(owner.getUniqueId(), owner.getName(), origin, target, amount, plan.steps);
        jobs.add(job);
        return job;
    }

    public List<Job> jobsFor(Network network) {
        List<Job> out = new ArrayList<>();
        for (Job job : jobs) {
            if (!job.cancelled && network.contains(job.origin)) out.add(job);
        }
        return out;
    }

    public void cancel(Job job) {
        job.cancelled = true;
    }

    // ------------------------------------------------------------------ running

    @Override
    public void run() {
        collectFromFurnaces();

        for (Iterator<Job> it = jobs.iterator(); it.hasNext();) {
            Job job = it.next();
            if (job.cancelled) {
                it.remove();
                continue;
            }
            Network network = manager.networkOf(job.origin);
            if (network == null) {
                tell(job, "Crafting cancelled: the network was removed.", NamedTextColor.RED);
                it.remove();
                continue;
            }
            boolean finished = true;
            for (Step step : job.steps) {
                if (step.done()) continue;
                finished = false;
                step.blocked = null;
                if (step.remaining > 0) {
                    if (step.pattern.processing) {
                        dispatchProcessing(network, step);
                    } else {
                        craftVirtual(network, job, step);
                    }
                }
            }
            if (finished) {
                tell(job, "Crafting finished: " + job.amount + "x " + job.target.label(), NamedTextColor.GREEN);
                it.remove();
            }
        }
    }

    private void tell(Job job, String message, NamedTextColor color) {
        Player player = Bukkit.getPlayer(job.owner);
        if (player != null) {
            player.sendMessage(Text.plain(message, color));
        }
    }

    /** Items arriving in the network count as results of machine steps that are waiting for them. */
    public void onInserted(Network network, ItemKey key, int amount) {
        int left = amount;
        for (Job job : jobs) {
            if (job.cancelled || !network.contains(job.origin)) continue;
            for (Step step : job.steps) {
                if (left <= 0) return;
                if (!step.pattern.processing || step.awaiting <= 0) continue;
                if (!step.pattern.outputs.get(0).key().equals(key)) continue;
                int claimed = Math.min(left, step.awaiting);
                step.awaiting -= claimed;
                left -= claimed;
            }
        }
    }

    // ------------------------------------------------------------------ crafting-table style steps

    private void craftVirtual(Network network, Job job, Step step) {
        List<Pattern.Part> inputs = step.pattern.inputs;
        int budget = Math.min(step.remaining, Settings.craftsPerRun);
        for (int i = 0; i < budget; i++) {
            if (!takeInputs(network, step, inputs)) return;

            for (Pattern.Part output : step.pattern.outputs) {
                deliver(network, job.origin, output.key(), output.amount());
            }
            for (Pattern.Part input : inputs) {
                Material left = remainder(input.key().type());
                if (left != null) {
                    deliver(network, job.origin, ItemKey.of(new ItemStack(left)), input.amount());
                }
            }
            step.remaining--;
        }
    }

    /** Removes one craft's worth of ingredients, or removes nothing and records what is missing. */
    private boolean takeInputs(Network network, Step step, List<Pattern.Part> inputs) {
        for (Pattern.Part input : inputs) {
            if (network.count(input.key()) < input.amount()) {
                step.blocked = "Waiting for " + input.key().label();
                return false;
            }
        }
        int[] taken = new int[inputs.size()];
        boolean failed = false;
        for (int i = 0; i < inputs.size(); i++) {
            Pattern.Part input = inputs.get(i);
            taken[i] = network.extract(input.key(), input.amount());
            if (taken[i] < input.amount()) {
                failed = true;
                break;
            }
        }
        if (failed) {
            for (int i = 0; i < inputs.size(); i++) {
                if (taken[i] > 0) network.insert(inputs.get(i).key(), taken[i], false);
            }
            step.blocked = "Waiting for ingredients";
            return false;
        }
        return true;
    }

    /** Puts items into the network; anything that doesn't fit is dropped at the terminal. */
    private void deliver(Network network, NodeKey origin, ItemKey key, int amount) {
        int rest = amount - network.insert(key, amount, false);
        if (rest <= 0) return;
        Location loc = origin.center();
        if (loc == null) return;
        while (rest > 0) {
            int part = Math.min(rest, key.maxStack());
            loc.getWorld().dropItemNaturally(loc, key.stack(part));
            rest -= part;
        }
    }

    private static Material remainder(Material material) {
        return switch (material) {
            case MILK_BUCKET -> Material.BUCKET;
            case HONEY_BOTTLE, LINGERING_POTION -> Material.GLASS_BOTTLE;
            default -> null;
        };
    }

    // ------------------------------------------------------------------ machine steps

    private void dispatchProcessing(Network network, Step step) {
        List<ProviderNode> holders = findProviders(network, step.pattern);
        if (holders.isEmpty()) {
            step.blocked = "Pattern is no longer in a provider";
            return;
        }
        if (step.awaiting >= Settings.maxInFlight) return; // plenty already cooking

        // Providers holding the same pattern share the work. A provider that is busy with a different
        // craft is left alone, unless every provider (or every machine) is busy.
        List<NodeKey> free = new ArrayList<>();
        List<NodeKey> all = new ArrayList<>();
        for (ProviderNode holder : holders) {
            all.add(holder.key);
            if (!busyWithOtherCraft(step, holder.key)) free.add(holder.key);
        }
        List<Target> targets = free.isEmpty() ? List.of() : suitableTargets(free, step.pattern);
        if (targets.isEmpty() && free.size() < all.size()) {
            targets = suitableTargets(all, step.pattern);
        }
        if (targets.isEmpty()) {
            step.blocked = "No suitable machine is connected to the provider or its subnet";
            return;
        }

        List<Pattern.Part> inputs = step.pattern.inputs;
        Pattern.Part primary = step.pattern.outputs.get(0);
        int budget = Math.min(step.remaining, Settings.craftsPerRun);
        for (int i = 0; i < budget && step.awaiting < Settings.maxInFlight; i++) {
            // Round robin: give crafts to the machines in turn, skipping any that can't take one right now
            Target target = null;
            List<Placement> placements = null;
            for (int k = 0; k < targets.size(); k++) {
                int index = (step.cursor + k) % targets.size();
                List<Placement> plan = placementsFor(targets.get(index).inventory(), inputs);
                if (plan != null) {
                    target = targets.get(index);
                    placements = plan;
                    step.cursor = index + 1;
                    break;
                }
            }
            if (target == null) {
                step.blocked = "Machines are full";
                return;
            }
            List<Pattern.Part> toTake = new ArrayList<>();
            for (Placement placement : placements) {
                toTake.add(placement.part());
            }
            if (!takeInputs(network, step, toTake)) return;

            for (Placement placement : placements) {
                push(network, target.inventory(), placement.part().key(), placement.part().amount(), placement.slot());
            }
            step.usedProviders.add(target.provider());
            step.remaining--;
            step.awaiting += primary.amount();
        }
    }

    /** Whether a different (unfinished) machine craft is currently using this provider. */
    private boolean busyWithOtherCraft(Step self, NodeKey provider) {
        for (Job job : jobs) {
            if (job.cancelled) continue;
            for (Step other : job.steps) {
                if (other == self || !other.pattern.processing || other.done()) continue;
                if (other.pattern.equals(self.pattern)) continue;
                if (other.usedProviders.contains(provider)) return true;
            }
        }
        return false;
    }

    /**
     * The machines a pattern may be pushed into, through any of the given providers (each reaches the
     * machines touching it and those on its subnet). A cooking pattern (something a furnace, blast furnace
     * or smoker makes) only goes to a furnace that can make it; any other processing pattern goes to plain
     * containers (chests, barrels, hoppers...), never into furnaces. A machine reachable from several
     * providers is only listed once.
     */
    private List<Target> suitableTargets(List<NodeKey> providers, Pattern pattern) {
        List<Target> out = new ArrayList<>();
        Set<NodeKey> seen = new HashSet<>();
        boolean cookingPattern = isCookingPattern(pattern);
        int[] slots = cookingPattern ? furnaceSlots(pattern.inputs) : null;
        for (NodeKey provider : providers) {
            for (Target target : targets(provider)) {
                if (!seen.add(target.position())) continue;
                boolean furnace = BusTicker.isFurnace(target.inventory());
                if (cookingPattern) {
                    if (furnace && cooks(target.inventory().getType(), smeltInput(pattern.inputs, slots),
                            pattern.outputs.get(0).key().type())) {
                        out.add(target);
                    }
                } else if (!furnace) {
                    out.add(target);
                }
            }
        }
        return out;
    }

    /** Every provider in the network that holds this pattern. */
    private List<ProviderNode> findProviders(Network network, Pattern pattern) {
        List<ProviderNode> out = new ArrayList<>();
        for (ProviderNode provider : network.providers()) {
            for (int slot = 0; slot < ProviderNode.SLOTS; slot++) {
                if (pattern.equals(provider.pattern(slot))) {
                    out.add(provider);
                    break;
                }
            }
        }
        return out;
    }

    /** A machine container, where it is, and the provider it was reached through. */
    private record Target(NodeKey position, NodeKey provider, Inventory inventory) {}

    /**
     * Containers a provider can use: the ones touching it, plus the ones touching any processing port
     * on a subnet connected to it.
     */
    private List<Target> targets(NodeKey provider) {
        List<Target> out = new ArrayList<>();
        World world = Bukkit.getWorld(provider.world());
        if (world == null) return out;
        Set<NodeKey> seen = new HashSet<>();
        addContainersAround(world, provider, provider, out, seen);
        for (NodeKey port : manager.subnetPorts(provider)) {
            addContainersAround(world, port, provider, out, seen);
        }
        return out;
    }

    private void addContainersAround(World world, NodeKey origin, NodeKey provider, List<Target> out, Set<NodeKey> seen) {
        for (NodeKey neighbor : origin.neighbors()) {
            if (manager.get(neighbor) != null) continue;
            if (!world.isChunkLoaded(neighbor.x() >> 4, neighbor.z() >> 4)) continue;
            if (!seen.add(neighbor)) continue;
            Inventory inventory = BusTicker.containerInventory(world.getBlockAt(neighbor.x(), neighbor.y(), neighbor.z()));
            if (inventory != null) out.add(new Target(neighbor, provider, inventory));
        }
    }

    /** Whether the whole set of inputs can be pushed into this container right now. */
    private static boolean fits(Inventory inventory, List<Pattern.Part> inputs) {
        ItemStack[] contents = inventory.getContents();
        ItemStack[] types = new ItemStack[contents.length];
        int[] amounts = new int[contents.length];
        for (int i = 0; i < contents.length; i++) {
            if (contents[i] != null && !contents[i].getType().isAir()) {
                types[i] = contents[i];
                amounts[i] = contents[i].getAmount();
            }
        }
        for (Pattern.Part input : inputs) {
            int remaining = input.amount();
            int max = input.key().maxStack();
            for (int i = 0; i < types.length && remaining > 0; i++) {
                if (types[i] != null && input.key().matches(types[i]) && amounts[i] < max) {
                    int moved = Math.min(max - amounts[i], remaining);
                    amounts[i] += moved;
                    remaining -= moved;
                }
            }
            for (int i = 0; i < types.length && remaining > 0; i++) {
                if (types[i] == null) {
                    types[i] = input.key().stack(1);
                    amounts[i] = Math.min(max, remaining);
                    remaining -= amounts[i];
                }
            }
            if (remaining > 0) return false;
        }
        return true;
    }

    /** One item type to put into a specific slot (-1 = any slot) of a container. */
    private record Placement(Pattern.Part part, int slot) {}

    /**
     * What to push where in this container for one craft, or null if it can't take a craft right now.
     * For furnaces the item to smelt goes in slot 0 and the fuel in slot 1. If the furnace already holds
     * some other fuel, the fuel input is skipped so the old fuel burns first (it never blocks the craft).
     */
    private static List<Placement> placementsFor(Inventory inventory, List<Pattern.Part> inputs) {
        List<Placement> out = new ArrayList<>();
        if (!BusTicker.isFurnace(inventory)) {
            if (!fits(inventory, inputs)) return null;
            for (Pattern.Part input : inputs) {
                out.add(new Placement(input, -1));
            }
            return out;
        }

        int[] slots = furnaceSlots(inputs);
        if (slots == null) return null;
        for (int i = 0; i < inputs.size(); i++) {
            Pattern.Part input = inputs.get(i);
            int slot = slots[i];
            ItemStack current = inventory.getItem(slot);
            boolean occupied = current != null && !current.getType().isAir();
            if (slot == 1 && occupied && !input.key().matches(current) && current.getType().isFuel()) {
                continue;
            }
            int max = input.key().maxStack();
            if (!occupied) {
                if (input.amount() > max) return null;
            } else if (!input.key().matches(current) || current.getAmount() + input.amount() > max) {
                return null;
            }
            out.add(new Placement(input, slot));
        }
        return out;
    }

    /**
     * Which furnace slot each input goes into: 0 = item to smelt, 1 = fuel. A single input is the item to
     * smelt. With two inputs, the one with a smelting recipe is the item to smelt; otherwise the one that
     * burns is the fuel; if that is still unclear, the first input is the item and the second the fuel.
     * Returns null if it can't be a furnace recipe.
     */
    private static int[] furnaceSlots(List<Pattern.Part> inputs) {
        if (inputs.size() == 1) return new int[] {0};
        if (inputs.size() != 2) return null;
        Material first = inputs.get(0).key().type();
        Material second = inputs.get(1).key().type();

        boolean firstSmelts = isSmeltable(first);
        boolean secondSmelts = isSmeltable(second);
        if (firstSmelts != secondSmelts) return firstSmelts ? new int[] {0, 1} : new int[] {1, 0};

        boolean firstFuel = first.isFuel();
        boolean secondFuel = second.isFuel();
        if (firstFuel != secondFuel) return firstFuel ? new int[] {1, 0} : new int[] {0, 1};
        return new int[] {0, 1};
    }

    /** One smelting recipe: which machine type makes the result from any of the inputs. */
    private record Cooking(InventoryType machine, Set<Material> inputs, Material result) {}

    private static List<Cooking> cookingRecipes;

    private static List<Cooking> cooking() {
        if (cookingRecipes == null) {
            List<Cooking> found = new ArrayList<>();
            Iterator<Recipe> recipes = Bukkit.recipeIterator();
            while (recipes.hasNext()) {
                Recipe recipe = recipes.next();
                if (!(recipe instanceof CookingRecipe<?> cookingRecipe)) continue;
                InventoryType machine;
                if (recipe instanceof BlastingRecipe) {
                    machine = InventoryType.BLAST_FURNACE;
                } else if (recipe instanceof SmokingRecipe) {
                    machine = InventoryType.SMOKER;
                } else if (recipe instanceof FurnaceRecipe) {
                    machine = InventoryType.FURNACE;
                } else {
                    continue; // campfire recipes
                }
                Set<Material> inputs = new HashSet<>();
                RecipeChoice choice = cookingRecipe.getInputChoice();
                if (choice instanceof RecipeChoice.MaterialChoice materials) {
                    inputs.addAll(materials.getChoices());
                } else if (choice instanceof RecipeChoice.ExactChoice exact) {
                    for (ItemStack stack : exact.getChoices()) {
                        inputs.add(stack.getType());
                    }
                }
                found.add(new Cooking(machine, inputs, cookingRecipe.getResult().getType()));
            }
            cookingRecipes = found;
        }
        return cookingRecipes;
    }

    /** Whether any furnace-type recipe accepts the material as its input. */
    private static boolean isSmeltable(Material material) {
        for (Cooking recipe : cooking()) {
            if (recipe.inputs().contains(material)) return true;
        }
        return false;
    }

    /** Whether this type of furnace can turn the input into the output. */
    private static boolean cooks(InventoryType machine, Material input, Material output) {
        for (Cooking recipe : cooking()) {
            if (recipe.machine() == machine && recipe.result() == output && recipe.inputs().contains(input)) return true;
        }
        return false;
    }

    /** A processing pattern that some furnace-type machine makes (so it must go to a furnace). */
    private static boolean isCookingPattern(Pattern pattern) {
        int[] slots = furnaceSlots(pattern.inputs);
        if (slots == null) return false;
        Material input = smeltInput(pattern.inputs, slots);
        Material output = pattern.outputs.get(0).key().type();
        for (Cooking recipe : cooking()) {
            if (recipe.result() == output && recipe.inputs().contains(input)) return true;
        }
        return false;
    }

    private static Material smeltInput(List<Pattern.Part> inputs, int[] slots) {
        for (int i = 0; i < inputs.size(); i++) {
            if (slots[i] == 0) return inputs.get(i).key().type();
        }
        return inputs.get(0).key().type();
    }

    /** furnaceSlot is the slot to fill in a furnace, or -1 for any other container. */
    private static void push(Network network, Inventory inventory, ItemKey key, int amount, int furnaceSlot) {
        if (furnaceSlot >= 0) {
            ItemStack current = inventory.getItem(furnaceSlot);
            if (current == null || current.getType().isAir()) {
                inventory.setItem(furnaceSlot, key.stack(amount));
            } else {
                current.setAmount(current.getAmount() + amount);
                inventory.setItem(furnaceSlot, current);
            }
        } else {
            // fits() checked there is room, but never lose items if something changed: put leftovers back
            for (ItemStack rest : inventory.addItem(key.stack(amount)).values()) {
                network.insert(key, rest.getAmount(), false);
            }
        }
    }

    /** Furnaces touching a provider hand their finished items straight to the network. */
    private void collectFromFurnaces() {
        for (Node node : new ArrayList<>(manager.all())) {
            if (!(node instanceof ProviderNode)) continue;
            World world = Bukkit.getWorld(node.key.world());
            if (world == null || !world.isChunkLoaded(node.key.x() >> 4, node.key.z() >> 4)) continue;
            Network network = manager.networkOf(node.key);
            if (network == null || network.drives().isEmpty()) continue;

            for (Target target : targets(node.key)) {
                Inventory inventory = target.inventory();
                if (!BusTicker.isFurnace(inventory)) continue;
                moveToNetwork(network, inventory, 2);
                // A burnt lava bucket leaves an empty bucket in the fuel slot, which would block new fuel
                ItemStack fuelSlot = inventory.getItem(1);
                if (fuelSlot != null && fuelSlot.getType() == Material.BUCKET) {
                    moveToNetwork(network, inventory, 1);
                }
            }
        }
    }

    private static void moveToNetwork(Network network, Inventory inventory, int slot) {
        ItemStack item = inventory.getItem(slot);
        if (item == null || item.getType().isAir()) return;
        ItemStack rest = network.insertStack(item.clone());
        int moved = item.getAmount() - (rest == null ? 0 : rest.getAmount());
        if (moved <= 0) return;
        if (moved >= item.getAmount()) {
            inventory.setItem(slot, null);
        } else {
            item.setAmount(item.getAmount() - moved);
            inventory.setItem(slot, item);
        }
    }
}
