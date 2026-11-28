package com.example.mestorage;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public final class FilterHolder implements InventoryHolder {
    public final NodeKey node;
    public Inventory inventory;

    public FilterHolder(NodeKey node) {
        this.node = node;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
