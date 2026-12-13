package com.thatguycy.worlddynamicsengine.manager.menu;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.manager.GuildManager;
import com.thatguycy.worlddynamicsengine.model.WDEGuild;
import com.thatguycy.worlddynamicsengine.model.WDEGuildOrder;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** 行会总览、订单板、成长进度与技能树菜单。 */
final class GuildMenu {
    private final PlayerMenuManager context;
    private final WorldDynamicsEngine plugin;
    private final GuildManager guilds;

    GuildMenu(PlayerMenuManager context) {
        this.context = context;
        plugin = context.plugin();
        guilds = plugin.getGuildManager();
    }

    void open(Player player) {
        WDEGuild guild = guilds.getPlayerGuild(player.getUniqueId());
        if (guild == null) {
            openDirectory(player, 0);
            return;
        }
        MenuView menu = context.menu(player, plugin.getLocaleMessage("guild_menu_title"));
        ItemStack guildIcon = guild.getBanner() == null
                ? new ItemStack(Material.NAME_TAG) : guild.getBanner().toItemStack();
        context.button(menu, 4, guildIcon,
                guild.getName(), List.of(plugin.formatLocaleMessage("guild_menu_type",
                        guilds.getTypeName(guild.getTypeId())),
                        plugin.formatLocaleMessage("guild_menu_members", guild.getMembers().size()),
                        plugin.formatLocaleMessage("guild_menu_level", guild.getLevel()),
                        plugin.formatLocaleMessage("guild_menu_experience", guild.getExperience().toPlainString(),
                                guilds.experienceRequiredForNextLevel(guild.getLevel()).toPlainString()),
                        plugin.formatLocaleMessage("guild_menu_skill_points", guild.getSkillPoints()),
                        plugin.formatLocaleMessage("guild_menu_treasury",
                                plugin.getEconomyBridge().format(guild.getTreasury()))), null);
        java.math.BigDecimal contributionCost = guilds.getConstructionOfferingCost();
        context.button(menu, 10, Material.SUNFLOWER,
                plugin.getLocaleMessage("guild_menu_contribute_once"),
                List.of(plugin.formatLocaleMessage("guild_menu_contribute_cost",
                                plugin.getEconomyBridge().format(contributionCost)),
                        plugin.getLocaleMessage("guild_menu_contribute_hint")),
                () -> developmentAction(player, false, 1));
        context.button(menu, 12, Material.SUNFLOWER,
                plugin.getLocaleMessage("guild_menu_contribute_ten"),
                List.of(plugin.formatLocaleMessage("guild_menu_contribute_cost",
                                plugin.getEconomyBridge().format(contributionCost.multiply(
                                        java.math.BigDecimal.TEN))),
                        plugin.getLocaleMessage("guild_menu_contribute_hint")),
                () -> developmentAction(player, false, 10));
        if (guild.isLeader(player.getUniqueId())) {
            context.button(menu, 14, Material.GOLD_INGOT,
                    plugin.getLocaleMessage("guild_menu_build_once"),
                    List.of(plugin.formatLocaleMessage("guild_menu_contribute_cost",
                            plugin.getEconomyBridge().format(contributionCost))),
                    () -> developmentAction(player, true, 1));
            context.button(menu, 16, Material.GOLD_INGOT,
                    plugin.getLocaleMessage("guild_menu_build_ten"),
                    List.of(plugin.formatLocaleMessage("guild_menu_contribute_cost",
                            plugin.getEconomyBridge().format(contributionCost.multiply(
                                    java.math.BigDecimal.TEN)))),
                    () -> developmentAction(player, true, 10));
        }
        context.button(menu, 20, Material.GOLD_INGOT, plugin.getLocaleMessage("guild_menu_treasury_button"),
                List.of(plugin.getLocaleMessage("guild_menu_treasury_hint")), () -> {
                    context.executeCommand(player, "guild", "treasury", "balance");
                    open(player);
                });
        context.button(menu, 22, Material.BOOK, plugin.getLocaleMessage("guild_menu_orders_button"),
                List.of(plugin.getLocaleMessage("guild_menu_orders_hint")),
                () -> openOrders(player, guild, 0));
        context.button(menu, 24, Material.ENCHANTED_BOOK, plugin.getLocaleMessage("guild_menu_skill_tree_button"),
                List.of(plugin.getLocaleMessage("guild_menu_skill_tree_hint")),
                () -> openSkills(player, guild));
        context.button(menu, 30, Material.MAP, plugin.getLocaleMessage("guild_menu_employment_button"),
                List.of(plugin.getLocaleMessage("guild_menu_employment_hint")), () -> {
                    context.executeCommand(player, "guild", "employment", "list");
                    open(player);
                });
        context.button(menu, 40, Material.WRITABLE_BOOK, plugin.getLocaleMessage("guild_menu_commands"),
                List.of(plugin.getLocaleMessage("guild_menu_commands_hint")), () ->
                        context.executeCommand(player, "guild", "help"));
        context.back(menu, () -> context.openHome(player));
        player.openInventory(menu.inventory);
    }

