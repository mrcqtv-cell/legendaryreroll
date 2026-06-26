package com.pixelclub.reroll;

import com.cobblemon.mod.common.api.pokemon.stats.Stat;
import com.cobblemon.mod.common.api.pokemon.stats.Stats;
import com.cobblemon.mod.common.pokemon.Pokemon;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;

import java.lang.reflect.Method;
import java.util.*;

public final class CobblemonBridge {

    static final Stat[] STAT_ORDER = {
        Stats.HP,
        Stats.ATTACK,
        Stats.DEFENCE,
        Stats.SPECIAL_ATTACK,
        Stats.SPECIAL_DEFENCE,
        Stats.SPEED
    };

    private static boolean checked = false;
    private static boolean present = false;

    private CobblemonBridge() {}

    public static boolean isCobblemonPresent() {
        if (!checked) {
            try {
                Class.forName("com.cobblemon.mod.common.Cobblemon");
                present = true;
            } catch (ClassNotFoundException e) {
                present = false;
            }
            checked = true;
        }
        return present;
    }

    public static Pokemon getPokemon(Entity entity) {
        if (!isCobblemonPresent() || entity == null) return null;
        try {
            Object handle = entity.getClass().getMethod("getHandle").invoke(entity);
            if (handle != null) {
                Method getPokemonMethod = null;
                try {
                    getPokemonMethod = handle.getClass().getMethod("getPokemon");
                } catch (NoSuchMethodException ignored) {}
                if (getPokemonMethod != null) {
                    return (Pokemon) getPokemonMethod.invoke(handle);
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    static Object getPartyStore(Player player) {
        try {
            Object handle = player.getClass().getMethod("getHandle").invoke(player);
            Object storage = com.cobblemon.mod.common.Cobblemon.INSTANCE.getStorage();
            for (Method m : storage.getClass().getMethods()) {
                if (m.getName().equals("getParty") && m.getParameterCount() == 1) {
                    try {
                        return m.invoke(storage, handle);
                    } catch (Exception ignored) {}
                }
            }
            for (Method m : storage.getClass().getMethods()) {
                if (m.getName().equals("getParty") && m.getParameterCount() == 1
                        && m.getParameterTypes()[0].equals(UUID.class)) {
                    try {
                        return m.invoke(storage, player.getUniqueId());
                    } catch (Exception ignored) {}
                }
            }
        } catch (Exception e) {
            org.bukkit.Bukkit.getLogger().warning("[LegendaryReroll] Failed to get party store: " + e.getMessage());
        }
        return null;
    }

    public static List<Pokemon> getPartyPokemon(Player player) {
        if (!isCobblemonPresent() || player == null) return Collections.emptyList();
        try {
            Object party = getPartyStore(player);
            if (party instanceof Iterable<?> iterable) {
                List<Pokemon> list = new ArrayList<>();
                for (Object obj : iterable) {
                    if (obj instanceof Pokemon p) list.add(p);
                }
                return list;
            }
        } catch (Exception e) {
            org.bukkit.Bukkit.getLogger().warning("[LegendaryReroll] Error getting party for " + player.getName() + ": " + e.getMessage());
        }
        return Collections.emptyList();
    }

    public static boolean removePokemonFromParty(Player player, Pokemon pokemon) {
        if (!isCobblemonPresent() || player == null || pokemon == null) return false;
        try {
            Object party = getPartyStore(player);
            if (party != null) {
                for (Method m : party.getClass().getMethods()) {
                    if (m.getName().equals("remove") && m.getParameterCount() == 1
                            && m.getParameterTypes()[0].isAssignableFrom(Pokemon.class)) {
                        Object result = m.invoke(party, pokemon);
                        if (result instanceof Boolean b) return b;
                        return true; // void remove — assume success
                    }
                }
            }
        } catch (Exception e) {
            org.bukkit.Bukkit.getLogger().warning("[LegendaryReroll] Error removing pokemon for " + player.getName() + ": " + e.getMessage());
        }
        return false;
    }

    /** Re-adds an existing Pokemon object back to the party (used for rollback). */
    public static boolean addPokemonToParty(Player player, Pokemon pokemon) {
        if (!isCobblemonPresent() || player == null || pokemon == null) return false;
        try {
            Object party = getPartyStore(player);
            if (party == null) return false;
            for (Method m : party.getClass().getMethods()) {
                if (m.getName().equals("add") && m.getParameterCount() == 1) {
                    try {
                        m.invoke(party, pokemon);
                        return true;
                    } catch (Exception ignored) {}
                }
            }
        } catch (Exception e) {
            org.bukkit.Bukkit.getLogger().warning("[LegendaryReroll] Error re-adding pokemon for " + player.getName() + ": " + e.getMessage());
        }
        return false;
    }

    // -----------------------------------------------------------------------
    // IV helpers
    // -----------------------------------------------------------------------

    /** Returns a snapshot of all 6 IVs for a Pokémon, keyed by Stat. */
    public static Map<Stat, Integer> getIvs(Pokemon pokemon) {
        Map<Stat, Integer> result = new LinkedHashMap<>();
        if (pokemon == null || pokemon.getIvs() == null) {
            for (Stat s : STAT_ORDER) result.put(s, 0);
            return result;
        }
        for (Stat s : STAT_ORDER) {
            Integer val = pokemon.getIvs().get(s);
            result.put(s, val != null ? val : 0);
        }
        return result;
    }

    /**
     * For each of the 6 stats, picks the IV value randomly from one of the
     * source snapshots. Then upgrades {@code guaranteedPerfectIvs} random stats
     * to 31.
     */
    public static Map<Stat, Integer> inheritRandomIvs(
            List<Map<Stat, Integer>> snapshots,
            int guaranteedPerfectIvs,
            Random random) {

        if (snapshots == null || snapshots.isEmpty()) {
            Map<Stat, Integer> fallback = new LinkedHashMap<>();
            for (Stat s : STAT_ORDER) fallback.put(s, random.nextInt(32));
            return fallback;
        }

        Map<Stat, Integer> inherited = new LinkedHashMap<>();
        for (Stat stat : STAT_ORDER) {
            Map<Stat, Integer> donor = snapshots.get(random.nextInt(snapshots.size()));
            inherited.put(stat, donor.getOrDefault(stat, random.nextInt(32)));
        }

        // Upgrade N random stats to 31
        if (guaranteedPerfectIvs > 0) {
            List<Stat> statList = new ArrayList<>(Arrays.asList(STAT_ORDER));
            Collections.shuffle(statList, random);
            int count = Math.min(guaranteedPerfectIvs, statList.size());
            for (int i = 0; i < count; i++) inherited.put(statList.get(i), 31);
        }

        return inherited;
    }

    /**
     * Creates a new Pokémon via the Cobblemon API, applies level / shiny / IVs,
     * and adds it directly to the player's party.
     */
    public static boolean createAndAddToParty(Player player, String species, int level,
                                               boolean shiny, Map<Stat, Integer> ivs) {
        if (!isCobblemonPresent() || player == null) return false;
        try {
            String spec = species.toLowerCase() + " level=" + level;
            Pokemon newPokemon = com.cobblemon.mod.common.api.pokemon.PokemonProperties.Companion
                    .parse(spec, " ", "=")
                    .create();
            if (newPokemon == null) return false;

            if (shiny) newPokemon.setShiny(true);

            if (ivs != null && !ivs.isEmpty() && newPokemon.getIvs() != null) {
                for (Map.Entry<Stat, Integer> entry : ivs.entrySet()) {
                    try {
                        newPokemon.getIvs().set(entry.getKey(), entry.getValue());
                    } catch (Exception ignored) {}
                }
            }

            return addPokemonToParty(player, newPokemon);
        } catch (Exception e) {
            org.bukkit.Bukkit.getLogger().warning("[LegendaryReroll] Error creating pokemon for "
                    + player.getName() + ": " + e.getMessage());
        }
        return false;
    }

    // -----------------------------------------------------------------------
    // Simple accessors
    // -----------------------------------------------------------------------

    public static boolean isShiny(Pokemon pokemon) {
        if (pokemon == null) return false;
        return pokemon.getShiny();
    }

    public static int getLevel(Pokemon pokemon) {
        if (pokemon == null) return 1;
        return pokemon.getLevel();
    }

    public static String getSpeciesName(Pokemon pokemon) {
        if (pokemon == null || pokemon.getSpecies() == null) return "";
        return pokemon.getSpecies().getName();
    }

    public static int getIvSum(Pokemon pokemon) {
        if (pokemon == null || pokemon.getIvs() == null) return 0;
        int sum = 0;
        for (Stat stat : STAT_ORDER) {
            Integer val = pokemon.getIvs().get(stat);
            if (val != null) sum += val;
        }
        return sum;
    }
}
