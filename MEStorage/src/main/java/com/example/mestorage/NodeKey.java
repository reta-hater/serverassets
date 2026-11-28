package com.example.mestorage;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;

import java.util.UUID;

/** Identifies a block position in a world without holding any Bukkit objects. */
public record NodeKey(UUID world, int x, int y, int z) {

    public static NodeKey of(Block block) {
        return new NodeKey(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
    }

    public NodeKey[] neighbors() {
        return new NodeKey[] {
                new NodeKey(world, x + 1, y, z), new NodeKey(world, x - 1, y, z),
                new NodeKey(world, x, y + 1, z), new NodeKey(world, x, y - 1, z),
                new NodeKey(world, x, y, z + 1), new NodeKey(world, x, y, z - 1)
        };
    }

    /** Center of the block, or null if the world is not loaded. */
    public Location center() {
        World w = Bukkit.getWorld(world);
        return w == null ? null : new Location(w, x + 0.5, y + 0.5, z + 0.5);
    }
}
