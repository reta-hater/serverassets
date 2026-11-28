package com.example.mestorage;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.ArrayList;
import java.util.List;

public final class PickerHolder implements InventoryHolder {
    public final PickerTarget target;
    /** The item in each slot, by slot index. */
    public final List<ItemKey> shown = new ArrayList<>();
    public Inventory inventory;

    public PickerHolder(PickerTarget target) {
        this.target = target;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
