package com.thatguycy.worlddynamicsengine.manager.menu;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.manager.GuildManager;
import com.thatguycy.worlddynamicsengine.model.WDEGuild;
import com.thatguycy.worlddynamicsengine.model.WDEGuildOrder;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** 行会总览、订单板、成长进度与技能树菜单。 */
final class GuildMenu {
    private final PlayerMenuManager context;
    private final WorldDynamicsEngine plugin;
    private final GuildManager guilds;
    private final GuildSkillTreeDialogs skillTree;

    GuildMenu(PlayerMenuManager context) {
        this.context = context;
        plugin = context.plugin();
        guilds = plugin.getGuildManager();
        skillTree = new GuildSkillTreeDialogs(context, this::open, this::openSkillDetails);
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
                () -> skillTree.open(player, guild));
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

    private void openSkillDetails(Player player, WDEGuild guild, String skillId,
                                  BooleanSupplier active, Runnable back) {
        WDEGuild currentGuild = guilds.getPlayerGuild(player.getUniqueId());
        if (currentGuild == null || !currentGuild.getGuildUuid().equals(guild.getGuildUuid())) {
            player.sendMessage(plugin.getLocaleMessage("guild_error_not_member"));
            return;
        }
        if (!guilds.skillIds(guild.getTypeId()).contains(skillId)) {
            back.run();
            return;
        }
        String name = guilds.skillName(guild.getTypeId(), skillId);
        int cost = guilds.skillCost(guild.getTypeId(), skillId);
        boolean unlocked = guild.hasSkill(skillId);
        String requirement = guilds.skillRequirement(guild.getTypeId(), skillId);
        boolean prerequisiteMet = requirement.isBlank() || guild.hasSkill(requirement);
        List<String> details = new ArrayList<>();
        details.add(guilds.skillDescription(guild.getTypeId(), skillId));
        details.add(plugin.formatLocaleMessage("guild_menu_skill_cost", cost));
        if (!requirement.isBlank()) {
            details.add(plugin.formatLocaleMessage("guild_skill_dialog_requires",
                    guilds.skillName(guild.getTypeId(), requirement)));
        }
        details.add(plugin.getLocaleMessage(unlocked ? "guild_skill_active"
                : prerequisiteMet ? "guild_skill_available" : "guild_skill_locked"));

        List<ActionButton> actions = new ArrayList<>();
        boolean canUpgrade = !unlocked && prerequisiteMet && guild.isLeader(player.getUniqueId())
                && guild.getSkillPoints() >= cost;
        if (canUpgrade) {
            actions.add(dialogAction(player, plugin.getLocaleMessage("guild_skill_dialog_upgrade"),
                    Component.empty(), (viewer, response) -> {
                        if (!active.getAsBoolean()) return;
                        var current = guilds.getPlayerGuild(viewer.getUniqueId());
                        if (current == null || !current.getGuildUuid().equals(guild.getGuildUuid())) {
                            back.run();
                            return;
                        }
                        context.executeCommand(viewer, "guild", "skill", "upgrade", skillId);
                        back.run();
                    }));
        } else if (!unlocked && prerequisiteMet && guild.getSkillPoints() < cost) {
            details.add(plugin.formatLocaleMessage("guild_skill_dialog_need_points", cost));
        } else if (!unlocked && prerequisiteMet && !guild.isLeader(player.getUniqueId())) {
            details.add(plugin.getLocaleMessage("guild_menu_skill_leader_hint"));
        }
        actions.add(dialogAction(player, plugin.getLocaleMessage("guild_skill_dialog_back"),
                Component.empty(), (viewer, response) -> back.run()));

        DialogBase base = DialogBase.builder(component(name))
                .body(List.of(DialogBody.plainMessage(component(String.join("\n", details)), 420)))
                .canCloseWithEscape(true)
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.CLOSE)
                .build();
        context.showBackgroundDialog(player, Dialog.create(builder -> builder.empty()
                .base(base)
                .type(DialogType.multiAction(actions).columns(actions.size()).build())));
    }

    private ActionButton dialogAction(Player player, String label, Component tooltip,
                                     BiConsumer<Player, DialogResponseView> callback) {
        ActionButton.Builder button = ActionButton.builder(component(label)).width(190);
        if (tooltip != null && !Component.empty().equals(tooltip)) button.tooltip(tooltip);
        return button.action(DialogAction.customClick((response, audience) -> {
            if (!(audience instanceof Player viewer)
                    || !viewer.getUniqueId().equals(player.getUniqueId())) return;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (viewer.isOnline() && plugin.isEnabled()) callback.accept(viewer, response);
            });
        }, ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(10)).build())).build();
    }

    private Component component(String value) {
        String text = value == null ? "" : value;
        return LegacyComponentSerializer.legacySection().deserialize(
                com.thatguycy.worlddynamicsengine.util.TextColors
                        .translateAlternateColorCodes('&', text));
    }
}
