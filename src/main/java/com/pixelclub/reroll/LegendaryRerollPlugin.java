package com.pixelclub.reroll;

import lombok.Getter;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

@Getter
public class LegendaryRerollPlugin extends JavaPlugin implements CommandExecutor {

    private static LegendaryRerollPlugin instance;
    private RerollConfig rerollConfig;
    private RerollManager rerollManager;
    private RerollLogger rerollLogger;
    private net.milkbowl.vault.economy.Economy economy;

    @Override
    public void onEnable() {
        instance = this;

        saveDefaultConfig();
        rerollConfig = new RerollConfig();
        rerollConfig.load(getConfig());

        rerollLogger = new RerollLogger(this);
        rerollManager = new RerollManager(this);

        // Link Vault Economy
        if (getServer().getPluginManager().getPlugin("Vault") != null) {
            setupEconomy();
        }

        // Register Placeholders
        if (getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new RerollPlaceholders(this).register();
            getLogger().info("Successfully registered PlaceholderAPI placeholders.");
        }

        // Register Command
        if (getCommand("legendaryreroll") != null) {
            getCommand("legendaryreroll").setExecutor(this);
        }

        // Register GUI Listener
        getServer().getPluginManager().registerEvents(new com.pixelclub.reroll.inventory.GuiListener(), this);

        getLogger().info("LegendaryReroll plugin enabled successfully!");
    }

    private void setupEconomy() {
        RegisteredServiceProvider<net.milkbowl.vault.economy.Economy> rsp = getServer().getServicesManager().getRegistration(net.milkbowl.vault.economy.Economy.class);
        if (rsp != null) {
            economy = rsp.getProvider();
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (sender instanceof Player player && (args.length == 0 || args[0].equalsIgnoreCase("gui"))) {
            com.pixelclub.reroll.inventory.RerollGUI.open(player, this);
            return true;
        }

        if (args.length == 0) {
            sender.sendMessage(ChatColor.GOLD + "=== Legendary Reroll System ===");
            sender.sendMessage(ChatColor.YELLOW + "/lreroll gui " + ChatColor.GRAY + "- Open the synthesis GUI");
            sender.sendMessage(ChatColor.YELLOW + "/lreroll toggle <slot-index> " + ChatColor.GRAY + "- Toggle selection of party slot (0-5)");
            sender.sendMessage(ChatColor.YELLOW + "/lreroll execute " + ChatColor.GRAY + "- Synthesize selected legendaries");
            sender.sendMessage(ChatColor.YELLOW + "/lreroll reset " + ChatColor.GRAY + "- Clear your selections");
            if (sender.hasPermission("legendaryreroll.admin")) {
                sender.sendMessage(ChatColor.YELLOW + "/lreroll reload " + ChatColor.GRAY + "- Reload the configuration");
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("legendaryreroll.admin")) {
                sender.sendMessage(ChatColor.RED + "You do not have permission to reload LegendaryReroll config!");
                return true;
            }
            reloadConfig();
            rerollConfig.load(getConfig());
            sender.sendMessage(ChatColor.GREEN + "LegendaryReroll config reloaded!");
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage(ChatColor.RED + "This command can only be executed by players!");
            return true;
        }

        if (args[0].equalsIgnoreCase("toggle") && args.length >= 2) {
            try {
                int slot = Integer.parseInt(args[1]);
                rerollManager.toggleSelection(player, slot);
            } catch (NumberFormatException e) {
                player.sendMessage(ChatColor.RED + "Slot index must be a number!");
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("execute")) {
            rerollManager.executeReroll(player);
            return true;
        }

        if (args[0].equalsIgnoreCase("reset")) {
            rerollManager.clearSelections(player);
            player.sendMessage(ChatColor.GREEN + "Reroll selections cleared.");
            return true;
        }

        return true;
    }

    public static LegendaryRerollPlugin getInstance() {
        return instance;
    }
}
