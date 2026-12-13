package com.thatguycy.worlddynamicsengine.manager.menu;

import com.palmergames.bukkit.towny.TownyAPI;
import com.palmergames.bukkit.towny.object.Town;
import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.command.MenuActionExecutor;
import com.thatguycy.worlddynamicsengine.model.WDEnation;
import com.thatguycy.worlddynamicsengine.model.WDEorg;
import com.thatguycy.worlddynamicsengine.model.WDEtown;
import com.thatguycy.worlddynamicsengine.model.war.WarGoalType;
import com.thatguycy.worlddynamicsengine.model.war.WarReason;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** War browsing, scoreboard focus, and the war declaration flow. */
final class WarMenu {
    interface Context extends ManagementMenuContext {
        void openOrganization(Player player, String name);
        void openPeaceTreaty(Player player, String organization);
    }

    private final Context context;
    private final WorldDynamicsEngine plugin;
    private final MenuActionExecutor actions;

    WarMenu(Context context, MenuActionExecutor actions) {
        this.context = context;
        this.plugin = context.plugin();
        this.actions = actions;
    }

    void open(Player player) {
        open(player, 0);
    }

    void openDeclaration(Player player, String first, String second) {
        String scope = second == null ? "nation" : first.toLowerCase(Locale.ROOT);
        if ("nation".equals(scope) || "town".equals(scope) && plugin.isRegularTownWarParticipationAllowed()) {
            if (playerTown(player) == null) player.sendMessage(context.text("management.no_town"));
            else chooseReason(player, null, scope, second == null ? first : second);
        } else player.sendMessage(context.text("unavailable"));
    }

    void openAgainst(Player player, String target) {
        var home = playerTown(player);
        if (home == null) {
            player.sendMessage(context.text("management.no_town"));
            return;
        }
        String nation = home.getNationOrNull() == null ? "" : home.getNationOrNull().getName();
        var wars = plugin.getWarManager();
        for (var details : wars.getVisibleWarDetails(nation, home.getName())) {
            if (details.enemyParticipants().stream().anyMatch(target::equalsIgnoreCase)) {
                openDetail(player, details.focusKey(), 0);
                return;
            }
        }
        player.sendMessage(context.text("peace.no_war"));
    }

    private void open(Player player, int page) {
        var home = playerTown(player);
        if (home == null) { player.sendMessage(context.text("management.no_town")); return; }
        String nation = home.getNationOrNull() == null ? "" : home.getNationOrNull().getName();
        var wars = plugin.getWarManager().getWarFocusOptions(nation, home.getName());
        String currentFocus = plugin.getWarScoreboardManager().getFocusedWarKey(player);
        MenuView menu = context.menu(player, context.text("war.title"));
        int start = context.paginate(menu, wars.size(), page, p -> open(player, p));
        for (int i = start; i < Math.min(start + 45, wars.size()); i++) {
            var war = wars.get(i);
            List<String> lore = new ArrayList<>();
            lore.add(context.text("war.reason", plugin.getLocaleMessage(war.reason().messageKey())));
            lore.add(war.independenceWar() ? "&7独立战争" : war.townWar() ? "&7城镇战争" : "&7常规战争");
            lore.add(war.focusKey().equalsIgnoreCase(currentFocus) ? "&a当前专注战争" : "&e点击查看详情并切换专注");
            context.button(menu, i - start, war.townWar() ? Material.IRON_SWORD : war.independenceWar() ? Material.IRON_BARS : Material.MAP,
                    war.title(), lore, () -> openDetail(player, war.focusKey(), page));
        }
        context.button(menu, 47, Material.RED_BANNER, context.text("war.declare_nation"), List.of(), () ->
                context.managementChoices(player, context.text("war.declare_nation"), plugin.getNationManager().getAllNations().stream()
                        .map(WDEnation::getNationName).filter(n -> !n.equalsIgnoreCase(nation)).toList(), 0,
                        target -> chooseReason(player, null, "nation", target), () -> open(player)));
        if (plugin.isRegularTownWarParticipationAllowed()) {
            if (home.getNationOrNull() != null && home.getMayor() != null
                    && home.getMayor().getUUID().equals(player.getUniqueId())) {
                context.button(menu, 46, Material.IRON_BARS, plugin.getLocaleMessage(WarReason.INDEPENDENCE.messageKey()), List.of(),
                        () -> chooseReason(player, null, "town", home.getNationOrNull().getName()));
            }
            context.button(menu, 48, Material.ORANGE_BANNER, context.text("war.declare_town"), List.of(), () ->
                    context.managementChoices(player, context.text("war.declare_town"), plugin.getTownManager().getAllTowns().stream()
                            .map(WDEtown::getTownName).filter(t -> !t.equalsIgnoreCase(home.getName())).toList(), 0,
                            target -> chooseReason(player, null, "town", target), () -> open(player)));
        }
        context.button(menu, 51, Material.WRITTEN_BOOK, context.text("peace.title"), List.of(), () -> context.openPeaceTreaty(player, null));
        context.back(menu, () -> context.openHome(player));
        player.openInventory(menu.inventory);
    }

