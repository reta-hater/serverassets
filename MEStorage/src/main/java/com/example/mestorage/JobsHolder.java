package com.example.mestorage;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.ArrayList;
import java.util.List;

public final class JobsHolder implements InventoryHolder {
    public final NodeKey node;
    /** The job shown in each slot, by slot index. */
    public final List<CraftingManager.Job> shown = new ArrayList<>();
    public Inventory inventory;

    public JobsHolder(NodeKey node) {
        this.node = node;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
