package com.example.mestorage;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.Recipe;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The pattern encoder: set up a recipe with ghost items, then encode it onto a blank pattern.
 * Everything works with plain taps (tap an empty slot to pick an item from your inventory, tap a filled
 * slot to change it), so Bedrock players can use it. Java players can still click a slot with an item
 * on their cursor. Players on Bedrock get a labelled layout where every slot names itself, so it still
 * makes sense if their client draws the slots in a different arrangement.
 */
public final class EncoderGui {
    private static final String[] GRID_NAMES = {
            "Top-left", "Top-middle", "Top-right",
            "Middle-left", "Center", "Middle-right",
            "Bottom-left", "Bottom-middle", "Bottom-right"
    };

    // The small screen for one slot
    private static final int E_MINUS_64 = 9;
    private static final int E_MINUS_10 = 10;
    private static final int E_MINUS_1 = 11;
    private static final int E_ITEM = 13;
    private static final int E_PLUS_1 = 15;
    private static final int E_PLUS_10 = 16;
    private static final int E_PLUS_64 = 17;
    private static final int E_BACK = 18;
    private static final int E_CHANGE = 21;
    private static final int E_REMOVE = 23;

    private final MEStoragePlugin plugin;
    private final PickerGui picker;

    public EncoderGui(MEStoragePlugin plugin, PickerGui picker) {
        this.plugin = plugin;
        this.picker = picker;
    }

    public void open(Player player, NodeKey node) {
        EncoderLayout layout = EncoderLayout.forPlayer(player);
        EncoderHolder holder = new EncoderHolder(node, player.getWorld(), layout);
        holder.inventory = Bukkit.createInventory(holder, layout.size(), Text.plain("ME Pattern Encoder", NamedTextColor.DARK_GRAY));
        reopen(player, holder);
    }

    private void reopen(Player player, EncoderHolder holder) {
        render(holder);
        player.openInventory(holder.inventory);
    }

    private void later(Runnable action) {
        Bukkit.getScheduler().runTask(plugin, action);
    }

    // ------------------------------------------------------------------ names

    private static String inputLabel(boolean processing, int index) {
        return processing ? "Input " + (index + 1) : "Grid " + GRID_NAMES[index];
    }

    private static String outputLabel(int index) {
        return "Output " + (index + 1);
    }

    // ------------------------------------------------------------------ clicks on the main screen

    /** The event is already cancelled; we only read the cursor, never change it. */
    public void click(InventoryClickEvent event, EncoderHolder holder, Player player) {
        int rawSlot = event.getRawSlot();
        if (rawSlot < 0) return;
        ClickType click = event.getClick();
        EncoderLayout layout = holder.layout;

        if (rawSlot >= holder.inventory.getSize()) {
            // Shift-click an item in your inventory to add it to the first free input slot
            if (click.isShiftClick()) {
                ItemStack current = event.getCurrentItem();
                if (current != null && !current.getType().isAir()) {
                    addToFirstFree(holder, current);
                    render(holder);
                }
            }
            return;
        }

        if (rawSlot == layout.mode()) {
            holder.processing = !holder.processing;
        } else if (rawSlot == layout.clear()) {
            Arrays.fill(holder.grid, null);
            Arrays.fill(holder.outs, null);
        } else if (rawSlot == layout.encode()) {
            encode(player, holder);
            return;
        } else {
            int gridIndex = indexOf(layout.grid(), rawSlot);
            int outIndex = indexOf(layout.out(), rawSlot);
            if (gridIndex >= 0) {
                slotClicked(player, holder, event, false, gridIndex);
            } else if (outIndex >= 0 && holder.processing) {
                slotClicked(player, holder, event, true, outIndex);
            }
            return;
        }
        render(holder);
    }

    private static int indexOf(int[] slots, int slot) {
        for (int i = 0; i < slots.length; i++) {
            if (slots[i] == slot) return i;
        }
        return -1;
    }

    private void slotClicked(Player player, EncoderHolder holder, InventoryClickEvent event, boolean output, int index) {
        ItemStack[] array = output ? holder.outs : holder.grid;
        ItemStack cursor = event.getCursor();

        // An item on the cursor (Java): use it for this slot
        if (cursor != null && !cursor.getType().isAir()) {
            ItemStack ghost = cursor.clone();
            ghost.setAmount(1);
            array[index] = ghost;
            render(holder);
            return;
        }
        // Plain tap: pick an item for an empty slot, or edit a filled one
        if (array[index] == null) {
            later(() -> openPicker(player, holder, output, index));
        } else {
            later(() -> openEditor(player, holder, output, index));
        }
    }

