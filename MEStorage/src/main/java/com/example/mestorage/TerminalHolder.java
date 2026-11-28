package com.example.mestorage;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.ArrayList;
import java.util.List;

public final class TerminalHolder implements InventoryHolder {
    public final NodeKey node;
    public final TerminalPrefs prefs;
    public int page;
    /** The item in each of the visible item slots, by slot index. */
    public final List<ItemKey> slotKeys = new ArrayList<>();
    public Inventory inventory;

    public TerminalHolder(NodeKey node, TerminalPrefs prefs) {
        this.node = node;
        this.prefs = prefs;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
