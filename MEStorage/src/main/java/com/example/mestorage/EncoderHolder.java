package com.example.mestorage;

import org.bukkit.World;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

public final class EncoderHolder implements InventoryHolder {
    public final NodeKey node;
    public final World world;
    public final EncoderLayout layout;
    public boolean processing;
    /** Ghost items (the amount is how many the pattern uses). */
    public final ItemStack[] grid = new ItemStack[9];
    public final ItemStack[] outs = new ItemStack[3];
    /** Result of the recipe in crafting mode, or null if the grid isn't a recipe. */
    public ItemStack result;
    public Inventory inventory;

    public EncoderHolder(NodeKey node, World world, EncoderLayout layout) {
        this.node = node;
        this.world = world;
        this.layout = layout;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
