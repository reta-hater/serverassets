package com.example.mestorage;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;

import java.util.HashMap;
import java.util.Map;

/** Every custom item this plugin adds. */
public enum ItemKind {
    CABLE("cable", NodeType.CABLE, Material.IRON_BARS, "ME Cable", NamedTextColor.AQUA, 0L),
    DRIVE("drive", NodeType.DRIVE, Material.CHISELED_POLISHED_BLACKSTONE, "ME Drive", NamedTextColor.GOLD, 0L),
    TERMINAL("terminal", NodeType.TERMINAL, Material.CARTOGRAPHY_TABLE, "ME Terminal", NamedTextColor.GREEN, 0L),
    IMPORT_BUS("import_bus", NodeType.IMPORT_BUS, Material.RAW_COPPER_BLOCK, "ME Import Bus", NamedTextColor.BLUE, 0L),
    EXPORT_BUS("export_bus", NodeType.EXPORT_BUS, Material.RAW_IRON_BLOCK, "ME Export Bus", NamedTextColor.RED, 0L),
    PATTERN_PROVIDER("pattern_provider", NodeType.PATTERN_PROVIDER, Material.CHISELED_QUARTZ_BLOCK, "ME Pattern Provider", NamedTextColor.LIGHT_PURPLE, 0L),
    ENCODER("encoder", NodeType.ENCODER, Material.FLETCHING_TABLE, "ME Pattern Encoder", NamedTextColor.GOLD, 0L),
    PROCESSING_CABLE("processing_cable", NodeType.SUBNET_CABLE, Material.GLASS_PANE, "ME Processing Cable", NamedTextColor.GREEN, 0L),
    PROCESSING_PORT("processing_port", NodeType.SUBNET_PORT, Material.COMPOSTER, "ME Processing Port", NamedTextColor.YELLOW, 0L),
    PATTERN("pattern", null, Material.PAPER, "Blank Pattern", NamedTextColor.WHITE, 0L),
    CELL_1K("cell_1k", null, Material.PRISMARINE_SHARD, "1K Storage Cell", NamedTextColor.WHITE, 1024L),
    CELL_4K("cell_4k", null, Material.PRISMARINE_CRYSTALS, "4K Storage Cell", NamedTextColor.YELLOW, 4096L),
    CELL_16K("cell_16k", null, Material.AMETHYST_SHARD, "16K Storage Cell", NamedTextColor.LIGHT_PURPLE, 16384L),
    CELL_64K("cell_64k", null, Material.ECHO_SHARD, "64K Storage Cell", NamedTextColor.DARK_AQUA, 65536L),
    CELL_256K("cell_256k", null, Material.DISC_FRAGMENT_5, "256K Storage Cell", NamedTextColor.RED, 262144L);

    public final String id;
    /** Null for storage cells and patterns (items that are not placed as blocks). */
    public final NodeType nodeType;
    public final Material material;
    public final String displayName;
    public final NamedTextColor color;
    public final long defaultCapacity;

    ItemKind(String id, NodeType nodeType, Material material, String displayName,
             NamedTextColor color, long defaultCapacity) {
        this.id = id;
        this.nodeType = nodeType;
        this.material = material;
        this.displayName = displayName;
        this.color = color;
        this.defaultCapacity = defaultCapacity;
    }

    public boolean isCell() {
        return defaultCapacity > 0;
    }

    private static final Map<String, ItemKind> BY_ID = new HashMap<>();

    static {
        for (ItemKind kind : values()) {
            BY_ID.put(kind.id, kind);
        }
    }

    public static ItemKind byId(String id) {
        return BY_ID.get(id);
    }

    public static ItemKind forNode(NodeType type) {
        for (ItemKind kind : values()) {
            if (kind.nodeType == type) return kind;
        }
        return null;
    }
}
