package com.pixelclub.reroll.inventory;

import com.cobblemon.mod.common.pokemon.Pokemon;
import com.pixelclub.reroll.CobblemonBridge;
import com.pixelclub.reroll.CobblemonIconBridge;
import com.pixelclub.reroll.LegendaryRerollPlugin;
import com.pixelclub.reroll.RerollConfig;
import com.pixelclub.reroll.RerollManager;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public class RerollGUI {

    private static ItemStack createItem(Material material, String name, List<String> lore, int customModelData) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', name));
            List<String> cleanLore = new ArrayList<>();
            for (String l : lore) {
                cleanLore.add(ChatColor.translateAlternateColorCodes('&', l));
            }
            meta.setLore(cleanLore);
            if (customModelData > 0) {
                meta.setCustomModelData(customModelData);
            }
            item.setItemMeta(meta);
        }
        return item;
    }

    private static ItemStack createConfigItem(RerollConfig config, String key, Material fallbackMaterial, String name, List<String> lore) {
        Material mat = config.getGuiMaterial(key, fallbackMaterial);
        int cmd = config.getGuiCmd(key);
        return createItem(mat, name, lore, cmd);
    }

    private static ItemStack filler(RerollConfig config) {
        return createConfigItem(config, "filler", Material.GRAY_STAINED_GLASS_PANE, " ", new ArrayList<>());
    }

    public static void open(Player player, LegendaryRerollPlugin plugin) {
        RerollManager manager = plugin.getRerollManager();
        RerollConfig config = plugin.getRerollConfig();

        CustomGui gui = new CustomGui(54, ChatColor.translateAlternateColorCodes('&', config.getGuiTitle()));

        // Fill background
        for (int i = 0; i < 54; i++) {
            gui.setItem(i, filler(config));
        }

        List<Pokemon> party = CobblemonBridge.getPartyPokemon(player);
        Set<Integer> selectedSlots = manager.getSelections(player);

        // --- Info Book (Slot 3) ---
        int totalPoints = manager.calculateTotalScore(player);
        RerollConfig.Bracket bracket = config.getBracketForScore(totalPoints);
        String bracketName = bracket != null ? bracket.getName() : "None";

        List<String> statusLore = List.of(
                "&7Selected: &a" + selectedSlots.size() + "&7/&a" + config.getRequiredPokemonCount() + " &7Pokémon",
                "&7Total Quality Points: &e" + totalPoints + " pts",
                "&7Resulting Bracket: &d&l" + bracketName,
                "",
                "&bCosts Required:",
                "&7- Coins: &6$" + String.format("%,.0f", config.getCostMoney())
        );
        ItemStack statusItem = createConfigItem(config, "info_book", Material.BOOK, "&d&lReroll Status Summary", statusLore);
        gui.setItem(3, statusItem);

        // --- Center Title / Decoration (Slot 4) ---
        ItemStack titleDecor = createConfigItem(config, "title_decor", Material.LIME_STAINED_GLASS_PANE, "&d&lLegendary Reroll Machine", List.of("&7Sacrifice 3 legendaries to roll a new one."));
        gui.setItem(4, titleDecor);

        // --- View Rates / Rate Info Button (Slot 5) ---
        List<String> ratesLore = new ArrayList<>();
        ratesLore.add("&7Below are the chance brackets based on total points:");
        ratesLore.add("");
        for (RerollConfig.Bracket b : config.getBrackets()) {
            ratesLore.add("&b" + b.getName() + " (" + b.getMinPoints() + "-" + b.getMaxPoints() + " pts):");
            for (java.util.Map.Entry<String, Double> entry : b.getChances().entrySet()) {
                ratesLore.add(" &7- " + entry.getKey().replace("_", " ") + ": &e" + entry.getValue() + "%");
            }
        }
        ItemStack ratesItem = createConfigItem(config, "rates_button", Material.MAP, "&e&lView Synthesis Rates & Info", ratesLore);
        gui.setItem(5, ratesItem);

        // --- Render Party Slots (Centering: Slots 10, 11, 12 | Filler: 13 | Slots 14, 15, 16) ---
        int[] partySlots = {10, 11, 12, 14, 15, 16};
        gui.setItem(13, filler(config));

        for (int i = 0; i < 6; i++) {
            int guiSlot = partySlots[i];
            if (i < party.size() && party.get(i) != null) {
                Pokemon pokemon = party.get(i);
                String species = CobblemonBridge.getSpeciesName(pokemon);
                int points = config.getPointsForSpecies(species);
                boolean isSelected = selectedSlots.contains(i);
                boolean isEligible = config.getTierForSpecies(species) != null;

                ItemStack icon = CobblemonIconBridge.getPokemonBukkitItem(pokemon, plugin.getLogger());
                if (icon == null) {
                    icon = new ItemStack(isSelected ? Material.GOLDEN_APPLE : Material.APPLE);
                }

                ItemMeta meta = icon.getItemMeta();
                if (meta != null) {
                    String displayName = (isSelected ? "&a[Selected] " : "&f") + species.substring(0, 1).toUpperCase() + species.substring(1).replace("_", " ");
                    if (CobblemonBridge.isShiny(pokemon)) {
                        displayName = "§6✨ " + displayName;
                    }
                    meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', displayName));

                    List<String> rawLore = new ArrayList<>();
                    if (isEligible) {
                        rawLore.add("&7Rarity Tier: &b" + config.getTierForSpecies(species).replace("_", " "));
                        rawLore.add("&7Quality Points: &e" + points + " pts");
                        rawLore.add("&7Level: &f" + CobblemonBridge.getLevel(pokemon));
                        rawLore.add("");
                        rawLore.add(isSelected ? "&a▶ Click to DESELECT this Pokémon" : "&e▶ Click to SELECT this Pokémon");
                    } else {
                        rawLore.add("&c&lNot Eligible for Reroll");
                        rawLore.add("&7Only Paradox, UB, Mythical, or Legendaries.");
                    }

                    // Translate Color Codes on Lore!
                    List<String> coloredLore = new ArrayList<>();
                    for (String line : rawLore) {
                        coloredLore.add(ChatColor.translateAlternateColorCodes('&', line));
                    }
                    meta.setLore(coloredLore);
                    icon.setItemMeta(meta);
                }

                final int slotIndex = i;
                gui.setItem(guiSlot, icon, event -> {
                    if (isEligible) {
                        manager.toggleSelection(player, slotIndex);
                        open(player, plugin); // Refresh GUI
                    } else {
                        player.sendMessage(ChatColor.RED + "This Pokémon is not eligible!");
                    }
                });
            } else {
                ItemStack emptyItem = createConfigItem(config, "party_empty", Material.BARRIER, "&cSlot " + (i + 1) + ": Empty", List.of("&7No Pokémon in this party slot."));
                gui.setItem(guiSlot, emptyItem);
            }
        }

        // --- Render Sacrifice Slots (Centering: Slots 20, 22, 24 | Fillers: 19, 21, 23, 25) ---
        int[] sacrificeSlots = {20, 22, 24};
        List<Integer> selectedList = new ArrayList<>(selectedSlots);

        for (int i = 0; i < 3; i++) {
            int guiSlot = sacrificeSlots[i];
            if (i < selectedList.size()) {
                int partyIndex = selectedList.get(i);
                if (partyIndex < party.size() && party.get(partyIndex) != null) {
                    Pokemon pokemon = party.get(partyIndex);
                    String species = CobblemonBridge.getSpeciesName(pokemon);
                    int points = config.getPointsForSpecies(species);

                    ItemStack icon = CobblemonIconBridge.getPokemonBukkitItem(pokemon, plugin.getLogger());
                    if (icon == null) {
                        icon = new ItemStack(Material.GOLDEN_APPLE);
                    }

                    ItemMeta meta = icon.getItemMeta();
                    if (meta != null) {
                        String name = "&a&lSacrifice slot " + (i + 1) + ": &f" + species.substring(0, 1).toUpperCase() + species.substring(1);
                        meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', name));
                        meta.setLore(List.of(
                                ChatColor.translateAlternateColorCodes('&', "&7Points: &e" + points + " pts"),
                                ChatColor.translateAlternateColorCodes('&', "&cClick to remove this Pokémon from synthesis")
                        ));
                        icon.setItemMeta(meta);
                    }

                    gui.setItem(guiSlot, icon, event -> {
                        manager.toggleSelection(player, partyIndex);
                        open(player, plugin); // Refresh GUI
                    });
                }
            } else {
                ItemStack emptyItem = createConfigItem(config, "sacrifice_empty", Material.RED_STAINED_GLASS_PANE, "&cSacrifice Slot " + (i + 1), List.of("&7Select a Pokémon from your party above."));
                gui.setItem(guiSlot, emptyItem);
            }
        }

        // --- Render Candidates Preview Row (Centering: Slots 29, 30, 31, 32, 33 | Fillers: 27, 28, 34, 35) ---
        List<RerollManager.Candidate> candidates = manager.getOrCreateCandidates(player);
        int[] candidateSlots = {29, 30, 31, 32, 33};

        for (int i = 0; i < 5; i++) {
            int guiSlot = candidateSlots[i];
            if (i < candidates.size()) {
                RerollManager.Candidate cand = candidates.get(i);
                String species = cand.getSpecies();
                double chance = cand.getChance();
                String tier = config.getTierForSpecies(species);

                ItemStack icon = CobblemonIconBridge.getPokemonBukkitItem(species, plugin.getLogger());
                if (icon == null) {
                    icon = new ItemStack(Material.PAPER);
                }

                ItemMeta meta = icon.getItemMeta();
                if (meta != null) {
                    String name = "&e&lCandidate #" + (i + 1) + ": &f" + species.substring(0, 1).toUpperCase() + species.substring(1).replace("_", " ");
                    meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', name));
                    meta.setLore(List.of(
                            ChatColor.translateAlternateColorCodes('&', "&7Chance to Roll: &b" + chance + "%"),
                            ChatColor.translateAlternateColorCodes('&', "&7Rarity Group: &7" + (tier != null ? tier.replace("_", " ") : "Unknown"))
                    ));
                    icon.setItemMeta(meta);
                }
                gui.setItem(guiSlot, icon);
            } else {
                ItemStack emptyItem = createConfigItem(config, "candidate_locked", Material.BARRIER, "&cLocked Candidate Slot", List.of("&7Requires " + config.getRequiredPokemonCount() + " sacrificed Pokémon."));
                gui.setItem(guiSlot, emptyItem);
            }
        }

        // --- Reset Button (Slot 38) ---
        ItemStack resetItem = createConfigItem(config, "reset_button", Material.REDSTONE_BLOCK, "&c&lReset Selections", List.of("&7Clears all currently selected Pokémon."));
        gui.setItem(38, resetItem, event -> {
            manager.clearSelections(player);
            open(player, plugin);
        });

        // --- Reroll Candidates Button (Slot 39) ---
        double candRerollCost = config.getEffectiveCandidateRerollCost();
        int rerollsUsed = manager.getCandidateRerollCount(player);
        int maxRerolls = config.getMaxCandidateRerollsPerSession();
        String limitDisplay = maxRerolls > 0 ? String.valueOf(maxRerolls) : "∞";
        boolean rerollsExhausted = maxRerolls > 0 && rerollsUsed >= maxRerolls;

        List<String> candRerollLore = new ArrayList<>();
        candRerollLore.add("&7Rolls 5 new candidate cards below.");
        candRerollLore.add("&7Cost: &c$" + String.format("%,.0f", candRerollCost));
        candRerollLore.add("&7Uses this session: &e" + rerollsUsed + "&7/&e" + limitDisplay);
        if (rerollsExhausted) {
            candRerollLore.add("");
            candRerollLore.add("&c&lMax rerolls reached!");
        } else {
            candRerollLore.add("");
            candRerollLore.add("&e&lClick to Reroll Candidates!");
        }
        ItemStack candRerollItem = createConfigItem(config, "reroll_candidates_button", Material.GOLD_NUGGET, "&e&lReroll Candidates Row", candRerollLore);
        gui.setItem(39, candRerollItem, event -> {
            if (selectedSlots.size() == config.getRequiredPokemonCount()) {
                if (manager.rerollCandidates(player)) {
                    open(player, plugin);
                }
            } else {
                player.sendMessage(ChatColor.RED + "You must first select exactly "
                        + config.getRequiredPokemonCount() + " Pokémon to roll candidates!");
            }
        });

        // --- Execute Button (Slot 40) ---
        boolean canExecute = manager.canExecute(player);
        if (canExecute) {
            ItemStack executeItem = createConfigItem(config, "execute_button_ready", Material.BEACON, "&a&lExecute Synthesis / Reroll", List.of("&7Ready to synthesize!", "&eClick to start synthesis & select reward!"));
            gui.setItem(40, executeItem, event -> {
                manager.executeReroll(player);
                player.closeInventory();
            });
        } else {
            ItemStack executeItem = createConfigItem(config, "execute_button_locked", Material.BARRIER, "&c&lCannot Execute Reroll", List.of(
                    "&7Requirements not met.",
                    "&7Ensure correct selection count &",
                    "&7you have enough Money."
            ));
            gui.setItem(40, executeItem);
        }

        // --- Close Button (Slot 42) ---
        ItemStack closeItem = createConfigItem(config, "close_button", Material.BARRIER, "&c&lClose Menu", new ArrayList<>());
        gui.setItem(42, closeItem, event -> player.closeInventory());

        gui.open(player);
    }
}
