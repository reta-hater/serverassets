package com.example.mestorage;

import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** All blocks that are connected to each other. Built on demand by {@link NetworkManager}. */
public final class Network {

    /** Told whenever items are stored in the network (used to detect finished machine crafts). */
    public interface InsertListener {
        void inserted(Network network, ItemKey key, int amount);
    }

    private final Set<NodeKey> members;
    private final List<DriveNode> drives;
    private final List<ProviderNode> providers;
    private final InsertListener listener;

    Network(Set<NodeKey> members, List<DriveNode> drives, List<ProviderNode> providers, InsertListener listener) {
        this.members = members;
        this.drives = drives;
        this.providers = providers;
        this.listener = listener;
    }

    public boolean contains(NodeKey key) {
        return members.contains(key);
    }

    public List<DriveNode> drives() {
        return drives;
    }

    public List<ProviderNode> providers() {
        return providers;
    }

    /** Stores items in the network; returns how many were accepted. */
    public int insert(ItemKey key, int amount) {
        return insert(key, amount, true);
    }

    public int insert(ItemKey key, int amount, boolean notify) {
        int remaining = amount;
        // Pass 0 prefers cells that already hold this item, pass 1 uses any cell with room
        for (int pass = 0; pass < 2 && remaining > 0; pass++) {
            for (DriveNode drive : drives) {
                for (int slot = 0; slot < DriveNode.SLOTS && remaining > 0; slot++) {
                    CellStorage cell = drive.cell(slot);
                    if (cell == null) continue;
                    if (pass == 0 && !cell.has(key)) continue;
                    int accepted = cell.insert(key, remaining);
                    if (accepted > 0) {
                        drive.commit(slot, cell);
                        remaining -= accepted;
                    }
                }
            }
        }
        int accepted = amount - remaining;
        if (notify && accepted > 0 && listener != null) {
            listener.inserted(this, key, accepted);
        }
        return accepted;
    }

    /** Takes items out of the network; returns how many were taken. */
    public int extract(ItemKey key, int amount) {
        int remaining = amount;
        for (DriveNode drive : drives) {
            for (int slot = 0; slot < DriveNode.SLOTS && remaining > 0; slot++) {
                CellStorage cell = drive.cell(slot);
                if (cell == null || !cell.has(key)) continue;
                int taken = cell.extract(key, remaining);
                if (taken > 0) {
                    drive.commit(slot, cell);
                    remaining -= taken;
                }
            }
        }
        return amount - remaining;
    }

    /** How many of this item the network holds. */
    public long count(ItemKey key) {
        long total = 0;
        for (DriveNode drive : drives) {
            for (int slot = 0; slot < DriveNode.SLOTS; slot++) {
                CellStorage cell = drive.cell(slot);
                if (cell != null && cell.has(key)) {
                    total += cell.contents().getOrDefault(key, 0L);
                }
            }
        }
        return total;
    }

    /** Inserts a stack; returns whatever didn't fit, or null if everything was stored. */
    public ItemStack insertStack(ItemStack stack) {
        return insertStack(stack, true);
    }

    public ItemStack insertStack(ItemStack stack, boolean notify) {
        if (stack == null || stack.getType().isAir()) return null;
        if (MEItems.isCell(stack)) return stack; // cells can't be stored inside cells
        int amount = stack.getAmount();
        int accepted = insert(ItemKey.of(stack), amount, notify);
        if (accepted >= amount) return null;
        ItemStack rest = stack.clone();
        rest.setAmount(amount - accepted);
        return rest;
    }

    /** Extracts up to {@code amount} items as a stack, or null if none are available. */
    public ItemStack extractStack(ItemKey key, int amount) {
        int taken = extract(key, amount);
        return taken <= 0 ? null : key.stack(taken);
    }

    /** Everything stored in the network, merged across all cells. */
    public Map<ItemKey, Long> snapshot() {
        Map<ItemKey, Long> out = new HashMap<>();
        for (DriveNode drive : drives) {
            for (int slot = 0; slot < DriveNode.SLOTS; slot++) {
                CellStorage cell = drive.cell(slot);
                if (cell == null) continue;
                for (Map.Entry<ItemKey, Long> entry : cell.contents().entrySet()) {
                    out.merge(entry.getKey(), entry.getValue(), Long::sum);
                }
            }
        }
        return out;
    }

    /** {used items, total capacity, number of cells}. */
    public long[] stats() {
        long used = 0;
        long capacity = 0;
        long cells = 0;
        for (DriveNode drive : drives) {
            for (int slot = 0; slot < DriveNode.SLOTS; slot++) {
                CellStorage cell = drive.cell(slot);
                if (cell == null) continue;
                used += cell.used();
                capacity += cell.capacity();
                cells++;
            }
        }
        return new long[] {used, capacity, cells};
    }

    /** Every item some pattern in this network can produce, with the pattern used to make it. */
    public Map<ItemKey, Pattern> craftables() {
        Map<ItemKey, Pattern> out = new LinkedHashMap<>();
        for (ProviderNode provider : providers) {
            for (int slot = 0; slot < ProviderNode.SLOTS; slot++) {
                Pattern pattern = provider.pattern(slot);
                if (pattern == null) continue;
                for (Pattern.Part part : pattern.outputs) {
                    out.putIfAbsent(part.key(), pattern);
                }
            }
        }
        return out;
    }
}
