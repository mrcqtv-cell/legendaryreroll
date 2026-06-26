package com.pixelclub.reroll;

import com.cobblemon.mod.common.api.pokemon.stats.Stat;
import com.cobblemon.mod.common.pokemon.Pokemon;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class RerollManager {

    public static class Candidate {
        private final String species;
        private final double chance;

        public Candidate(String species, double chance) {
            this.species = species;
            this.chance = chance;
        }

        public String getSpecies() { return species; }
        public double getChance() { return chance; }
    }

    private final LegendaryRerollPlugin plugin;

    // LinkedHashSet preserves insertion order → stable sacrifice-slot display
    private final Map<UUID, Set<Integer>> selections = new ConcurrentHashMap<>();
    private final Map<UUID, List<Candidate>> playerCandidates = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> candidateRerollCount = new ConcurrentHashMap<>();
    private final Random random = new Random();

    public RerollManager(LegendaryRerollPlugin plugin) {
        this.plugin = plugin;
    }

    public Set<Integer> getSelections(Player player) {
        return selections.computeIfAbsent(player.getUniqueId(), k -> new LinkedHashSet<>());
    }

    public int getCandidateRerollCount(Player player) {
        return candidateRerollCount.getOrDefault(player.getUniqueId(), 0);
    }

    public void clearSelections(Player player) {
        selections.remove(player.getUniqueId());
        playerCandidates.remove(player.getUniqueId());
        candidateRerollCount.remove(player.getUniqueId());
        plugin.getRerollLogger().logReset(player);
    }

    // -----------------------------------------------------------------------
    // Candidate generation
    // -----------------------------------------------------------------------

    public List<Candidate> getOrCreateCandidates(Player player) {
        UUID uuid = player.getUniqueId();
        RerollConfig config = plugin.getRerollConfig();
        Set<Integer> sel = getSelections(player);

        if (sel.size() != config.getRequiredPokemonCount()) {
            playerCandidates.remove(uuid);
            return Collections.emptyList();
        }

        if (playerCandidates.containsKey(uuid)) {
            return playerCandidates.get(uuid);
        }

        int totalPoints = calculateTotalScore(player);
        RerollConfig.Bracket bracket = config.getBracketForScore(totalPoints);
        if (bracket == null) return Collections.emptyList();

        double[] rawChances = config.getCandidateChances();
        List<Candidate> list = new ArrayList<>();

        for (int i = 0; i < 5; i++) {
            String tier = bracket.getRandomTier(random);
            if (tier != null && config.getTierPools().containsKey(tier)) {
                List<String> pool = config.getTierPools().get(tier);
                if (!pool.isEmpty()) {
                    String species = pool.get(random.nextInt(pool.size()));
                    list.add(new Candidate(species, rawChances[i]));
                }
            }
        }

        // Normalize chances if fewer than 5 candidates were generated
        // so probabilities always sum to 100% and the fallback slot isn't over-represented
        if (!list.isEmpty() && list.size() < 5) {
            double usedChance = list.stream().mapToDouble(Candidate::getChance).sum();
            if (usedChance > 0 && usedChance < 100.0) {
                double scale = 100.0 / usedChance;
                List<Candidate> normalized = new ArrayList<>();
                for (Candidate c : list) {
                    normalized.add(new Candidate(c.getSpecies(), c.getChance() * scale));
                }
                list = normalized;
            }
        }

        playerCandidates.put(uuid, list);
        return list;
    }

    // -----------------------------------------------------------------------
    // Selection toggling
    // -----------------------------------------------------------------------

    public boolean toggleSelection(Player player, int slotIndex) {
        if (slotIndex < 0 || slotIndex >= 6) {
            player.sendMessage(ChatColor.RED + "Invalid slot index!");
            return false;
        }

        List<Pokemon> party = CobblemonBridge.getPartyPokemon(player);
        if (slotIndex >= party.size() || party.get(slotIndex) == null) {
            player.sendMessage(ChatColor.RED + "No Pokémon in this slot!");
            return false;
        }

        Pokemon pokemon = party.get(slotIndex);
        String species = CobblemonBridge.getSpeciesName(pokemon);
        String tier = plugin.getRerollConfig().getTierForSpecies(species);

        if (tier == null) {
            player.sendMessage(ChatColor.RED + "This Pokémon (" + species + ") is not eligible for Legendary Reroll!");
            return false;
        }

        Set<Integer> playerSel = getSelections(player);
        playerCandidates.remove(player.getUniqueId());

        if (playerSel.contains(slotIndex)) {
            playerSel.remove(slotIndex);
            player.sendMessage(ChatColor.YELLOW + "Deselected " + species + " (Slot " + (slotIndex + 1) + ").");
            return true;
        } else {
            if (playerSel.size() >= plugin.getRerollConfig().getRequiredPokemonCount()) {
                player.sendMessage(ChatColor.RED + "You can only select up to "
                        + plugin.getRerollConfig().getRequiredPokemonCount() + " Pokémon!");
                return false;
            }
            playerSel.add(slotIndex);
            player.sendMessage(ChatColor.GREEN + "Selected " + species + " (Slot " + (slotIndex + 1) + ") - "
                    + plugin.getRerollConfig().getPointsForSpecies(species) + " points.");
            return true;
        }
    }

    // -----------------------------------------------------------------------
    // Execute check
    // -----------------------------------------------------------------------

    public boolean canExecute(Player player) {
        RerollConfig config = plugin.getRerollConfig();
        Set<Integer> sel = getSelections(player);
        if (sel.size() != config.getRequiredPokemonCount()) return false;

        if (plugin.getEconomy() != null && config.getCostMoney() > 0) {
            if (!plugin.getEconomy().has(player, config.getCostMoney())) return false;
        }
        if (config.getCostItemAmount() > 0 && config.getCostItemType() != null && !config.getCostItemType().isEmpty()) {
            if (!hasRequiredItems(player, config.getCostItemType(), config.getCostItemAmount())) return false;
        }
        return true;
    }

    public int calculateTotalScore(Player player) {
        RerollConfig config = plugin.getRerollConfig();
        List<Pokemon> party = CobblemonBridge.getPartyPokemon(player);
        Set<Integer> sel = getSelections(player);
        int total = 0;
        for (int idx : sel) {
            if (idx < party.size() && party.get(idx) != null) {
                String species = CobblemonBridge.getSpeciesName(party.get(idx));
                total += config.getPointsForSpecies(species);
            }
        }
        return total;
    }

    // -----------------------------------------------------------------------
    // Execute reroll  — fixed ordering + rollback + shiny cap + re-validation
    // -----------------------------------------------------------------------

    public void executeReroll(Player player) {
        RerollConfig config = plugin.getRerollConfig();
        RerollLogger logger = plugin.getRerollLogger();

        if (!config.isEnabled()) {
            player.sendMessage(ChatColor.RED + "Legendary Reroll system is currently disabled!");
            return;
        }

        Set<Integer> sel = getSelections(player);
        if (sel.size() != config.getRequiredPokemonCount()) {
            player.sendMessage(ChatColor.RED + "You must select exactly " + config.getRequiredPokemonCount() + " Pokémon to reroll!");
            return;
        }

        // --- 1. Collect party data & validate each selected Pokémon ---
        List<Pokemon> party = CobblemonBridge.getPartyPokemon(player);
        List<Pokemon> selectedPokemon = new ArrayList<>();
        List<Map<Stat, Integer>> ivSnapshots = new ArrayList<>();
        int levelSum = 0;
        int shinyCount = 0;

        for (int idx : sel) {
            if (idx >= party.size() || party.get(idx) == null) {
                player.sendMessage(ChatColor.RED + "Reroll failed! One of your selected slots is now empty.");
                logger.logFailure(player, "Selected slot " + idx + " is empty at execute time");
                return;
            }
            Pokemon p = party.get(idx);
            String species = CobblemonBridge.getSpeciesName(p);

            // Re-validate eligibility: prevents exploit where player swaps party before execute
            if (config.getTierForSpecies(species) == null) {
                player.sendMessage(ChatColor.RED + "Reroll failed! " + species
                        + " in slot " + (idx + 1) + " is no longer eligible (party may have changed).");
                logger.logFailure(player, "Species " + species + " in slot " + idx + " not eligible at execute time");
                return;
            }

            selectedPokemon.add(p);
            ivSnapshots.add(CobblemonBridge.getIvs(p));

            int lvl = CobblemonBridge.getLevel(p);
            levelSum += (lvl > 0) ? lvl : config.getDefaultLevel();
            if (CobblemonBridge.isShiny(p)) shinyCount++;
        }

        // --- 2. Economy checks ---
        if (plugin.getEconomy() != null && config.getCostMoney() > 0) {
            if (!plugin.getEconomy().has(player, config.getCostMoney())) {
                player.sendMessage(ChatColor.RED + "Reroll failed! Not enough money (Cost: $" + (int) config.getCostMoney() + ").");
                logger.logFailure(player, "Insufficient balance — needs $" + (int) config.getCostMoney());
                return;
            }
        }
        if (config.getCostItemAmount() > 0 && config.getCostItemType() != null && !config.getCostItemType().isEmpty()) {
            if (!hasRequiredItems(player, config.getCostItemType(), config.getCostItemAmount())) {
                player.sendMessage(ChatColor.RED + "Reroll failed! Missing required items: "
                        + config.getCostItemAmount() + "x " + config.getCostItemDisplayName());
                logger.logFailure(player, "Insufficient items — needs " + config.getCostItemAmount()
                        + "x " + config.getCostItemType());
                return;
            }
        }

        // --- 3. Get candidates & roll outcome ---
        List<Candidate> candidates = getOrCreateCandidates(player);
        if (candidates.isEmpty()) {
            player.sendMessage(ChatColor.RED + "Reroll failed! No candidates could be generated.");
            logger.logFailure(player, "No candidates generated — check bracket config");
            return;
        }

        String outputSpecies = rollCandidate(candidates);
        int targetLevel = config.isRetainLevel()
                ? Math.max(config.getMinLevel(), levelSum / selectedPokemon.size())
                : config.getDefaultLevel();

        // Shiny: capped at maxShinyChance
        double shinyChance = Math.min(config.getMaxShinyChance(),
                config.getBaseShinyChance() + (shinyCount * config.getShinyBonusPerSacrifice()));
        boolean targetShiny = random.nextDouble() < shinyChance;

        // IV inheritance (snapshot taken before removal)
        Map<Stat, Integer> inheritedIvs = config.isTransferIvs()
                ? CobblemonBridge.inheritRandomIvs(ivSnapshots, config.getGuaranteedPerfectIvs(), random)
                : null;

        // Determine bracket name for logging
        int totalPoints = calculateTotalScore(player);
        RerollConfig.Bracket bracket = config.getBracketForScore(totalPoints);
        String bracketName = bracket != null ? bracket.getName() : "Unknown";

        // --- 4. REMOVE POKÉMON (before payment — rollback if any removal fails) ---
        List<Pokemon> successfullyRemoved = new ArrayList<>();
        for (Pokemon p : selectedPokemon) {
            if (CobblemonBridge.removePokemonFromParty(player, p)) {
                successfullyRemoved.add(p);
            } else {
                // Rollback: restore already-removed Pokémon
                for (Pokemon restored : successfullyRemoved) {
                    CobblemonBridge.addPokemonToParty(player, restored);
                }
                player.sendMessage(ChatColor.RED
                        + "Reroll failed! Could not remove a Pokémon from your party. No changes were made.");
                logger.logFailure(player, "removePokemonFromParty failed — rollback applied, no payment taken");
                return;
            }
        }

        // --- 5. Deduct payment (only after all removals confirmed) ---
        if (plugin.getEconomy() != null && config.getCostMoney() > 0) {
            plugin.getEconomy().withdrawPlayer(player, config.getCostMoney());
        }
        if (config.getCostItemAmount() > 0 && config.getCostItemType() != null && !config.getCostItemType().isEmpty()) {
            deductRequiredItems(player, config.getCostItemType(), config.getCostItemAmount());
        }

        // --- 6. Add new Pokémon ---
        boolean added = CobblemonBridge.createAndAddToParty(player, outputSpecies, targetLevel, targetShiny, inheritedIvs);
        if (!added) {
            plugin.getLogger().warning("[LegendaryReroll] Direct API add failed for "
                    + player.getName() + ", falling back to pokegive command.");
            StringBuilder spec = new StringBuilder(outputSpecies)
                    .append(" level=").append(targetLevel);
            if (targetShiny) spec.append(" shiny=true");
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                    String.format("pokegive %s %s", player.getName(), spec));
        }

        // --- 7. Log transaction ---
        logger.logSuccess(player, selectedPokemon, config, outputSpecies,
                targetLevel, targetShiny, inheritedIvs, bracketName, config.getCostMoney());

        // --- 8. Clear state, effects & announcements ---
        clearSelectionsQuiet(player); // internal clear — no reset log (already logged as success)

        player.playSound(player.getLocation(), org.bukkit.Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f);
        player.playSound(player.getLocation(), org.bukkit.Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 0.8f);

        String cleanSpeciesName = capitalizeSpecies(outputSpecies);
        if (targetShiny) cleanSpeciesName = "✨ Shiny " + cleanSpeciesName;

        if (config.isBroadcastSuccess()) {
            String msg = ChatColor.translateAlternateColorCodes('&', config.getBroadcastMessage()
                    .replace("%player%", player.getName())
                    .replace("%pokemon%", cleanSpeciesName));
            Bukkit.broadcastMessage(msg);
        }

        for (String cmd : config.getSuccessCommands()) {
            String formatted = cmd
                    .replace("%player%", player.getName())
                    .replace("%pokemon%", outputSpecies)
                    .replace("%level%", String.valueOf(targetLevel))
                    .replace("%shiny%", String.valueOf(targetShiny));
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), formatted);
        }

        player.sendMessage(ChatColor.GREEN + "Legendary Reroll completed! You received a level "
                + targetLevel + " " + cleanSpeciesName + "!");
    }

    // -----------------------------------------------------------------------
    // Candidate reroll  — flat cost + session limit
    // -----------------------------------------------------------------------

    public boolean rerollCandidates(Player player) {
        RerollConfig config = plugin.getRerollConfig();
        RerollLogger logger = plugin.getRerollLogger();

        // Check session reroll limit
        int max = config.getMaxCandidateRerollsPerSession();
        if (max > 0) {
            int used = candidateRerollCount.getOrDefault(player.getUniqueId(), 0);
            if (used >= max) {
                player.sendMessage(ChatColor.RED + "You have reached the maximum candidate rerolls ("
                        + max + ") for this session!");
                return false;
            }
        }

        double cost = config.getEffectiveCandidateRerollCost();
        if (plugin.getEconomy() != null && cost > 0) {
            if (!plugin.getEconomy().has(player, cost)) {
                player.sendMessage(ChatColor.RED + "Not enough money to reroll candidates (Cost: $" + (int) cost + ")!");
                return false;
            }
            plugin.getEconomy().withdrawPlayer(player, cost);
        }

        int attempt = candidateRerollCount.merge(player.getUniqueId(), 1, Integer::sum);
        playerCandidates.remove(player.getUniqueId());

        String limitStr = max > 0 ? String.valueOf(max) : "∞";
        player.sendMessage(ChatColor.GREEN + "Rerolled candidate cards for $" + (int) cost
                + "! (" + attempt + "/" + limitStr + ")");

        logger.logCandidateReroll(player, cost, attempt, max);
        return true;
    }

    // -----------------------------------------------------------------------
    // Private helpers
    // -----------------------------------------------------------------------

    /** Rolls one candidate using weighted chance. Normalizes if sum < 100. */
    private String rollCandidate(List<Candidate> candidates) {
        double total = candidates.stream().mapToDouble(Candidate::getChance).sum();
        double roll = random.nextDouble() * total;
        double sum = 0.0;
        for (Candidate c : candidates) {
            sum += c.getChance();
            if (roll <= sum) return c.getSpecies();
        }
        return candidates.get(0).getSpecies();
    }

    /** clearSelections without writing a reset log entry (used after successful execute). */
    private void clearSelectionsQuiet(Player player) {
        selections.remove(player.getUniqueId());
        playerCandidates.remove(player.getUniqueId());
        candidateRerollCount.remove(player.getUniqueId());
    }

    private String capitalizeSpecies(String species) {
        return species.substring(0, 1).toUpperCase() + species.substring(1).replace("_", " ");
    }

    private boolean hasRequiredItems(Player player, String itemType, int amount) {
        Material mat = getMaterial(itemType);
        if (mat == null) return false;
        int count = 0;
        for (ItemStack item : player.getInventory().getContents()) {
            if (item != null && item.getType() == mat) count += item.getAmount();
        }
        return count >= amount;
    }

    private void deductRequiredItems(Player player, String itemType, int amount) {
        Material mat = getMaterial(itemType);
        if (mat == null) return;
        int remaining = amount;
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            ItemStack item = contents[i];
            if (item != null && item.getType() == mat) {
                if (item.getAmount() <= remaining) {
                    remaining -= item.getAmount();
                    contents[i] = null;
                } else {
                    item.setAmount(item.getAmount() - remaining);
                    remaining = 0;
                }
            }
            if (remaining <= 0) break;
        }
        player.getInventory().setContents(contents);
    }

    private Material getMaterial(String itemType) {
        String clean = itemType.toLowerCase();
        if (clean.contains(":")) clean = clean.split(":")[1];
        try {
            return Material.valueOf(clean.toUpperCase());
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("[LegendaryReroll] Invalid material: " + itemType);
            return null;
        }
    }
}
