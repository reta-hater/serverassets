package com.example.mestorage;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.ShapelessRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;

/** Creating, recognising and crafting the plugin's custom items. */
public final class MEItems {
    private static final List<NamespacedKey> RECIPE_KEYS = new ArrayList<>();

    private MEItems() {}

    public static ItemStack create(ItemKind kind, int amount) {
        ItemStack item = new ItemStack(kind.material, amount);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Text.plain(kind.displayName, kind.color));
        if (kind.isCell()) {
            meta.lore(cellLore(0, Settings.capacity(kind), 0));
            meta.setMaxStackSize(1); // cells must never stack, each one has its own contents
            meta.setEnchantmentGlintOverride(true);
        } else if (kind.nodeType != null && kind.nodeType.isSubnet()) {
            meta.lore(List.of(Text.plain("Part of a processing subnet", NamedTextColor.GRAY),
                    Text.plain("Extends a pattern provider's reach", NamedTextColor.GRAY)));
        } else if (kind == ItemKind.PATTERN) {
            meta.lore(List.of(Text.plain("Encode it at an ME Pattern Encoder", NamedTextColor.GRAY)));
        } else {
            meta.lore(List.of(Text.plain("Part of an ME storage network", NamedTextColor.GRAY)));
        }
        meta.getPersistentDataContainer().set(Keys.KIND, PersistentDataType.STRING, kind.id);
        item.setItemMeta(meta);
        return item;
    }

    public static ItemKind kindOf(ItemStack stack) {
        if (stack == null || stack.getType().isAir() || !stack.hasItemMeta()) return null;
        String id = stack.getItemMeta().getPersistentDataContainer().get(Keys.KIND, PersistentDataType.STRING);
        return id == null ? null : ItemKind.byId(id);
    }

    public static boolean isMEItem(ItemStack stack) {
        return kindOf(stack) != null;
    }

    public static boolean isCell(ItemStack stack) {
        ItemKind kind = kindOf(stack);
        return kind != null && kind.isCell();
    }

    /** A pattern item that has not been encoded yet. */
    public static boolean isBlankPattern(ItemStack stack) {
        return kindOf(stack) == ItemKind.PATTERN && Pattern.fromItem(stack) == null;
    }

    public static boolean isEncodedPattern(ItemStack stack) {
        return kindOf(stack) == ItemKind.PATTERN && Pattern.fromItem(stack) != null;
    }

    public static List<Component> cellLore(long used, long capacity, int types) {
        List<Component> lore = new ArrayList<>();
        lore.add(Text.plain("Items: " + Text.num(used) + " / " + Text.num(capacity), NamedTextColor.GRAY));
        lore.add(Text.plain("Types: " + types + " / " + Settings.maxTypes, NamedTextColor.GRAY));
        return lore;
    }

    public static List<NamespacedKey> recipeKeys() {
        return RECIPE_KEYS;
    }

    // ---------------------------------------------------------------- recipes

    public static void registerRecipes(Plugin plugin) {
        RECIPE_KEYS.clear();

        // 4 cables
        ShapelessRecipe cable = new ShapelessRecipe(key(plugin, ItemKind.CABLE), create(ItemKind.CABLE, 4));
        cable.addIngredient(Material.LIGHTNING_ROD);
        cable.addIngredient(Material.REDSTONE);
        cable.addIngredient(Material.QUARTZ);
        add(cable);

        shaped(plugin, ItemKind.DRIVE, new String[] {"IQI", "RBR", "IQI"},
                'I', Material.IRON_INGOT, 'Q', Material.QUARTZ, 'R', Material.REDSTONE,
                'B', Material.CHISELED_POLISHED_BLACKSTONE);

        shaped(plugin, ItemKind.TERMINAL, new String[] {"IGI", "QCQ", "IRI"},
                'I', Material.IRON_INGOT, 'G', Material.GLASS_PANE, 'Q', Material.QUARTZ,
                'C', Material.CARTOGRAPHY_TABLE, 'R', Material.REDSTONE);

        shaped(plugin, ItemKind.IMPORT_BUS, new String[] {"ICI", "QHQ", "IRI"},
                'I', Material.IRON_INGOT, 'C', Material.COPPER_INGOT, 'Q', Material.QUARTZ,
                'H', Material.HOPPER, 'R', Material.REDSTONE);

        shaped(plugin, ItemKind.EXPORT_BUS, new String[] {"ICI", "QDQ", "IRI"},
                'I', Material.IRON_INGOT, 'C', Material.COPPER_INGOT, 'Q', Material.QUARTZ,
                'D', Material.DROPPER, 'R', Material.REDSTONE);

        // 4 processing cables
        ShapelessRecipe processingCable = new ShapelessRecipe(key(plugin, ItemKind.PROCESSING_CABLE),
                create(ItemKind.PROCESSING_CABLE, 4));
        processingCable.addIngredient(Material.GLASS_PANE);
        processingCable.addIngredient(Material.COPPER_INGOT);
        processingCable.addIngredient(Material.REDSTONE);
        add(processingCable);

        shaped(plugin, ItemKind.PROCESSING_PORT, new String[] {"ICI", "QBQ", "IRI"},
                'I', Material.IRON_INGOT, 'C', Material.COPPER_INGOT, 'Q', Material.QUARTZ,
                'B', Material.COMPOSTER, 'R', Material.REDSTONE);

        // 2 blank patterns
        ShapelessRecipe pattern = new ShapelessRecipe(key(plugin, ItemKind.PATTERN), create(ItemKind.PATTERN, 2));
        pattern.addIngredient(Material.PAPER);
        pattern.addIngredient(Material.QUARTZ);
        pattern.addIngredient(Material.REDSTONE);
        add(pattern);

        shaped(plugin, ItemKind.PATTERN_PROVIDER, new String[] {"IPI", "QBQ", "IRI"},
                'I', Material.IRON_INGOT, 'P', Material.PAPER, 'Q', Material.QUARTZ,
                'B', Material.CHISELED_QUARTZ_BLOCK, 'R', Material.REDSTONE);

        shaped(plugin, ItemKind.ENCODER, new String[] {"IPI", "QFQ", "IRI"},
                'I', Material.IRON_INGOT, 'P', Material.PAPER, 'Q', Material.QUARTZ,
                'F', Material.FLETCHING_TABLE, 'R', Material.REDSTONE);

        String[] cellShape = {"GQG", "QRQ", "XXX"};
        shaped(plugin, ItemKind.CELL_1K, cellShape, 'G', Material.GLASS_PANE, 'Q', Material.QUARTZ,
                'R', Material.REDSTONE, 'X', Material.IRON_INGOT);
        shaped(plugin, ItemKind.CELL_4K, cellShape, 'G', Material.GLASS_PANE, 'Q', Material.QUARTZ,
                'R', Material.REDSTONE, 'X', Material.GOLD_INGOT);
        shaped(plugin, ItemKind.CELL_16K, cellShape, 'G', Material.GLASS_PANE, 'Q', Material.QUARTZ,
                'R', Material.REDSTONE, 'X', Material.DIAMOND);
        shaped(plugin, ItemKind.CELL_64K, cellShape, 'G', Material.GLASS_PANE, 'Q', Material.QUARTZ,
                'R', Material.REDSTONE, 'X', Material.EMERALD);
        shaped(plugin, ItemKind.CELL_256K, cellShape, 'G', Material.GLASS_PANE, 'Q', Material.QUARTZ,
                'R', Material.REDSTONE, 'X', Material.NETHERITE_INGOT);
    }

    private static NamespacedKey key(Plugin plugin, ItemKind kind) {
        NamespacedKey key = new NamespacedKey(plugin, kind.id);
        Bukkit.removeRecipe(key); // in case of /reload
        RECIPE_KEYS.add(key);
        return key;
    }

    private static void add(org.bukkit.inventory.Recipe recipe) {
        Bukkit.addRecipe(recipe);
    }

    /** ingredients: alternating char, Material. */
    private static void shaped(Plugin plugin, ItemKind kind, String[] shape, Object... ingredients) {
        ShapedRecipe recipe = new ShapedRecipe(key(plugin, kind), create(kind, 1));
        recipe.shape(shape);
        for (int i = 0; i < ingredients.length; i += 2) {
            char symbol = (Character) ingredients[i];
            Material material = (Material) ingredients[i + 1];
            recipe.setIngredient(symbol, material);
        }
        add(recipe);
    }
}
