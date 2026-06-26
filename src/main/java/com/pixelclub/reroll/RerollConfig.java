package com.pixelclub.reroll;

import lombok.Getter;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.*;

@Getter
public class RerollConfig {

    private boolean enabled;
    private int requiredPokemonCount;
    private double costMoney;
    private String costItemType;
    private int costItemAmount;
    private String costItemDisplayName;

    // Point values for tiers
    private final Map<String, Integer> tierPoints = new HashMap<>();

    // Species mapping to their tier
    private final Map<String, String> speciesToTier = new HashMap<>();

    // Weighted pools (Tier -> List of Species)
    private final Map<String, List<String>> tierPools = new HashMap<>();

    // Brackets (Score range -> Chances map)
    private final List<Bracket> brackets = new ArrayList<>();

    // Retain level rules
    private boolean retainLevel;
    private int defaultLevel;
    private int minLevel;

    // Shiny rates
    private double baseShinyChance;
    private double shinyBonusPerSacrifice;
    private double maxShinyChance;

    // IV rules
    private boolean transferIvs;
    private int guaranteedPerfectIvs;

    // Candidate card draw chances (5 slots)
    private double[] candidateChances;

    // Candidate reroll settings
    private double candidateRerollFlatCost;   // -1 = 10% of main cost
    private int maxCandidateRerollsPerSession; // 0 = unlimited

    // Success actions
    private boolean broadcastSuccess;
    private String broadcastMessage;
    private List<String> successCommands;

    // GUI Customization
    private String guiTitle;
    private final Map<String, Material> guiMaterials = new HashMap<>();
    private final Map<String, Integer> guiCmds = new HashMap<>();

    public void load(FileConfiguration config) {
        enabled = config.getBoolean("enabled", true);
        requiredPokemonCount = config.getInt("required_pokemon_count", 3);
        costMoney = config.getDouble("costs.money", 50000.0);
        costItemType = config.getString("costs.item.type", "minecraft:nether_star");
        costItemAmount = config.getInt("costs.item.amount", 0);
        costItemDisplayName = config.getString("costs.item.display_name", "&eNether Star");

        // Load points
        tierPoints.clear();
        ConfigurationSection pointsSec = config.getConfigurationSection("points");
        if (pointsSec != null) {
            for (String key : pointsSec.getKeys(false)) {
                tierPoints.put(key.toLowerCase(), pointsSec.getInt(key));
            }
        } else {
            tierPoints.put("primary_legendary", 40);
            tierPoints.put("secondary_legendary", 30);
            tierPoints.put("mythical", 20);
            tierPoints.put("ultra_beast", 10);
            tierPoints.put("paradox", 5);
        }

        // Load species classifications and build pools
        speciesToTier.clear();
        tierPools.clear();
        ConfigurationSection classificationSec = config.getConfigurationSection("classification");
        if (classificationSec != null) {
            for (String tierKey : classificationSec.getKeys(false)) {
                List<String> speciesList = classificationSec.getStringList(tierKey);
                List<String> cleanList = new ArrayList<>();
                for (String s : speciesList) {
                    String lower = s.trim().toLowerCase();
                    speciesToTier.put(lower, tierKey.toLowerCase());
                    cleanList.add(lower);
                }
                tierPools.put(tierKey.toLowerCase(), cleanList);
            }
        }

        // Load brackets
        brackets.clear();
        List<Map<?, ?>> bracketList = config.getMapList("brackets");
        for (Map<?, ?> rawMap : bracketList) {
            int min = rawMap.containsKey("min_points") ? ((Number) rawMap.get("min_points")).intValue() : 0;
            int max = rawMap.containsKey("max_points") ? ((Number) rawMap.get("max_points")).intValue() : 999;
            String name = rawMap.containsKey("name") ? rawMap.get("name").toString() : "Unknown";

            Map<String, Double> chances = new HashMap<>();
            Object chancesObj = rawMap.get("chances");
            if (chancesObj instanceof Map<?, ?> rawChances) {
                for (Map.Entry<?, ?> entry : rawChances.entrySet()) {
                    chances.put(entry.getKey().toString().toLowerCase(),
                            Double.parseDouble(entry.getValue().toString()));
                }
            }
            brackets.add(new Bracket(min, max, name, chances));
        }

        // General settings
        retainLevel = config.getBoolean("settings.retain_level", true);
        defaultLevel = config.getInt("settings.default_level", 70);
        minLevel = config.getInt("settings.min_level", 1);

        baseShinyChance = config.getDouble("settings.shiny.base_chance", 0.001);
        shinyBonusPerSacrifice = config.getDouble("settings.shiny.bonus_per_sacrificed_shiny", 0.05);
        maxShinyChance = config.getDouble("settings.shiny.max_chance", 1.0);

        transferIvs = config.getBoolean("settings.ivs.transfer_ivs", true);
        guaranteedPerfectIvs = config.getInt("settings.ivs.guaranteed_perfect_ivs", 3);

        // Candidate draw chances
        List<?> rawChances = config.getList("candidate_chances");
        if (rawChances != null && rawChances.size() == 5) {
            candidateChances = new double[5];
            for (int i = 0; i < 5; i++) {
                candidateChances[i] = Double.parseDouble(rawChances.get(i).toString());
            }
        } else {
            candidateChances = new double[]{35.0, 27.5, 17.5, 12.5, 7.5};
        }

        // Candidate reroll settings
        candidateRerollFlatCost = config.getDouble("candidate_reroll.flat_cost", -1.0);
        maxCandidateRerollsPerSession = config.getInt("candidate_reroll.max_per_session", 5);

        // Announcements
        broadcastSuccess = config.getBoolean("announcement.broadcast_success", true);
        broadcastMessage = config.getString("announcement.broadcast_message",
                "&f[&d&lREROLL&f] &a%player% &fhas sacrificed their Pokémon and obtained a &e%pokemon%&f!");
        successCommands = config.getStringList("announcement.success_commands");

        // GUI
        guiTitle = config.getString("gui.title", "&8Legendary Reroll Machine");
        guiMaterials.clear();
        guiCmds.clear();
        ConfigurationSection guiSec = config.getConfigurationSection("gui.items");
        if (guiSec != null) {
            for (String key : guiSec.getKeys(false)) {
                String matStr = guiSec.getString(key + ".material", "GRAY_STAINED_GLASS_PANE");
                int cmd = guiSec.getInt(key + ".custom_model_data", 0);
                try {
                    guiMaterials.put(key.toLowerCase(), Material.valueOf(matStr.toUpperCase()));
                } catch (IllegalArgumentException e) {
                    guiMaterials.put(key.toLowerCase(), Material.GRAY_STAINED_GLASS_PANE);
                }
                guiCmds.put(key.toLowerCase(), cmd);
            }
        }
    }

