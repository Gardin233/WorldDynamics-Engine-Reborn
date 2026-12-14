package com.thatguycy.worlddynamicsengine.tools.listener;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.tools.ToolsConfiguration;
import io.papermc.paper.event.player.PlayerInventorySlotChangeEvent;
import java.util.ArrayList;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;

/** Removes configured stored enchantments as enchanted books enter player inventories. */
public final class EnchantmentBookFilterListener implements Listener {
    private final WorldDynamicsEngine plugin;
    private final Set<UUID> scheduledInventoryScans = ConcurrentHashMap.newKeySet();

    public EnchantmentBookFilterListener(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerInventorySlotChange(PlayerInventorySlotChangeEvent event) {
        ToolsConfiguration config = plugin.getToolsConfiguration();
        if (!config.enchantmentBookFilterEnabled()
                || !containsBlockedEnchantment(event.getNewItemStack(),
                        config.blockedEnchantments())) {
            return;
        }
        scheduleInventoryScan(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        ToolsConfiguration config = plugin.getToolsConfiguration();
        if (!config.enchantmentBookFilterEnabled()) return;
        Item droppedItem = event.getItem();
        ItemStack current = droppedItem.getItemStack();
        ItemStack filtered = stripBlockedEnchantments(current, config.blockedEnchantments());
        if (filtered != current) droppedItem.setItemStack(filtered);
        scheduleInventoryScan(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        ToolsConfiguration config = plugin.getToolsConfiguration();
        if (!config.enchantmentBookFilterEnabled()
                || !containsBlockedEnchantment(event.getCurrentItem(), config.blockedEnchantments())
                && !containsBlockedEnchantment(event.getCursor(), config.blockedEnchantments())) {
            return;
        }
        scheduleInventoryScan(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) return;
        ToolsConfiguration config = plugin.getToolsConfiguration();
        if (!config.enchantmentBookFilterEnabled()) return;
        boolean containsBlocked = containsBlockedEnchantment(
                event.getOldCursor(), config.blockedEnchantments())
                || event.getNewItems().values().stream().anyMatch(item ->
                containsBlockedEnchantment(item, config.blockedEnchantments()));
        if (containsBlocked) scheduleInventoryScan(player);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        scheduleInventoryScan(event.getPlayer());
    }

    static ItemStack stripBlockedEnchantments(ItemStack item, Set<String> blockedEnchantments) {
        if (item == null || item.getType() != Material.ENCHANTED_BOOK
                || blockedEnchantments == null || blockedEnchantments.isEmpty()) {
            return item;
        }
        ItemMeta rawMeta = item.getItemMeta();
        if (!(rawMeta instanceof EnchantmentStorageMeta bookMeta)) return item;

        boolean changed = false;
        for (Enchantment enchantment : new ArrayList<>(bookMeta.getStoredEnchants().keySet())) {
            if (blockedEnchantments.contains(
                    ToolsConfiguration.normalizeEnchantmentId(enchantment.getKey().toString()))) {
                bookMeta.removeStoredEnchant(enchantment);
                changed = true;
            }
        }
        if (!changed) return item;

        if (bookMeta.hasStoredEnchants()) {
            ItemStack filtered = item.clone();
            filtered.setItemMeta(bookMeta);
            return filtered;
        }

        ItemStack ordinaryBook = new ItemStack(Material.BOOK, item.getAmount());
        try {
            ItemMeta compatibleMeta = Bukkit.getItemFactory().asMetaFor(bookMeta, Material.BOOK);
            if (compatibleMeta != null) ordinaryBook.setItemMeta(compatibleMeta);
        } catch (IllegalArgumentException ignored) {
            // The enchantment-book metadata may not be applicable to a normal book.
        }
        return ordinaryBook;
    }

    private boolean containsBlockedEnchantment(ItemStack item, Set<String> blockedEnchantments) {
        if (item == null || item.getType() != Material.ENCHANTED_BOOK
                || blockedEnchantments == null || blockedEnchantments.isEmpty()) {
            return false;
        }
        ItemMeta meta = item.getItemMeta();
        return meta instanceof EnchantmentStorageMeta bookMeta
                && bookMeta.getStoredEnchants().keySet().stream().anyMatch(enchantment ->
                blockedEnchantments.contains(ToolsConfiguration.normalizeEnchantmentId(
                        enchantment.getKey().toString())));
    }

    private void scheduleInventoryScan(Player player) {
        if (player == null || !scheduledInventoryScans.add(player.getUniqueId())) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            scheduledInventoryScans.remove(player.getUniqueId());
            if (player.isOnline()) sanitizeInventory(player);
        });
    }

    private void sanitizeInventory(Player player) {
        ToolsConfiguration config = plugin.getToolsConfiguration();
        if (!config.enchantmentBookFilterEnabled()) return;
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack current = inventory.getItem(slot);
            ItemStack filtered = stripBlockedEnchantments(
                    current, config.blockedEnchantments());
            if (filtered != current) inventory.setItem(slot, filtered);
        }
    }
}
