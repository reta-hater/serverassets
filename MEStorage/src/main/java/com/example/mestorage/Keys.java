package com.example.mestorage;

import org.bukkit.NamespacedKey;
import org.bukkit.plugin.Plugin;

public final class Keys {
    public static NamespacedKey KIND;
    public static NamespacedKey CELL_ID;
    public static NamespacedKey CELL_DATA;
    public static NamespacedKey PATTERN_DATA;

    private Keys() {}

    public static void init(Plugin plugin) {
        KIND = new NamespacedKey(plugin, "kind");
        CELL_ID = new NamespacedKey(plugin, "cell_id");
        CELL_DATA = new NamespacedKey(plugin, "cell_data");
        PATTERN_DATA = new NamespacedKey(plugin, "pattern_data");
    }
}
