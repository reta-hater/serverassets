package com.example.mestorage;

import org.bukkit.Material;

/** The kinds of blocks that can be part of an ME network. */
public enum NodeType {
    CABLE(Material.IRON_BARS),
    DRIVE(Material.CHISELED_POLISHED_BLACKSTONE),
    TERMINAL(Material.CARTOGRAPHY_TABLE),
    IMPORT_BUS(Material.RAW_COPPER_BLOCK),
    EXPORT_BUS(Material.RAW_IRON_BLOCK),
    PATTERN_PROVIDER(Material.CHISELED_QUARTZ_BLOCK),
    ENCODER(Material.FLETCHING_TABLE),
    SUBNET_CABLE(Material.GLASS_PANE),
    SUBNET_PORT(Material.COMPOSTER);

    public final Material material;

    NodeType(Material material) {
        this.material = material;
    }

    /** Blocks of a processing subnet, which is kept separate from the storage network. */
    public boolean isSubnet() {
        return this == SUBNET_CABLE || this == SUBNET_PORT;
    }

    public boolean isBus() {
        return this == IMPORT_BUS || this == EXPORT_BUS;
    }
}
