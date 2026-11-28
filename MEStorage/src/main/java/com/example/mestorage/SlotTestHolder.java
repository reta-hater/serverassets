package com.example.mestorage;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/** A throwaway screen for /mestorage slots: every slot is numbered so you can see how a client lays them out. */
public final class SlotTestHolder implements InventoryHolder {
    public Inventory inventory;

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
