package com.pixelclub.reroll;

import com.cobblemon.mod.common.pokemon.Pokemon;
import com.cobblemon.mod.common.pokemon.Species;
import org.bukkit.inventory.ItemStack;

import java.lang.reflect.Method;
import java.util.Set;
import java.util.logging.Logger;

public final class CobblemonIconBridge {

    private CobblemonIconBridge() {}

    public static ItemStack getPokemonBukkitItem(Species species, Logger log) {
        Pokemon pokemon = new Pokemon();
        pokemon.setSpecies(species);
        return getPokemonBukkitItem(pokemon, log);
    }

    public static ItemStack getPokemonBukkitItem(String propertiesStr, Logger log) {
        try {
            Class<?> propertiesClass = Class.forName("com.cobblemon.mod.common.api.pokemon.PokemonProperties");
            Object companion = propertiesClass.getField("Companion").get(null);
            Object properties = companion.getClass().getMethod("parse", String.class).invoke(companion, propertiesStr);
            Object pokemon = properties.getClass().getMethod("create").invoke(properties);
            if (pokemon instanceof Pokemon) {
                return getPokemonBukkitItem((Pokemon) pokemon, log);
            }
            return null;
        } catch (Exception e) {
            if (log != null) log.fine("[CobblemonIconBridge] Failed to parse properties '" + propertiesStr + "': " + e);
            return null;
        }
    }

    public static ItemStack getPokemonBukkitItem(Pokemon pokemon, Logger log) {
        try {
            Class<?> pokemonItemClass = Class.forName("com.cobblemon.mod.common.item.PokemonItem");
            Object nmsStack = invokeFromMethod(pokemonItemClass, null, pokemon, log);

            if (nmsStack == null) {
                try {
                    Object companion = pokemonItemClass.getField("Companion").get(null);
                    nmsStack = invokeFromMethod(companion.getClass(), companion, pokemon, log);
                } catch (NoSuchFieldException ignored) {}
            }

            if (nmsStack == null) {
                if (log != null) log.warning("[CobblemonIconBridge] PokemonItem.from() not found for "
                        + pokemon.getSpecies().getName() + " -- falling back to material icon");
                return null;
            }

            ItemStack bukkit = nmsItemToBukkit(nmsStack, log);
            if (bukkit == null && log != null)
                log.warning("[CobblemonIconBridge] NMS->Bukkit conversion failed for " + pokemon.getSpecies().getName());
            return bukkit;
        } catch (Exception e) {
            if (log != null) log.warning("[CobblemonIconBridge] getPokemonBukkitItem(" + pokemon.getSpecies().getName() + "): " + e);
            return null;
        }
    }

    private static Object invokeFromMethod(Class<?> clazz, Object target, Pokemon pokemon, Logger log) {
        for (Method m : clazz.getMethods()) {
            if (!"from".equals(m.getName())) continue;
            Class<?>[] params = m.getParameterTypes();
            if (params.length == 1 && params[0].isAssignableFrom(Pokemon.class)) {
                try { Object r = m.invoke(target, pokemon); if (r != null) return r; }
                catch (Exception e) { if (log != null) log.fine("[CobblemonIconBridge] from(Pokemon): " + e); }
            }
            if (params.length == 2 && params[0].isAssignableFrom(Pokemon.class)
                    && Set.class.isAssignableFrom(params[1])) {
                try { Object r = m.invoke(target, pokemon, Set.of()); if (r != null) return r; }
                catch (Exception e) { if (log != null) log.fine("[CobblemonIconBridge] from(Pokemon,Set): " + e); }
            }
        }
        return null;
    }

    public static ItemStack nmsItemToBukkit(Object nmsStack, Logger log) {
        String[] craftPaths = {
            "org.bukkit.craftbukkit.inventory.CraftItemStack",
            "org.bukkit.craftbukkit.v1_21_R1.inventory.CraftItemStack",
            "org.bukkit.craftbukkit.v1_21_R3.inventory.CraftItemStack",
        };
        for (String path : craftPaths) {
            try {
                Class<?> craftClass = Class.forName(path);
                for (Method m : craftClass.getMethods()) {
                    if (!"asBukkitCopy".equals(m.getName()) || m.getParameterCount() != 1) continue;
                    try {
                        Object result = m.invoke(null, nmsStack);
                        if (result instanceof ItemStack) return (ItemStack) result;
                    } catch (Exception e) {
                        if (log != null) log.fine("[CobblemonIconBridge] asBukkitCopy via " + path + ": " + e);
                    }
                }
            } catch (ClassNotFoundException ignored) {}
        }
        if (log != null) log.warning("[CobblemonIconBridge] nmsItemToBukkit: CraftItemStack not found");
        return null;
    }
}
