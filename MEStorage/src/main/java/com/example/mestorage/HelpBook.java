package com.example.mestorage;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;

import java.util.ArrayList;
import java.util.List;

/** The guide book handed out by /mestorage help. */
public final class HelpBook {
    private HelpBook() {}

    public static ItemStack create(boolean admin) {
        List<Component> pages = new ArrayList<>();

        pages.add(page("ME Storage",
                "AE2-style network storage. Blocks that touch, or are joined by cables, form one network."
                        + "\n\nSneak + hold a block to build against ME blocks instead of opening them."));

        pages.add(page("Storage Cells",
                "Cells hold your items. Put them in a Drive. The contents stay inside the cell, "
                        + "so you can carry it to another drive."
                        + "\n\nMax " + Settings.maxTypes + " item types per cell."));

        pages.add(page("Cell Sizes",
                "1K: " + Text.num(Settings.capacity(ItemKind.CELL_1K))
                        + "\n4K: " + Text.num(Settings.capacity(ItemKind.CELL_4K))
                        + "\n16K: " + Text.num(Settings.capacity(ItemKind.CELL_16K))
                        + "\n64K: " + Text.num(Settings.capacity(ItemKind.CELL_64K))
                        + "\n256K: " + Text.num(Settings.capacity(ItemKind.CELL_256K))
                        + "\n\nitems per cell."));

        pages.add(page("Blocks",
                "Cable (iron bars): links blocks."
                        + "\n\nDrive (chiseled polished blackstone): right-click to load up to 9 cells."));

        pages.add(page("Terminal",
                "Cartography table. Right-click to browse everything in the network."
                        + "\n\nLeft-click: take a stack\nRight-click: take half\nShift-click: to inventory"));

        pages.add(page("Storing Items",
                "Click with an item on your cursor, or shift-click one in your inventory. "
                        + "Right-click stores one."
                        + "\n\nBottom row: pages, sort, search (type in chat)."));

        pages.add(page("Import Bus",
                "Raw copper block. Pulls items out of touching chests, barrels, hoppers, shulker boxes "
                        + "and furnace output."
                        + "\n\nEmpty filter = import everything."));

        pages.add(page("Export Bus",
                "Raw iron block. Pushes items from the network into touching containers."
                        + "\n\nOnly filtered items. Right-click it, tap an empty slot to pick an item, "
                        + "tap a filled slot to remove it."));

        pages.add(page("Autocrafting",
                "Encode recipes into patterns, put the patterns in a Pattern Provider, then request items "
                        + "from the terminal. The network crafts them from what it has stored."));

        pages.add(page("Encoding",
                "Blank patterns: paper + quartz + redstone. Open an ME Pattern Encoder, tap a slot to pick an item "
                        + "from your inventory, then press Encode. You need a blank pattern in your inventory."));

        pages.add(page("Pattern Types",
                "Crafting: a 3x3 recipe, done by the network itself."
                        + "\n\nProcessing: inputs and outputs for a machine. Tap a filled slot to change its amount "
                        + "or remove it."));

        pages.add(page("Pattern Provider",
                "Holds 9 patterns. Crafting patterns run inside the network."
                        + "\n\nProcessing patterns push their inputs into machines touching the provider."));

        pages.add(page("Machines",
                "Furnaces touching a provider get the item to smelt and hand results back by themselves."
                        + "\n\nAdd any fuel to the pattern too: coal, wood, carpets, dried kelp blocks, lava buckets..."
                        + "\n\nOther machines: use an Import Bus for results."));

        pages.add(page("Subnets (1)",
                "A processing subnet extends a pattern provider's reach, so machines can be far away."
                        + "\n\nBuild a line of Processing Cables (glass panes) starting at the provider. "
                        + "It stays separate from your main network."));

        pages.add(page("Subnets (2)",
                "Put a Processing Port (composter) touching each machine on the line."
                        + "\n\nCrafts are shared out between all the machines, and between providers holding the same pattern."
                        + "\n\nFurnaces on a subnet hand results back by themselves."));

        pages.add(page("Requesting",
                "In the terminal click View to show craftable items, click one, pick an amount and press Start. "
                        + "Missing items are listed."
                        + "\n\nThe clock button shows running jobs. Click a job to cancel."));

        pages.add(page("Recipes (1)",
                "I iron, Q quartz,\nR redstone, G glass pane"
                        + "\n\nCable x4: lightning rod + redstone + quartz"));

        pages.add(page("Recipes (2)",
                "Drive: IQI / RBR / IQI, B = chiseled polished blackstone"
                        + "\n\nTerminal: IGI / QCQ / IRI, C = cartography table"));

        pages.add(page("Recipes (3)",
                "Import bus: ICI / QHQ / IRI, C = copper ingot, H = hopper"
                        + "\n\nExport bus: same, but D = dropper instead of H"));

        pages.add(page("Recipes (4)",
                "Cells: GQG / QRQ / XXX"
                        + "\n\nX = iron (1K), gold (4K), diamond (16K), emerald (64K), netherite (256K)"));

        pages.add(page("Recipes (5)",
                "Blank pattern x2: paper + quartz + redstone"
                        + "\n\nProvider: IPI / QBQ / IRI, P = paper, B = chiseled quartz block"
                        + "\n\nEncoder: same, F = fletching table instead of B"));

        pages.add(page("Recipes (6)",
                "Processing cable x4: glass pane + copper ingot + redstone"
                        + "\n\nProcessing port: ICI / QBQ / IRI, C = copper ingot, B = composter"));

        pages.add(page("Good to Know",
                "ME blocks survive explosions, pistons, endermen and the wither."
                        + "\n\nBreaking a drive drops its cells."
                        + "\n\nME items can't be used in other recipes."
                        + "\n\nRunning jobs are not saved when the server restarts."));

        if (admin) {
            pages.add(page("Admin",
                    "/mestorage give <player> <item> [amount]"
                            + "\n\nPress Tab after the player name to list every item."));
        }

        ItemStack book = new ItemStack(Material.WRITTEN_BOOK);
        BookMeta meta = (BookMeta) book.getItemMeta();
        meta.title(Component.text("ME Storage Guide"));
        meta.author(Component.text("MEStorage"));
        meta.pages(pages);
        book.setItemMeta(meta);
        return book;
    }

    private static Component page(String title, String body) {
        return Component.empty()
                .append(Component.text(title, NamedTextColor.DARK_BLUE, TextDecoration.BOLD))
                .append(Component.text("\n\n" + body, NamedTextColor.BLACK));
    }
}
