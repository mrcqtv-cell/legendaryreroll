package com.pixelclub.reroll;

import com.cobblemon.mod.common.pokemon.Pokemon;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Set;

public class RerollPlaceholders extends PlaceholderExpansion {

    private final LegendaryRerollPlugin plugin;

    public RerollPlaceholders(LegendaryRerollPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getAuthor() {
        return "PixelclubDev";
    }

    @Override
    public @NotNull String getIdentifier() {
        return "lreroll";
    }

    @Override
    public @NotNull String getVersion() {
        return "1.0.0";
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer offlinePlayer, @NotNull String params) {
        if (offlinePlayer == null || !offlinePlayer.isOnline()) {
            return "";
        }
        Player player = offlinePlayer.getPlayer();
        if (player == null) return "";

        RerollManager manager = plugin.getRerollManager();
        RerollConfig config = plugin.getRerollConfig();

        if (params.equals("selected_count")) {
            return String.valueOf(manager.getSelections(player).size());
        }

        if (params.equals("required_count")) {
            return String.valueOf(config.getRequiredPokemonCount());
        }

        if (params.equals("total_points")) {
            return String.valueOf(manager.calculateTotalScore(player));
        }

        if (params.equals("bracket_name")) {
            int score = manager.calculateTotalScore(player);
            RerollConfig.Bracket bracket = config.getBracketForScore(score);
            return bracket != null ? bracket.getName() : "None";
        }

        if (params.equals("can_execute")) {
            return String.valueOf(manager.canExecute(player));
        }

        if (params.equals("cost_money")) {
            return String.format("%,.0f", config.getCostMoney());
        }

        if (params.equals("cost_item_name")) {
            return config.getCostItemDisplayName();
        }

        if (params.equals("cost_item_amount")) {
            return String.valueOf(config.getCostItemAmount());
        }

        // Handle slot indices, format: party_slot_0_name
        if (params.startsWith("party_slot_")) {
            String[] parts = params.split("_");
            if (parts.length >= 4) {
                try {
                    int slotIndex = Integer.parseInt(parts[2]);
                    if (slotIndex >= 0 && slotIndex < 6) {
                        List<Pokemon> party = CobblemonBridge.getPartyPokemon(player);
                        if (slotIndex >= party.size() || party.get(slotIndex) == null) {
                            if (parts[3].equals("name")) return "Empty";
                            if (parts[3].equals("type")) return "None";
                            if (parts[3].equals("points")) return "0";
                            if (parts[3].equals("selected")) return "no";
                            return "";
                        }

                        Pokemon pokemon = party.get(slotIndex);
                        String species = CobblemonBridge.getSpeciesName(pokemon);

                        if (parts[3].equals("name")) {
                            String displayName = species.substring(0, 1).toUpperCase() + species.substring(1).replace("_", " ");
                            if (CobblemonBridge.isShiny(pokemon)) {
                                displayName = "§6✨ " + displayName;
                            }
                            return displayName;
                        }
                        if (parts[3].equals("type")) {
                            return species;
                        }
                        if (parts[3].equals("points")) {
                            return String.valueOf(config.getPointsForSpecies(species));
                        }
                        if (parts[3].equals("selected")) {
                            Set<Integer> sel = manager.getSelections(player);
                            return sel.contains(slotIndex) ? "yes" : "no";
                        }
                    }
                } catch (NumberFormatException ignored) {}
            }
        }

        return null;
    }
}
