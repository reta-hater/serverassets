package com.example.mestorage;

import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class MEStoragePlugin extends JavaPlugin {
    private NetworkManager manager;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        Settings.load(getConfig());
        Keys.init(this);
        MEItems.registerRecipes(this);

        manager = new NetworkManager(this);
        manager.load();

        CraftingManager crafting = new CraftingManager(manager);
        manager.setInsertListener(crafting::onInserted);

        TerminalGui terminals = new TerminalGui(manager);
        PickerGui picker = new PickerGui(this);
        EncoderGui encoder = new EncoderGui(this, picker);
        CraftGui craftGui = new CraftGui(this, manager, crafting, terminals);
        JobsGui jobsGui = new JobsGui(this, manager, crafting, terminals);
        getServer().getPluginManager().registerEvents(new BlockListener(manager, terminals, encoder), this);
        getServer().getPluginManager().registerEvents(
                new GuiListener(this, manager, terminals, encoder, craftGui, jobsGui, picker), this);

        PluginCommand command = getCommand("mestorage");
        if (command != null) {
            MECommand handler = new MECommand();
            command.setExecutor(handler);
            command.setTabCompleter(handler);
        }

        // Buses
        getServer().getScheduler().runTaskTimer(this, new BusTicker(manager), 40L, Settings.busIntervalTicks);
        // Autocrafting jobs and machine pattern providers
        getServer().getScheduler().runTaskTimer(this, crafting, 60L, Settings.craftingIntervalTicks);
        // Open terminals and job lists follow changes made by buses / other players
        getServer().getScheduler().runTaskTimer(this, () -> {
            terminals.refreshAll();
            jobsGui.refreshAll();
        }, 20L, 20L);
        // Clean up nodes whose block was removed by something else
        getServer().getScheduler().runTaskTimer(this, manager::validate, 200L, 100L);
        // Save to disk
        long saveTicks = Settings.autosaveSeconds * 20L;
        getServer().getScheduler().runTaskTimer(this, manager::saveIfDirty, saveTicks, saveTicks);
    }

    @Override
    public void onDisable() {
        if (manager != null) {
            manager.save();
        }
    }
}
