package com.example.mestorage;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** /mestorage help  and  /mestorage give <player> <item> [amount] */
public final class MECommand implements TabExecutor {

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        boolean admin = sender.hasPermission("mestorage.admin");

        if (args.length >= 1 && args[0].equalsIgnoreCase("help")) {
            return help(sender, admin);
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("slots")) {
            if (!admin) {
                sender.sendMessage(Text.plain("You don't have permission.", NamedTextColor.RED));
                return true;
            }
            return slotTest(sender, args);
        }
        if (args.length >= 1 && args[0].equalsIgnoreCase("give")) {
            if (!admin) {
                sender.sendMessage(Text.plain("You don't have permission.", NamedTextColor.RED));
                return true;
            }
            return give(sender, label, args);
        }

        sender.sendMessage(Text.plain("Use /" + label + " help to get the ME Storage guide book.", NamedTextColor.YELLOW));
        if (admin) {
            sender.sendMessage(Text.plain("Admin: /" + label + " give <player> <item> [amount]", NamedTextColor.GRAY));
            sender.sendMessage(Text.plain("Admin: /" + label + " slots [9|27|54] (numbered test screen)", NamedTextColor.GRAY));
        }
        return true;
    }

    /** /mestorage slots [9|27|54]: a numbered test screen for comparing how Java and Bedrock show slots. */
    private boolean slotTest(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Text.plain("Only players can open the slot test.", NamedTextColor.RED));
            return true;
        }
        int size = 54;
        if (args.length >= 2) {
            try {
                size = Integer.parseInt(args[1]);
            } catch (NumberFormatException ex) {
                size = -1;
            }
            if (size != 9 && size != 27 && size != 54) {
                sender.sendMessage(Text.plain("Size must be 9, 27 or 54.", NamedTextColor.RED));
                return true;
            }
        }
        SlotTestGui.open(player, size);
        return true;
    }

    private boolean help(CommandSender sender, boolean admin) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(Text.plain("Only players can receive the guide book.", NamedTextColor.RED));
            return true;
        }
        if (!player.hasPermission("mestorage.use")) {
            player.sendMessage(Text.plain("You don't have permission.", NamedTextColor.RED));
            return true;
        }
        for (ItemStack leftover : player.getInventory().addItem(HelpBook.create(admin)).values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), leftover);
        }
        player.sendMessage(Text.plain("You received the ME Storage guide.", NamedTextColor.GREEN));
        return true;
    }

    private boolean give(CommandSender sender, String label, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(Text.plain("Usage: /" + label + " give <player> <item> [amount]", NamedTextColor.YELLOW));
            sender.sendMessage(Text.plain("Items: " + String.join(", ", kindIds()), NamedTextColor.GRAY));
            return true;
        }

        Player target = Bukkit.getPlayerExact(args[1]);
        if (target == null) {
            sender.sendMessage(Text.plain("Player not found: " + args[1], NamedTextColor.RED));
            return true;
        }
        ItemKind kind = ItemKind.byId(args[2].toLowerCase(Locale.ROOT));
        if (kind == null) {
            sender.sendMessage(Text.plain("Unknown item. Items: " + String.join(", ", kindIds()), NamedTextColor.RED));
            return true;
        }
        int amount = 1;
        if (args.length >= 4) {
            try {
                amount = Math.max(1, Math.min(64, Integer.parseInt(args[3])));
            } catch (NumberFormatException ex) {
                sender.sendMessage(Text.plain("Amount must be a number.", NamedTextColor.RED));
                return true;
            }
        }

        // Cells never stack, so give them one at a time
        int stacks = kind.isCell() ? amount : 1;
        int perStack = kind.isCell() ? 1 : amount;
        for (int i = 0; i < stacks; i++) {
            for (ItemStack leftover : target.getInventory().addItem(MEItems.create(kind, perStack)).values()) {
                target.getWorld().dropItemNaturally(target.getLocation(), leftover);
            }
        }
        sender.sendMessage(Text.plain("Gave " + amount + "x " + kind.displayName + " to " + target.getName() + ".",
                NamedTextColor.GREEN));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        boolean admin = sender.hasPermission("mestorage.admin");
        if (args.length == 1) {
            out.add("help");
            if (admin) {
                out.add("give");
                out.add("slots");
            }
        } else if (admin && args.length == 2 && args[0].equalsIgnoreCase("give")) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                out.add(player.getName());
            }
        } else if (admin && args.length == 2 && args[0].equalsIgnoreCase("slots")) {
            out.addAll(List.of("9", "27", "54"));
        } else if (admin && args.length == 3 && args[0].equalsIgnoreCase("give")) {
            out.addAll(kindIds());
        }
        String prefix = args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(prefix));
        return out;
    }

    private static List<String> kindIds() {
        List<String> ids = new ArrayList<>();
        for (ItemKind kind : ItemKind.values()) {
            ids.add(kind.id);
        }
        return ids;
    }
}
