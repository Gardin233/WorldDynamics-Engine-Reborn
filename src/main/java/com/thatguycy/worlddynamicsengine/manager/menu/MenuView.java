package com.thatguycy.worlddynamicsengine.manager.menu;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

/** 菜单渲染器与中央点击监听器共用的物品栏状态。 */
final class MenuView implements InventoryHolder {
    final UUID owner;
    final Inventory inventory;
    final Map<Integer, Runnable> actions = new HashMap<>();
    boolean busy;

    MenuView(UUID owner, String title) {
        this.owner = owner;
        this.inventory = Bukkit.createInventory(this, 54, title);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
