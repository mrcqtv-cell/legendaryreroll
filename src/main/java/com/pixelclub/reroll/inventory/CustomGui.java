package com.pixelclub.reroll.inventory;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

public class CustomGui implements InventoryHolder {

    private final Inventory inventory;
    private final Map<Integer, Consumer<InventoryClickEvent>> clickHandlers = new HashMap<>();
    private Consumer<InventoryCloseEvent> closeHandler;
    private boolean cancelClicksByDefault = true;

    public CustomGui(int size, String title) {
        this.inventory = Bukkit.createInventory(this, size, title);
    }

    public void setItem(int slot, ItemStack item) {
        inventory.setItem(slot, item);
    }

    public void setItem(int slot, ItemStack item, Consumer<InventoryClickEvent> handler) {
        inventory.setItem(slot, item);
        if (handler != null) {
            clickHandlers.put(slot, handler);
        } else {
            clickHandlers.remove(slot);
        }
    }

    public void setClickHandler(int slot, Consumer<InventoryClickEvent> handler) {
        if (handler != null) {
            clickHandlers.put(slot, handler);
        } else {
            clickHandlers.remove(slot);
        }
    }

    public void setCloseHandler(Consumer<InventoryCloseEvent> handler) {
        this.closeHandler = handler;
    }

    public void open(Player player) {
        player.openInventory(inventory);
    }

    public void handleClick(InventoryClickEvent event) {
        if (cancelClicksByDefault) {
            event.setCancelled(true);
        }
        int slot = event.getRawSlot();
        if (clickHandlers.containsKey(slot)) {
            clickHandlers.get(slot).accept(event);
        }
    }

    public void handleClose(InventoryCloseEvent event) {
        if (closeHandler != null) {
            closeHandler.accept(event);
        }
    }

    public boolean isCancelClicksByDefault() {
        return cancelClicksByDefault;
    }

    public void setCancelClicksByDefault(boolean cancelClicksByDefault) {
        this.cancelClicksByDefault = cancelClicksByDefault;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
