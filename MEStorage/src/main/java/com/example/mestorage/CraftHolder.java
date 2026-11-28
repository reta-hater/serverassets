package com.example.mestorage;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

public final class CraftHolder implements InventoryHolder {
    public final NodeKey node;
    public final ItemKey key;
    public int amount = 1;
    public Inventory inventory;

    public CraftHolder(NodeKey node, ItemKey key) {
        this.node = node;
        this.key = key;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
