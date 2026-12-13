package com.thatguycy.worlddynamicsengine.manager.menu;

import com.thatguycy.worlddynamicsengine.model.WDEtown;
import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import java.util.ArrayList;
import java.util.function.BooleanSupplier;
import java.util.List;
import org.bukkit.entity.Player;
import org.bukkit.Material;

final class TownManagementMenu {
    private final ManagementMenuContext context;
    private final WorldDynamicsEngine plugin;
    private final GovernanceMenuSupport governance;

    TownManagementMenu(ManagementMenuContext context, GovernanceMenuSupport governance) {
        this.context = context;
        this.plugin = context.plugin();
        this.governance = governance;
    }

    void openConscript(Player player, String town, String resident) {
        if (plugin.govEnabled && townAuthority(player, town, true)) {
            openConscriptManagement(player, town, resident);
        } else player.sendMessage(context.text("management.denied"));
    }

    void open(Player player, String requested) {
        if (!plugin.govEnabled) { player.sendMessage(context.text("unavailable")); return; }
        var own = GovernanceMenuSupport.playerTown(player);
        String name = requested == null ? (own == null ? null : own.getName()) : requested;
        WDEtown town = name == null ? null : plugin.getTownManager().getTown(name);
        if (town == null) { player.sendMessage(context.text("management.no_town")); return; }
        MenuView menu = context.menu(player, context.text("management.town_title", name));
        Runnable refresh = () -> open(player, name);
        BooleanSupplier govern = () -> plugin.govEnabled && townAuthority(player, name, false);
        BooleanSupplier direct = () -> plugin.govEnabled && townAuthority(player, name, true);
        List<String> info = new ArrayList<>(List.of(context.text("management.government", context.managementValue(town.getGovernmentType())),
                context.text("management.leader", town.getTownLeader()), context.text("management.faith", town.getReligionName()),
                context.text("management.parent", town.getNationName()),
                context.text("management.tax", context.managementValue(town.getResidentTaxType()), town.getResidentTaxAmount()),
                context.text("management.conscripts", town.getConscripts().size(), plugin.getTownManager().getTownConscriptLimit(town))));
        if ("REPUBLIC".equalsIgnoreCase(town.getGovernmentType())) info.add(context.text("management.election_days", town.getElectionIntervalDays()));
        context.button(menu, 4, Material.WRITTEN_BOOK, name, info, null);
        context.button(menu, 8, Material.COMPASS, context.text("management.browse_towns"), List.of(), () -> context.managementChoices(player,
                context.text("management.browse_towns"), plugin.getTownManager().getAllTowns().stream().map(WDEtown::getTownName).sorted().toList(),
                0, value -> open(player, value), refresh));
        if (govern.getAsBoolean()) {
            context.button(menu, 20, Material.COMMAND_BLOCK, context.text("management.setgov"), List.of(), () -> context.managementChoices(player,
                    context.text("management.setgov"), List.of("DICTATORSHIP", "REPUBLIC"), 0,
                    value -> context.managementSubmit(player, govern, context.managementValue(value), refresh, "town", name, "setgovtype", value), refresh));
            if ("DICTATORSHIP".equalsIgnoreCase(town.getGovernmentType())) {
                context.button(menu, 21, Material.PLAYER_HEAD, context.text("management.setleader"), List.of(), () -> context.managementChoices(player,
                        context.text("management.setleader"), townResidents(name), 0,
                        value -> context.managementSubmit(player, govern, value, refresh, "town", name, "setleader", value), refresh));
            } else if ("REPUBLIC".equalsIgnoreCase(town.getGovernmentType())) {
                context.button(menu, 21, Material.CLOCK, context.text("management.setdays"), List.of(), () -> context.managementNumber(player, refresh, value -> {
                    if (!value.matches("[1-9][0-9]{0,8}")) return false;
                    context.managementSubmit(player, govern, context.text("management.election_days", value), refresh, "town", name, "setelectiondays", value);
                    return true;
                }));
            }
            if (plugin.religionEnabled) context.button(menu, 24, Material.ENCHANTED_BOOK, context.text("management.setfaith"), List.of(context.text("management.cost_hint")),
                    () -> context.managementChoices(player, context.text("management.setfaith"), governance.faithChoices(), 0,
                            value -> context.managementSubmit(player, () -> govern.getAsBoolean() && plugin.religionEnabled, context.managementValue(value), refresh,
                                    "ideology", "settown", name, value), refresh));
        }
        if (direct.getAsBoolean()) context.button(menu, 30, Material.IRON_SWORD, context.text("management.conscript_manage"), List.of(), () ->
                context.managementChoices(player, context.text("management.conscript_manage"), townResidents(name), 0,
                        value -> openConscriptManagement(player, name, value), refresh));
        if ("REPUBLIC".equalsIgnoreCase(town.getGovernmentType()) && own != null && own.getName().equalsIgnoreCase(name)
                && (town.hasActiveElection() || System.currentTimeMillis() >= town.getLastElectionAt()
                        + Math.max(1L, town.getElectionIntervalDays()) * 86400000L)) {
            context.button(menu, 22, Material.PLAYER_HEAD, context.text("management.nominate"), List.of(), () ->
                    context.managementChoices(player, context.text("management.nominate"), townResidents(name), 0,
                            value -> context.managementSubmit(player, () -> plugin.govEnabled && GovernanceMenuSupport.playerTown(player) != null
                                    && name.equalsIgnoreCase(GovernanceMenuSupport.playerTown(player).getName()), value, refresh,
                                    "town", name, "nominateleader", value), refresh));
        }
        if ("REPUBLIC".equalsIgnoreCase(town.getGovernmentType()) && town.hasActiveElection()
                && own != null && own.getName().equalsIgnoreCase(name)) {
            context.button(menu, 32, Material.PAPER, context.text("management.vote"), List.of(), () -> context.managementChoices(player, context.text("management.vote"),
                    town.getTownLeaderCandidates(), 0, value -> context.managementSubmit(player, () -> plugin.govEnabled
                            && GovernanceMenuSupport.playerTown(player) != null && name.equalsIgnoreCase(GovernanceMenuSupport.playerTown(player).getName()),
                            value, refresh, "town", name, "voteleader", value), refresh));
        }
        context.back(menu, () -> context.openHome(player));
        player.openInventory(menu.inventory);
    }

