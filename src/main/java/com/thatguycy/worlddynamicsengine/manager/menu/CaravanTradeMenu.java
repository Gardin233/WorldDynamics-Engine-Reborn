package com.thatguycy.worlddynamicsengine.manager.menu;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.meta.ItemMeta;

/** 用于编辑流浪商人商队额外交易池的游戏内界面。 */
final class CaravanTradeMenu implements Listener {
    private static final int PAGE_SIZE = 45;
    private static final int COST_ONE_SLOT = 10;
    private static final int COST_TWO_SLOT = 12;
    private static final int RESULT_SLOT = 16;
    private static final int[] INPUT_SLOTS = {COST_ONE_SLOT, COST_TWO_SLOT, RESULT_SLOT};
    private static final int MAXIMUM_POOL_SIZE = 200;
    private static final int DEFAULT_MAX_USES = 12;

    private final WorldDynamicsEngine plugin;

    CaravanTradeMenu(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
    }

    void openList(Player player, int requestedPage) {
        if (!canEdit(player)) {
            deny(player);
            return;
        }
        List<MerchantRecipe> recipes = plugin.getEventManager().getCaravanCustomTrades();
        int pageCount = Math.max(1, (recipes.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int page = Math.max(0, Math.min(requestedPage, pageCount - 1));
        ListView view = new ListView(player.getUniqueId(), page, title(player, "caravan_trade_menu_title"));
        int start = page * PAGE_SIZE;
        int end = Math.min(recipes.size(), start + PAGE_SIZE);
        view.inventory.setItem(51, named(new ItemStack(Material.PAPER),
                text(player, "caravan_trade_menu_hint").replace("%count%", String.valueOf(
                        Math.max(0, Math.min(20, plugin.getEventManager().getConfig()
                                .getInt("caravan.custom-trades.maximum-offers", 3)))))));
        for (int index = start; index < end; index++) {
            MerchantRecipe recipe = recipes.get(index);
            ItemStack icon = recipe.getResult().clone();
            ItemMeta meta = icon.getItemMeta();
            if (meta != null) {
                List<String> lore = new ArrayList<>();
                lore.add(text(player, "caravan_trade_costs_lore")
                        .replace("%costs%", costs(recipe.getIngredients())));
                lore.add(text(player, "caravan_trade_uses_lore")
                        .replace("%uses%", String.valueOf(recipe.getMaxUses())));
                lore.add(text(player, "caravan_trade_remove_hint"));
                meta.setLore(lore);
                icon.setItemMeta(meta);
            }
            view.inventory.setItem(index - start, icon);
        }
        if (recipes.isEmpty()) {
            view.inventory.setItem(22, named(new ItemStack(Material.PAPER),
                    text(player, "caravan_trade_empty")));
        }

        if (page > 0) {
            view.inventory.setItem(45, named(new ItemStack(Material.ARROW),
                    text(player, "caravan_trade_previous")));
        }
        view.inventory.setItem(49, named(new ItemStack(Material.ANVIL),
                text(player, "caravan_trade_add")));
        view.inventory.setItem(50, named(new ItemStack(Material.BARRIER),
                text(player, "caravan_trade_close")));
        if (page + 1 < pageCount) {
            view.inventory.setItem(53, named(new ItemStack(Material.ARROW),
                    text(player, "caravan_trade_next")));
        }
        player.openInventory(view.inventory);
    }

    void closeViews() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof TradeView) {
                player.closeInventory();
            }
        }
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof TradeView view)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)
                || !view.owner.equals(player.getUniqueId())) {
            return;
        }
        if (!canEdit(player)) {
            deny(player);
            player.closeInventory();
            return;
        }

        if (view instanceof EditorView editor) {
            handleEditorClick(event, player, editor);
        } else if (isLeftOrRight(event.getClick())) {
            if (view instanceof ListView list) {
                handleListClick(event.getRawSlot(), player, list);
            } else if (view instanceof DeleteView delete) {
                handleDeleteClick(event.getRawSlot(), player, delete);
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof TradeView view)) {
            return;
        }
        boolean editorInputsOnly = view instanceof EditorView editor
                && !event.getRawSlots().isEmpty()
                && event.getRawSlots().stream().allMatch(editor::isInputSlot);
        if (!editorInputsOnly || !view.owner.equals(event.getWhoClicked().getUniqueId())
                || !(event.getWhoClicked() instanceof Player player) || !canEdit(player)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof EditorView editor)
                || !(event.getPlayer() instanceof Player player)
                || !editor.owner.equals(player.getUniqueId())) {
            return;
        }
        for (int slot : INPUT_SLOTS) {
            ItemStack item = editor.inventory.getItem(slot);
            if (item == null || item.getType().isAir()) {
                continue;
            }
            editor.inventory.setItem(slot, null);
            player.getInventory().addItem(item.clone()).values().forEach(overflow ->
                    player.getWorld().dropItemNaturally(player.getLocation(), overflow));
        }
    }

    private void handleListClick(int rawSlot, Player player, ListView view) {
        if (rawSlot == 45 && view.page > 0) {
            later(player, view, () -> openList(player, view.page - 1));
            return;
        }
        if (rawSlot == 49) {
            later(player, view, () -> openEditor(player));
            return;
        }
        if (rawSlot == 50) {
            later(player, view, player::closeInventory);
            return;
        }
        if (rawSlot == 53) {
            later(player, view, () -> openList(player, view.page + 1));
            return;
        }
        if (rawSlot < 0 || rawSlot >= PAGE_SIZE) {
            return;
        }
        int recipeIndex = view.page * PAGE_SIZE + rawSlot;
        List<MerchantRecipe> recipes = plugin.getEventManager().getCaravanCustomTrades();
        if (recipeIndex < recipes.size()) {
            later(player, view, () -> openDeleteConfirmation(player, view.page, recipeIndex,
                    recipes.get(recipeIndex)));
        }
    }

    private void handleEditorClick(InventoryClickEvent event, Player player, EditorView editor) {
        int slot = event.getRawSlot();
        if (slot >= editor.inventory.getSize()) {
            if (isLeftOrRight(event.getClick())) {
                event.setCancelled(false);
            }
            return;
        }
        if (editor.isInputSlot(slot) && isLeftOrRight(event.getClick())) {
            event.setCancelled(false);
            return;
        }
        if (!isLeftOrRight(event.getClick())) {
            return;
        }
        if (slot == 45) {
            later(player, editor, () -> saveEditor(player, editor));
        } else if (slot == 49) {
            later(player, editor, player::closeInventory);
        }
    }

    private void handleDeleteClick(int slot, Player player, DeleteView view) {
        if (slot == 11) {
            later(player, view, () -> deleteRecipe(player, view));
        } else if (slot == 15) {
            later(player, view, () -> openList(player, view.page));
        }
    }

    private void openEditor(Player player) {
        if (!canEdit(player)) {
            deny(player);
            return;
        }
        EditorView view = new EditorView(player.getUniqueId(), title(player, "caravan_trade_editor_title"));
        view.inventory.setItem(4, named(new ItemStack(Material.PAPER),
                text(player, "caravan_trade_editor_hint")));
        view.inventory.setItem(9, named(new ItemStack(Material.NAME_TAG),
                text(player, "caravan_trade_cost_one")));
        view.inventory.setItem(11, named(new ItemStack(Material.NAME_TAG),
                text(player, "caravan_trade_cost_two")));
        view.inventory.setItem(15, named(new ItemStack(Material.NAME_TAG),
                text(player, "caravan_trade_result")));
        view.inventory.setItem(45, named(new ItemStack(Material.LIME_WOOL),
                text(player, "caravan_trade_save")));
        view.inventory.setItem(49, named(new ItemStack(Material.RED_WOOL),
                text(player, "caravan_trade_cancel")));
        player.openInventory(view.inventory);
    }

    private void openDeleteConfirmation(Player player, int page, int index, MerchantRecipe recipe) {
        DeleteView view = new DeleteView(player.getUniqueId(), page, index,
                title(player, "caravan_trade_delete_title"));
        ItemStack display = recipe.getResult().clone();
        ItemMeta meta = display.getItemMeta();
        if (meta != null) {
            meta.setLore(List.of(text(player, "caravan_trade_costs_lore")
                    .replace("%costs%", costs(recipe.getIngredients()))));
            display.setItemMeta(meta);
        }
        view.inventory.setItem(13, display);
        view.inventory.setItem(11, named(new ItemStack(Material.BARRIER),
                text(player, "caravan_trade_delete")));
        view.inventory.setItem(15, named(new ItemStack(Material.ARROW),
                text(player, "caravan_trade_cancel")));
        player.openInventory(view.inventory);
    }

    private void saveEditor(Player player, EditorView editor) {
        ItemStack firstCost = editor.inventory.getItem(COST_ONE_SLOT);
        ItemStack secondCost = editor.inventory.getItem(COST_TWO_SLOT);
        ItemStack result = editor.inventory.getItem(RESULT_SLOT);
        if (!valid(firstCost) || !valid(result) || secondCost != null && !valid(secondCost)) {
            player.sendMessage(text(player, "caravan_trade_invalid"));
            return;
        }

        List<ItemStack> ingredients = new ArrayList<>(2);
        ingredients.add(firstCost.clone());
        if (valid(secondCost)) {
            ingredients.add(secondCost.clone());
        }
        MerchantRecipe recipe = new MerchantRecipe(result.clone(), DEFAULT_MAX_USES, 0, false);
        recipe.setIngredients(ingredients);
        List<MerchantRecipe> recipes = new ArrayList<>(plugin.getEventManager().getCaravanCustomTrades());
        if (recipes.size() >= MAXIMUM_POOL_SIZE) {
            player.sendMessage(text(player, "caravan_trade_pool_full"));
            return;
        }
        recipes.add(recipe);
        if (!plugin.getEventManager().saveCaravanCustomTrades(recipes)) {
            player.sendMessage(text(player, "caravan_trade_save_failed"));
            return;
        }
        player.sendMessage(text(player, "caravan_trade_saved"));
        player.closeInventory();
        openList(player, 0);
    }

    private void deleteRecipe(Player player, DeleteView view) {
        List<MerchantRecipe> recipes = new ArrayList<>(plugin.getEventManager().getCaravanCustomTrades());
        if (view.recipeIndex < 0 || view.recipeIndex >= recipes.size()) {
            player.sendMessage(text(player, "caravan_trade_stale"));
            openList(player, view.page);
            return;
        }
        recipes.remove(view.recipeIndex);
        if (!plugin.getEventManager().saveCaravanCustomTrades(recipes)) {
            player.sendMessage(text(player, "caravan_trade_save_failed"));
            return;
        }
        player.sendMessage(text(player, "caravan_trade_deleted"));
        player.closeInventory();
        openList(player, view.page);
    }

    private void later(Player player, TradeView view, Runnable action) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline() && canEdit(player)
                    && player.getOpenInventory().getTopInventory() == view.inventory) {
                action.run();
            }
        });
    }

    private boolean canEdit(Player player) {
        return player != null && player.hasPermission("wde.admin.event");
    }

    private void deny(Player player) {
        player.sendMessage(plugin.getLocaleMessage(player.getLocale(), "command_no_permission"));
    }

    private String title(Player player, String key) {
        return plugin.getLocaleMessage(player.getLocale(), key);
    }

    private String text(Player player, String key) {
        return plugin.getLocaleMessage(player.getLocale(), key);
    }

    private static boolean valid(ItemStack item) {
        return item != null && !item.getType().isAir() && item.getAmount() > 0;
    }

    private static boolean isLeftOrRight(ClickType click) {
        return click == ClickType.LEFT || click == ClickType.RIGHT;
    }

    private ItemStack named(ItemStack item, String name) {
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.setDisplayName(name);
            item.setItemMeta(meta);
        }
        return item;
    }

    private String costs(List<ItemStack> ingredients) {
        return String.join(" + ", ingredients.stream()
                .map(item -> item.getAmount() + "x " + item.getType().name())
                .toList());
    }

    /**
     * 渲染和处理单项商队交易的菜单视图。
     */
    private abstract static class TradeView implements InventoryHolder {
        final UUID owner;
        final Inventory inventory;

        private TradeView(UUID owner, int size, String title) {
            this.owner = owner;
            this.inventory = Bukkit.createInventory(this, size, title);
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    /**
     * 渲染商队交易列表并处理选择操作的菜单视图。
     */
    private static final class ListView extends TradeView {
        private final int page;

        private ListView(UUID owner, int page, String title) {
            super(owner, 54, title);
            this.page = page;
        }
    }

    /**
     * 编辑单笔商队交易配置的菜单视图。
     */
    private static final class EditorView extends TradeView {
        private EditorView(UUID owner, String title) {
            super(owner, 54, title);
        }

        private boolean isInputSlot(int slot) {
            return slot == COST_ONE_SLOT || slot == COST_TWO_SLOT || slot == RESULT_SLOT;
        }
    }

    /**
     * 确认并处理移除商队交易的菜单视图。
     */
    private static final class DeleteView extends TradeView {
        private final int page;
        private final int recipeIndex;

        private DeleteView(UUID owner, int page, int recipeIndex, String title) {
            super(owner, 27, title);
            this.page = page;
            this.recipeIndex = recipeIndex;
        }
    }
}
