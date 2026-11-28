package com.example.mestorage;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/** A drive holds storage cells. The GUI inventory itself is the storage, so there's one source of truth. */
public final class DriveNode extends Node {
    public static final int SLOTS = 9;

    /** Set by the network manager so every cell change schedules a save. */
    public static Runnable onChange = () -> { };

    public final Inventory inventory;

    public DriveNode(NodeKey key) {
        super(key, NodeType.DRIVE);
        DriveHolder holder = new DriveHolder();
        this.inventory = Bukkit.createInventory(holder, SLOTS, Text.plain("ME Drive", NamedTextColor.DARK_GRAY));
        holder.inventory = this.inventory;
    }

    /** A copy of the cell in this slot, or null if the slot is empty / not a cell. */
    public CellStorage cell(int slot) {
        return CellStorage.load(inventory, slot);
    }

    /** Saves a modified cell back into its slot. */
    public void commit(int slot, CellStorage cell) {
        ItemStack item = inventory.getItem(slot);
        if (item == null) return;
        cell.writeTo(item);
        inventory.setItem(slot, item);
        onChange.run();
    }

    public static final class DriveHolder implements InventoryHolder {
        private Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }
}