    private void openConscriptManagement(Player player, String townName, String residentName) {
        WDEtown town = plugin.getTownManager().getTown(townName);
        if (town == null) { player.sendMessage(context.text("stale")); return; }
        MenuView menu = context.menu(player, context.text("management.conscript_manage"));
        Runnable refresh = () -> open(player, townName);
        BooleanSupplier allowed = () -> plugin.govEnabled && townAuthority(player, townName, true);
        boolean enlisted = town.isConscript(residentName);
        context.button(menu, 22, Material.PLAYER_HEAD, residentName, List.of(context.text(enlisted ? "selected" : "pending")), null);
        context.button(menu, 30, Material.IRON_SWORD, context.text(enlisted ? "management.remove_conscript" : "management.add_conscript"), List.of(),
                () -> context.managementSubmit(player, allowed, residentName, refresh, "town", townName, "setconscript", residentName, enlisted ? "disabled" : "enabled"));
        if (enlisted) context.button(menu, 32, Material.GOLD_INGOT, context.text("management.taxfree"), List.of(),
                () -> context.managementSubmit(player, allowed, residentName, refresh, "town", townName, "setconscriptprivilege",
                        residentName, "taxfree", town.isConscriptTaxExempt(residentName) ? "disabled" : "enabled"));
        context.back(menu, refresh);
        player.openInventory(menu.inventory);
    }

    private boolean townAuthority(Player player, String name, boolean direct) {
        var town = GovernanceMenuSupport.playerTown(player);
        WDEtown record = plugin.getTownManager().getTown(name);
        if (record == null || town == null) return false;
        boolean local = town.getName().equalsIgnoreCase(name)
                && (player.getName().equalsIgnoreCase(record.getTownLeader())
                    || town.getMayor() != null && player.getUniqueId().equals(town.getMayor().getUUID()));
        var target = com.palmergames.bukkit.towny.TownyAPI.getInstance().getTown(name);
        var targetNation = target == null ? null : target.getNationOrNull();
        return local || !direct && targetNation != null
                && plugin.getNationManager().hasNationExecutiveAuthority(targetNation.getName(), player.getName());
    }

    private List<String> townResidents(String name) {
        var town = com.palmergames.bukkit.towny.TownyUniverse.getInstance().getTown(name);
        return town == null ? List.of() : town.getResidents().stream().map(r -> r.getName()).sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }
}