    private void addToFirstFree(EncoderHolder holder, ItemStack stack) {
        ItemStack ghost = stack.clone();
        ghost.setAmount(1);
        for (int i = 0; i < holder.grid.length; i++) {
            if (holder.grid[i] == null) {
                holder.grid[i] = ghost;
                return;
            }
        }
    }

    // ------------------------------------------------------------------ item picker

    private void openPicker(Player player, EncoderHolder holder, boolean output, int index) {
        ItemStack[] array = output ? holder.outs : holder.grid;
        picker.open(player, new PickerTarget() {
            @Override
            public boolean filled() {
                return array[index] != null;
            }

            @Override
            public void set(ItemKey key) {
                array[index] = key.stack(1);
            }

            @Override
            public void clear() {
                array[index] = null;
            }

            @Override
            public void back(Player p) {
                reopen(p, holder);
            }
        });
    }

    // ------------------------------------------------------------------ slot editor

    private void openEditor(Player player, EncoderHolder holder, boolean output, int index) {
        SlotEditorHolder editor = new SlotEditorHolder(holder, output, index);
        editor.inventory = Bukkit.createInventory(editor, 27, Text.plain("Edit slot", NamedTextColor.DARK_GRAY));
        renderEditor(editor);
        player.openInventory(editor.inventory);
    }

    /** The event is already cancelled. */
    public void editorClick(InventoryClickEvent event, SlotEditorHolder editor, Player player) {
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= editor.inventory.getSize()) return;
        EncoderHolder holder = editor.encoder;
        ItemStack[] array = editor.output ? holder.outs : holder.grid;

