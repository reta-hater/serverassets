package com.example.mestorage;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Container;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;

/** Runs import and export buses against the containers next to them. */
public final class BusTicker implements Runnable {
    private final NetworkManager manager;

    public BusTicker(NetworkManager manager) {
        this.manager = manager;
    }

    @Override
    public void run() {
        for (Node node : new ArrayList<>(manager.all())) {
            if (!(node instanceof BusNode bus)) continue;
            World world = Bukkit.getWorld(node.key.world());
            if (world == null || !world.isChunkLoaded(node.key.x() >> 4, node.key.z() >> 4)) continue;

            Network network = manager.networkOf(node.key);
            if (network == null || network.drives().isEmpty()) continue;

            for (NodeKey neighbor : node.key.neighbors()) {
                if (manager.get(neighbor) != null) continue; // part of the network, not a target
                if (!world.isChunkLoaded(neighbor.x() >> 4, neighbor.z() >> 4)) continue;
                Block block = world.getBlockAt(neighbor.x(), neighbor.y(), neighbor.z());
                Inventory inventory = containerInventory(block);
                if (inventory == null) continue;

                if (bus.type == NodeType.IMPORT_BUS) {
                    doImport(network, bus, inventory);
                } else {
                    doExport(network, bus, inventory, block);
                }
            }
        }
    }

    public static Inventory containerInventory(Block block) {
        Material type = block.getType();
        boolean supported = type == Material.CHEST || type == Material.TRAPPED_CHEST || type == Material.BARREL
                || type == Material.HOPPER || type == Material.DROPPER || type == Material.DISPENSER
                || type == Material.FURNACE || type == Material.BLAST_FURNACE || type == Material.SMOKER
                || Tag.SHULKER_BOXES.isTagged(type);
        if (!supported) return null;
        BlockState state = block.getState(false);
        return state instanceof Container container ? container.getInventory() : null;
    }

    public static boolean isFurnace(Inventory inventory) {
        InventoryType type = inventory.getType();
        return type == InventoryType.FURNACE || type == InventoryType.BLAST_FURNACE || type == InventoryType.SMOKER;
    }

    private void doImport(Network network, BusNode bus, Inventory inventory) {
        int budget = Settings.busItemsPerOperation;
        // Furnaces: only take finished products from the output slot
        int start = isFurnace(inventory) ? 2 : 0;
        int end = isFurnace(inventory) ? 3 : inventory.getSize();

        for (int slot = start; slot < end && budget > 0; slot++) {
            ItemStack item = inventory.getItem(slot);
            if (item == null || item.getType().isAir() || MEItems.isCell(item) || !bus.accepts(item)) continue;

            ItemStack part = item.clone();
            part.setAmount(Math.min(budget, item.getAmount()));
            ItemStack rest = network.insertStack(part);
            int moved = part.getAmount() - (rest == null ? 0 : rest.getAmount());
            if (moved <= 0) continue;

            budget -= moved;
            if (moved >= item.getAmount()) {
                inventory.setItem(slot, null);
            } else {
                item.setAmount(item.getAmount() - moved);
                inventory.setItem(slot, item);
            }
        }
    }

    private void doExport(Network network, BusNode bus, Inventory inventory, Block target) {
        if (isFurnace(inventory)) return; // exporting into furnaces is not supported
        int budget = Settings.busItemsPerOperation;

        for (ItemStack ghost : bus.filter) {
            if (ghost == null || budget <= 0) continue;
            ItemKey key = ItemKey.of(ghost);
            int want = Math.min(budget, Math.min(key.maxStack(), roomFor(inventory, key)));
            if (want <= 0) continue;

            ItemStack taken = network.extractStack(key, want);
            if (taken == null) continue;

            int leftover = 0;
            for (ItemStack rest : inventory.addItem(taken).values()) {
                leftover += rest.getAmount();
            }
            if (leftover > 0) {
                ItemStack back = network.insertStack(key.stack(leftover));
                if (back != null) {
                    target.getWorld().dropItemNaturally(target.getLocation().add(0.5, 1.0, 0.5), back);
                }
            }
            budget -= taken.getAmount() - leftover;
        }
    }

    /** How many items of this type the inventory can still take. */
    private static int roomFor(Inventory inventory, ItemKey key) {
        int room = 0;
        int max = key.maxStack();
        for (ItemStack stack : inventory.getContents()) {
            if (stack == null || stack.getType().isAir()) {
                room += max;
            } else if (key.matches(stack)) {
                room += Math.max(0, max - stack.getAmount());
            }
        }
        return room;
    }
}