    void openDetail(Player player, String focusKey, int returnPage) {
        var home = playerTown(player);
        if (home == null) {
            player.sendMessage(context.text("management.no_town"));
            return;
        }
        String nation = home.getNationOrNull() == null ? "" : home.getNationOrNull().getName();
        var details = plugin.getWarManager().getWarFocusDetails(focusKey, nation, home.getName());
        if (details == null) {
            player.sendMessage(context.text("stale"));
            open(player, returnPage);
            return;
        }

        MenuView menu = context.menu(player, context.text("war.title"));
        List<String> info = new ArrayList<>();
        info.add(context.text("war.reason", plugin.getLocaleMessage(details.reason().messageKey())));
        info.add(details.defenderPerspective() ? "&7你的当前视角：防守方" : "&7你的当前视角：进攻方");
        info.add("&a我方总分：" + decimal(details.friendlyScore()));
        info.add("&c敌方总分：" + decimal(details.enemyScore()));
        info.add("&7我方占领：" + decimal(sum(details.friendlyOccupation())) + "，我方击杀：" + decimal(sum(details.friendlyKills())));
        info.add("&7敌方占领：" + decimal(sum(details.enemyOccupation())) + "，敌方击杀：" + decimal(sum(details.enemyKills())));
        if (details.independenceWar()) {
            info.add("&7已结算周期：" + details.elapsedCycles());
        }
        context.button(menu, 13, details.townWar() ? Material.IRON_SWORD : details.independenceWar() ? Material.IRON_BARS : Material.MAP,
                details.title(), info, null);

        boolean focused = focusKey.equalsIgnoreCase(plugin.getWarScoreboardManager().getFocusedWarKey(player));
        context.button(menu, 20, focused ? Material.BEACON : Material.COMPASS,
                focused ? "&a当前专注战争" : "&e设为专注战争",
                List.of("&7侧边计分板将显示这场战争的详细分数和分账。"),
                focused ? null : () -> {
                    if (actions.focusWar(player, focusKey)) {
                        context.success(player);
                    } else {
                        player.sendMessage(context.text("stale"));
                    }
                    openDetail(player, focusKey, returnPage);
                });

        if (!details.townWar()) {
            context.button(menu, 24, Material.WRITTEN_BOOK, context.text("peace.title"),
                    List.of("&7以当前战争上下文进入和平条约界面。"),
                    () -> context.openPeaceTreaty(player, null));
        } else {
            context.button(menu, 24, Material.PAPER, "&e当前为城镇战争",
                    List.of("&7城镇战争支持专注展示和镇长投降，不接入国家和约菜单。"), null);
        }

        if (details.townWar()) {
            String selfTown = "town:" + home.getName();
            String other = details.friendlyParticipants().stream()
                    .filter(entry -> !entry.equalsIgnoreCase(selfTown))
                    .findFirst()
                    .or(() -> details.enemyParticipants().stream().findFirst())
                    .orElse("");
            if (other.startsWith("town:")) {
                String targetTown = other.substring(5);
                context.button(menu, 30, Material.RED_BANNER, context.text("war.surrender"),
                        List.of("&7结束这场城镇战争并进入停战期。"),
                        () -> context.managementSubmit(player, () -> home.getMayor() != null
                                        && home.getMayor().getUUID().equals(player.getUniqueId()),
                                context.text("war.surrender"), () -> openDetail(player, focusKey, returnPage),
                                "war", "surrender", "town", targetTown));
            }
        }

        context.back(menu, () -> open(player, returnPage));
        player.openInventory(menu.inventory);
    }