    public Material getGuiMaterial(String key, Material fallback) {
        return guiMaterials.getOrDefault(key.toLowerCase(), fallback);
    }

    public int getGuiCmd(String key) {
        return guiCmds.getOrDefault(key.toLowerCase(), 0);
    }

    public int getPointsForSpecies(String species) {
        String tier = speciesToTier.get(species.toLowerCase());
        if (tier == null) return 0;
        return tierPoints.getOrDefault(tier, 0);
    }

    public String getTierForSpecies(String species) {
        return speciesToTier.get(species.toLowerCase());
    }

    public Bracket getBracketForScore(int score) {
        for (Bracket b : brackets) {
            if (score >= b.getMinPoints() && score <= b.getMaxPoints()) return b;
        }
        return brackets.isEmpty() ? null : brackets.get(brackets.size() - 1);
    }

    /** Effective cost for rerolling candidate cards. */
    public double getEffectiveCandidateRerollCost() {
        return candidateRerollFlatCost >= 0 ? candidateRerollFlatCost : costMoney * 0.1;
    }

    @Getter
    public static class Bracket {
        private final int minPoints;
        private final int maxPoints;
        private final String name;
        private final Map<String, Double> chances;

        public Bracket(int minPoints, int maxPoints, String name, Map<String, Double> chances) {
            this.minPoints = minPoints;
            this.maxPoints = maxPoints;
            this.name = name;
            this.chances = chances;
        }

        public String getRandomTier(Random random) {
            double totalWeight = 0.0;
            for (double w : chances.values()) totalWeight += w;
            if (totalWeight <= 0) return null;

            double value = random.nextDouble() * totalWeight;
            double currentSum = 0.0;
            for (Map.Entry<String, Double> entry : chances.entrySet()) {
                currentSum += entry.getValue();
                if (currentSum >= value) return entry.getKey();
            }
            return chances.keySet().iterator().next();
        }
    }
}