        switch (slot) {
            case E_MINUS_64 -> adjust(holder, array[editor.index], -64);
            case E_MINUS_10 -> adjust(holder, array[editor.index], -10);
            case E_MINUS_1 -> adjust(holder, array[editor.index], -1);
            case E_PLUS_1 -> adjust(holder, array[editor.index], 1);
            case E_PLUS_10 -> adjust(holder, array[editor.index], 10);
            case E_PLUS_64 -> adjust(holder, array[editor.index], 64);
            case E_BACK -> {
                later(() -> reopen(player, holder));
                return;
            }
            case E_CHANGE -> {
                later(() -> openPicker(player, holder, editor.output, editor.index));
                return;
            }
            case E_REMOVE -> {
                array[editor.index] = null;
                later(() -> reopen(player, holder));
                return;
            }
            default -> { }
        }
        renderEditor(editor);
    }

    /** Only processing patterns have amounts; crafting patterns always use one of each. */
    private void adjust(EncoderHolder holder, ItemStack ghost, int delta) {
        if (ghost == null || !holder.processing) return;
        int max = Math.max(1, ghost.getMaxStackSize());
        ghost.setAmount(Math.max(1, Math.min(max, ghost.getAmount() + delta)));
    }

    private void renderEditor(SlotEditorHolder editor) {
        Inventory inventory = editor.inventory;
        EncoderHolder holder = editor.encoder;
        ItemStack ghost = (editor.output ? holder.outs : holder.grid)[editor.index];
        String label = editor.output ? outputLabel(editor.index) : inputLabel(holder.processing, editor.index);

        ItemStack filler = button(Material.GRAY_STAINED_GLASS_PANE, " ", NamedTextColor.GRAY);
        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItem(i, filler);
        }
        inventory.setItem(E_BACK, button(Material.ARROW, "Back", NamedTextColor.WHITE));
        inventory.setItem(E_CHANGE, button(Material.HOPPER, "Change item", NamedTextColor.AQUA,
                "Pick a different item from your inventory"));
        if (ghost == null) {
            inventory.setItem(E_ITEM, button(Material.BARRIER, label + ": empty", NamedTextColor.RED));
            return;
        }

        inventory.setItem(E_ITEM, ghostIcon(ghost, label, holder.processing, true));
        inventory.setItem(E_REMOVE, button(Material.BARRIER, "Remove from pattern", NamedTextColor.RED));
        if (holder.processing) {
            inventory.setItem(E_MINUS_64, button(Material.RED_STAINED_GLASS_PANE, "-64", NamedTextColor.RED));
            inventory.setItem(E_MINUS_10, button(Material.RED_STAINED_GLASS_PANE, "-10", NamedTextColor.RED));
            inventory.setItem(E_MINUS_1, button(Material.RED_STAINED_GLASS_PANE, "-1", NamedTextColor.RED));
            inventory.setItem(E_PLUS_1, button(Material.LIME_STAINED_GLASS_PANE, "+1", NamedTextColor.GREEN));
            inventory.setItem(E_PLUS_10, button(Material.LIME_STAINED_GLASS_PANE, "+10", NamedTextColor.GREEN));
            inventory.setItem(E_PLUS_64, button(Material.LIME_STAINED_GLASS_PANE, "+64", NamedTextColor.GREEN));
        }
    }

    // ------------------------------------------------------------------ encoding

    private void encode(Player player, EncoderHolder holder) {
        Pattern pattern;
        if (!holder.processing) {
            ItemStack result = computeResult(holder);
            if (result == null) {
                player.sendMessage(Text.plain("That isn't a valid crafting recipe.", NamedTextColor.RED));
                return;
            }
            pattern = new Pattern(false, merge(holder.grid),
                    List.of(new Pattern.Part(ItemKey.of(result), Math.max(1, result.getAmount()))));
        } else {
            List<Pattern.Part> inputs = merge(holder.grid);
            List<Pattern.Part> outputs = merge(holder.outs);
            if (inputs.isEmpty() || outputs.isEmpty()) {
                player.sendMessage(Text.plain("A processing pattern needs at least one input and one output.", NamedTextColor.RED));
                return;
            }
            pattern = new Pattern(true, inputs, outputs);
        }

        PlayerInventory inventory = player.getInventory();
        int blankSlot = -1;
        for (int i = 0; i < 36; i++) {
            if (MEItems.isBlankPattern(inventory.getItem(i))) {
                blankSlot = i;
                break;
            }
        }
        if (blankSlot < 0) {
            player.sendMessage(Text.plain("You need a blank pattern in your inventory.", NamedTextColor.RED));
            return;
        }
        ItemStack blank = inventory.getItem(blankSlot);
        if (blank.getAmount() <= 1) {
            inventory.setItem(blankSlot, null);
        } else {
            blank.setAmount(blank.getAmount() - 1);
            inventory.setItem(blankSlot, blank);
        }
        for (ItemStack leftover : inventory.addItem(pattern.toItem()).values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), leftover);
        }
        player.sendMessage(Text.plain("Pattern encoded.", NamedTextColor.GREEN));
    }

    /** Combines ghost items of the same type into one part each. */
    private static List<Pattern.Part> merge(ItemStack[] ghosts) {
        Map<ItemKey, Integer> merged = new LinkedHashMap<>();
        for (ItemStack ghost : ghosts) {
            if (ghost == null || ghost.getType().isAir()) continue;
            merged.merge(ItemKey.of(ghost), Math.max(1, ghost.getAmount()), Integer::sum);
        }
        List<Pattern.Part> parts = new ArrayList<>();
        for (Map.Entry<ItemKey, Integer> entry : merged.entrySet()) {
            parts.add(new Pattern.Part(entry.getKey(), entry.getValue()));
        }
        return parts;
    }

    /** The result of the recipe in the 3x3 grid, or null. */
    private static ItemStack computeResult(EncoderHolder holder) {
        ItemStack[] matrix = new ItemStack[9];
        boolean any = false;
        for (int i = 0; i < 9; i++) {
            if (holder.grid[i] == null) {
                matrix[i] = new ItemStack(Material.AIR);
            } else {
                matrix[i] = holder.grid[i].clone();
                any = true;
            }
        }
        if (!any) return null;
        try {
            Recipe recipe = Bukkit.getCraftingRecipe(matrix, holder.world);
            return recipe == null ? null : recipe.getResult().clone();
        } catch (RuntimeException ex) {
            return null;
        }
    }

    // ------------------------------------------------------------------ drawing

    private void render(EncoderHolder holder) {
        Inventory inventory = holder.inventory;
        EncoderLayout layout = holder.layout;
        boolean labelled = layout.labelled();

        ItemStack filler = button(Material.GRAY_STAINED_GLASS_PANE, " ", NamedTextColor.GRAY);
        for (int i = 0; i < inventory.getSize(); i++) {
            inventory.setItem(i, filler);
        }

        // Empty slots show a placeholder: Bedrock sends nothing when you tap a truly empty slot
        for (int i = 0; i < 9; i++) {
            ItemStack ghost = holder.grid[i];
            String label = inputLabel(holder.processing, i);
            inventory.setItem(layout.grid()[i], ghost == null
                    ? placeholder(label, labelled)
                    : ghostIcon(ghost, label, holder.processing, labelled));
        }
        if (holder.processing) {
            for (int i = 0; i < 3; i++) {
                ItemStack ghost = holder.outs[i];
                String label = outputLabel(i);
                inventory.setItem(layout.out()[i], ghost == null
                        ? placeholder(label, labelled)
                        : ghostIcon(ghost, label, true, labelled));
            }
        } else {
            holder.result = computeResult(holder);
            ItemStack shown;
            if (holder.result == null) {
                shown = button(Material.LIGHT_GRAY_STAINED_GLASS_PANE, "Result: no recipe", NamedTextColor.GRAY,
                        "Fill the grid with a valid recipe");
            } else {
                shown = labelled ? ghostIcon(holder.result, "Result", true, true) : holder.result.clone();
            }
            inventory.setItem(layout.out()[1], shown);
        }

        inventory.setItem(layout.arrow(), button(Material.ARROW, holder.processing ? "Outputs follow" : "Result follows",
                NamedTextColor.WHITE));
        inventory.setItem(layout.mode(), button(Material.COMPARATOR,
                "Mode: " + (holder.processing ? "Processing (machines)" : "Crafting (crafting table)"),
                NamedTextColor.YELLOW, "Click to switch"));
        inventory.setItem(layout.clear(), button(Material.BARRIER, "Clear", NamedTextColor.RED));
        List<String> help = new ArrayList<>();
        help.add("Uses 1 blank pattern from your inventory");
        help.add("Tap a slot to pick an item from your inventory");
        help.add(holder.processing ? "Tap a filled slot to change its amount" : "Tap a filled slot to change or remove it");
        inventory.setItem(layout.encode(), button(Material.EMERALD_BLOCK, "Encode pattern", NamedTextColor.GREEN,
                help.toArray(new String[0])));
    }

    private static ItemStack placeholder(String label, boolean labelled) {
        return button(Material.LIGHT_GRAY_STAINED_GLASS_PANE, labelled ? label + ": empty" : label,
                NamedTextColor.GRAY, "Click to pick an item");
    }

    /**
     * A ghost item as shown on screen. On the labelled layout its name also says which slot it is
     * ("Grid Top-left: Iron Ingot"), so it still makes sense if the client shows slots in another order.
     */
    private static ItemStack ghostIcon(ItemStack ghost, String label, boolean showAmount, boolean labelled) {
        ItemStack icon = ghost.clone();
        ItemMeta meta = icon.getItemMeta();
        if (meta != null) {
            if (labelled) {
                String name = label + ": " + ItemKey.of(ghost).label();
                if (showAmount && ghost.getAmount() > 1) {
                    name += " x" + ghost.getAmount();
                }
                meta.displayName(Text.plain(name, NamedTextColor.YELLOW));
            }
            List<Component> lore = meta.lore() == null ? new ArrayList<>() : new ArrayList<>(meta.lore());
            lore.add(Component.empty());
            if (showAmount) {
                lore.add(Text.plain("Amount: " + ghost.getAmount(), NamedTextColor.YELLOW));
            }
            lore.add(Text.plain("Click to edit", NamedTextColor.DARK_GRAY));
            meta.lore(lore);
            icon.setItemMeta(meta);
        }
        return icon;
    }

    private static ItemStack button(Material material, String name, NamedTextColor color, String... lines) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Text.plain(name, color));
        if (lines.length > 0) {
            List<Component> lore = new ArrayList<>();
            for (String line : lines) {
                lore.add(Text.plain(line, NamedTextColor.GRAY));
            }
            meta.lore(lore);
        }
        stack.setItemMeta(meta);
        return stack;
    }
}