    void chooseReason(Player player, WDEorg organization, String scope, String target) {
        var home = playerTown(player);
        String actor = home == null || home.getNationOrNull() == null ? null : home.getNationOrNull().getName();
        var targetTown = "town".equalsIgnoreCase(scope)
                ? TownyAPI.getInstance().getTown(target) : null;
        String targetNation = targetTown == null || targetTown.getNationOrNull() == null
                ? ("town".equalsIgnoreCase(scope) ? null : target) : targetTown.getNationOrNull().getName();
        List<String> reasons = Arrays.stream(WarReason.values())
                .filter(r -> !("town".equalsIgnoreCase(scope) && targetTown == null) || r == WarReason.INDEPENDENCE)
                .filter(r -> !("town".equalsIgnoreCase(scope) && r == WarReason.DESTROY_THREAT))
                .filter(r -> !("town".equalsIgnoreCase(scope) && r == WarReason.IMPERIAL_CONQUEST))
                .filter(r -> plugin.getWarStartJudge().warReasonFailure(r,
                        r == WarReason.INDEPENDENCE && "town".equalsIgnoreCase(scope) && home != null
                                ? "town:" + home.getName() : actor,
                        r == WarReason.INDEPENDENCE && "town".equalsIgnoreCase(scope) ? target : targetNation) == null)
                .map(Enum::name).toList();
        Runnable refresh = organization == null ? () -> open(player)
                : () -> context.openOrganization(player, organization.getOrganizationName());
        context.managementChoices(player, context.text("war.choose_reason"), reasons, 0, reason -> {
            WarReason selectedReason = WarReason.parse(reason);
            if (WarGoalType.forReason(selectedReason) == WarGoalType.CAPTURE_TOWN
                    && "nation".equalsIgnoreCase(scope)) {
                List<String> goalTowns = plugin.getWarStartJudge().getWarGoalTownOptions(selectedReason, actor, targetNation);
                context.managementChoices(player, context.text("war.goal_select_town"), goalTowns, 0,
                        townName -> confirmWarDeclaration(player, organization, scope, target, reason,
                                townName, null, refresh), refresh);
                return;
            }
            if (selectedReason == WarReason.DESTROY_THREAT && "nation".equalsIgnoreCase(scope)) {
                List<String> organizations = plugin.getWarStartJudge().getThreatOrganizationOptions(targetNation);
                if (organizations.size() == 1) {
                    confirmWarDeclaration(player, organization, scope, target, reason,
                            null, organizations.getFirst(), refresh);
                } else {
                    context.managementChoices(player, context.text("war.goal_select_organization"), organizations, 0,
                            organizationName -> confirmWarDeclaration(player, organization, scope, target, reason,
                                    null, organizationName, refresh), refresh);
                }
                return;
            }
            confirmWarDeclaration(player, organization, scope, target, reason, null, null, refresh);
        }, refresh);
    }

    private void confirmWarDeclaration(Player player, WDEorg organization, String scope, String target,
            String reason, String goalTownName, String goalOrganizationName, Runnable refresh) {
        List<String> details = new ArrayList<>(List.of(context.text("war.target", target)));
        if (goalTownName != null) details.add(context.text("war.goal_town", goalTownName));
        if (goalOrganizationName != null) details.add(context.text("war.goal_organization", goalOrganizationName));
        context.confirm(player, context.text("war.reason", context.managementValue(reason)), details, refresh, () -> {
            player.closeInventory();
            List<String> command = new ArrayList<>(organization == null
                    ? List.of("war", "declare", scope, target, reason)
                    : List.of("org", "declarewar", organization.getOrganizationName(), target, reason));
            if (goalTownName != null) command.add(goalTownName);
            if (goalOrganizationName != null && reason.equalsIgnoreCase(WarReason.DESTROY_THREAT.name())
                    && !target.equalsIgnoreCase(goalOrganizationName)) {
                command.add(goalOrganizationName);
            }
            context.executeCommand(player, command.toArray(String[]::new));
            refresh.run();
        });
    }

    private static Town playerTown(Player player) {
        return TownyAPI.getInstance().getTown(player);
    }

    private static String decimal(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    private static double sum(Map<String, Double> values) {
        double total = 0D;
        for (Double value : values.values()) {
            if (value != null && Double.isFinite(value)) {
                total += value;
            }
        }
        return total;
    }
}