    private void developmentAction(Player player, boolean useTreasury, int count) {
        context.executeCommand(player, "guild", useTreasury ? "build" : "contribute",
                count == 10 ? "10" : "1");
        open(player);
    }

    private void openDirectory(Player player, int page) {
        List<WDEGuild> available = guilds.getGuilds();
        MenuView menu = context.menu(player, plugin.getLocaleMessage("guild_menu_directory"));
        int start = context.paginate(menu, available.size(), page, next -> openDirectory(player, next));
        for (int index = start; index < Math.min(start + 45, available.size()); index++) {
            WDEGuild guild = available.get(index);
            ItemStack guildIcon = guild.getBanner() == null
                    ? new ItemStack(Material.NAME_TAG) : guild.getBanner().toItemStack();
            context.button(menu, index - start, guildIcon,
                    guild.getName(), List.of(guilds.getTypeName(guild.getTypeId()),
                            plugin.formatLocaleMessage("guild_menu_members", guild.getMembers().size()),
                            plugin.getLocaleMessage("guild_menu_join_hint")),
                    () -> context.executeCommand(player, "guild", "join",
                            guild.getGuildUuid().toString().substring(0, 8)));
        }
        context.button(menu, 47, Material.WRITABLE_BOOK, plugin.getLocaleMessage("guild_menu_create"),
                List.of(plugin.getLocaleMessage("guild_menu_create_hint")), () ->
                        context.executeCommand(player, "guild", "help"));
        context.back(menu, () -> context.openHome(player));
        player.openInventory(menu.inventory);
    }

    private void openOrders(Player player, WDEGuild guild, int page) {
        List<WDEGuildOrder> orders = guilds.getOrders(guild.getGuildUuid(), true);
        MenuView menu = context.menu(player, plugin.getLocaleMessage("guild_menu_orders_button"));
        int start = context.paginate(menu, orders.size(), page, next -> openOrders(player, guild, next));
        for (int index = start; index < Math.min(start + 45, orders.size()); index++) {
            WDEGuildOrder order = orders.get(index);
            Material material = Material.matchMaterial(order.getMaterial());
            List<String> lore = List.of(
                    plugin.formatLocaleMessage("guild_menu_order_amount", order.getAmount(), order.getMaterial()),
                    plugin.formatLocaleMessage("guild_menu_order_reward",
                            plugin.getEconomyBridge().format(order.getReward())),
                    plugin.formatLocaleMessage("guild_menu_order_kind", order.getKind().name()),
                    plugin.getLocaleMessage("guild_menu_order_click"));
            context.button(menu, index - start, material == null ? Material.PAPER : material,
                    "#" + order.getShortId(), lore, () -> {
                        context.executeCommand(player, "guild", "order", "complete", order.getShortId());
                        openOrders(player, guild, 0);
                    });
        }
        context.button(menu, 48, Material.PAPER, plugin.getLocaleMessage("guild_menu_publish"),
                List.of(plugin.getLocaleMessage("guild_menu_publish_hint")), () ->
                        context.executeCommand(player, "guild", "help"));
        context.back(menu, () -> open(player));
        player.openInventory(menu.inventory);
    }

    private void openSkills(Player player, WDEGuild guild) {
        List<String> skillIds = guilds.skillIds(guild.getTypeId());
        MenuView menu = context.menu(player, plugin.getLocaleMessage("guild_menu_skill_tree_button"));
        context.button(menu, 4, Material.EXPERIENCE_BOTTLE,
                plugin.formatLocaleMessage("guild_menu_skill_points", guild.getSkillPoints()),
                List.of(plugin.getLocaleMessage("guild_menu_skill_leader_hint")), null);
        for (int index = 0; index < skillIds.size() && index < 36; index++) {
            String id = skillIds.get(index);
            boolean unlocked = guild.hasSkill(id);
            boolean prerequisiteMet = !guilds.skillRequires(guild.getTypeId(), id)
                    || guild.hasSkill(guilds.skillRequirement(guild.getTypeId(), id));
            Material icon = unlocked ? Material.LIME_DYE
                    : prerequisiteMet ? Material.ENCHANTED_BOOK : Material.GRAY_DYE;
            List<String> lore = new ArrayList<>();
            lore.add(plugin.formatLocaleMessage("guild_menu_skill_cost",
                    guilds.skillCost(guild.getTypeId(), id)));
            lore.add(guilds.skillDescription(guild.getTypeId(), id));
            lore.add(plugin.getLocaleMessage(unlocked ? "guild_skill_active"
                    : prerequisiteMet ? "guild_skill_available" : "guild_skill_locked"));
            context.button(menu, index + 9, icon, guilds.skillName(guild.getTypeId(), id), lore,
                    unlocked || !prerequisiteMet ? null : () -> {
                        context.executeCommand(player, "guild", "skill", "upgrade", id);
                        openSkills(player, guild);
                    });
        }
        context.back(menu, () -> open(player));
        player.openInventory(menu.inventory);
    }
}
