package com.example.mestorage;

import org.bukkit.configuration.file.FileConfiguration;

public final class Settings {
    public static int busIntervalTicks = 10;
    public static int busItemsPerOperation = 64;
    public static int maxTypes = 63;
    public static int autosaveSeconds = 30;
    public static boolean discoverRecipes = true;
    /** "auto", "grid" or "linear" (see EncoderLayout). */
    public static String encoderLayout = "auto";
    public static int craftingIntervalTicks = 10;
    public static int craftsPerRun = 16;
    public static int maxCraftAmount = 10000;
    public static int maxInFlight = 64;
    private static final java.util.Map<String, Long> CAPACITY = new java.util.HashMap<>();

    private Settings() {}

    public static void load(FileConfiguration config) {
        busIntervalTicks = Math.max(1, config.getInt("bus-interval-ticks", 10));
        busItemsPerOperation = Math.max(1, config.getInt("bus-items-per-operation", 64));
        maxTypes = Math.max(1, config.getInt("max-types-per-cell", 63));
        autosaveSeconds = Math.max(5, config.getInt("autosave-seconds", 30));
        discoverRecipes = config.getBoolean("discover-recipes-on-join", true);
        String layout = config.getString("encoder-layout", "auto");
        encoderLayout = layout == null ? "auto" : layout.trim().toLowerCase(java.util.Locale.ROOT);
        craftingIntervalTicks = Math.max(1, config.getInt("crafting-interval-ticks", 10));
        craftsPerRun = Math.max(1, config.getInt("crafts-per-run", 16));
        maxCraftAmount = Math.max(1, config.getInt("max-craft-amount", 10000));
        maxInFlight = Math.max(1, config.getInt("max-in-flight", 64));
        CAPACITY.clear();
        for (ItemKind kind : ItemKind.values()) {
            if (kind.isCell()) {
                CAPACITY.put(kind.id, Math.max(1L, config.getLong("cell-capacity." + kind.id, kind.defaultCapacity)));
            }
        }
    }

    public static long capacity(ItemKind kind) {
        return CAPACITY.getOrDefault(kind.id, kind.defaultCapacity);
    }
}
