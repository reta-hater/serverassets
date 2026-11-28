package com.example.mestorage;

import org.bukkit.inventory.ItemStack;

/** Import or export bus. The filter holds "ghost" items (amount 1) that are only used for matching. */
public final class BusNode extends Node {
    public static final int FILTER_SIZE = 9;

    public final ItemStack[] filter = new ItemStack[FILTER_SIZE];

    public BusNode(NodeKey key, NodeType type) {
        super(key, type);
    }

    public boolean hasFilter() {
        for (ItemStack stack : filter) {
            if (stack != null) return true;
        }
        return false;
    }

    /** With an empty filter everything is accepted. */
    public boolean accepts(ItemStack stack) {
        if (!hasFilter()) return true;
        for (ItemStack ghost : filter) {
            if (ghost != null && ghost.isSimilar(stack)) return true;
        }
        return false;
    }
}
