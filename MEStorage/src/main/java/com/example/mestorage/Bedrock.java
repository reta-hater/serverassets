package com.example.mestorage;

import org.bukkit.entity.Player;

public final class Bedrock {
    private Bedrock() {}

    /**
     * Floodgate (the usual way Bedrock players join through Geyser) gives its players UUIDs whose top
     * half is zero. Real Java accounts never have that.
     */
    public static boolean is(Player player) {
        return player.getUniqueId().getMostSignificantBits() == 0L;
    }
}
