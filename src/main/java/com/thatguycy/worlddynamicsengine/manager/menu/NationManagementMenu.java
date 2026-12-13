package com.thatguycy.worlddynamicsengine.manager.menu;

import com.thatguycy.worlddynamicsengine.model.WDEnation;
import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.function.BooleanSupplier;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.BiConsumer;
import org.bukkit.entity.Player;
import org.bukkit.Material;

final class NationManagementMenu {
    private final ManagementMenuContext context;
    private final WorldDynamicsEngine plugin;
    private final GovernanceMenuSupport governance;
    private final BiConsumer<Player, String> openTown;

    NationManagementMenu(ManagementMenuContext context, GovernanceMenuSupport governance,
                         BiConsumer<Player, String> openTown) {
        this.context = context;
        this.plugin = context.plugin();
        this.governance = governance;
        this.openTown = openTown;
    }

    void open(Player player, String requested) {
        var own = GovernanceMenuSupport.playerTown(player);
        String name = requested == null ? (own == null || own.getNationOrNull() == null ? null : own.getNationOrNull().getName()) : requested;
        WDEnation nation = name == null ? null : plugin.getNationManager().getNation(name);
        if (!plugin.govEnabled) { player.sendMessage(context.text("unavailable")); return; }
        if (nation == null) { player.sendMessage(context.text("management.no_nation")); return; }
        MenuView menu = context.menu(player, context.text("management.nation_title", name));
        Runnable refresh = () -> open(player, name);
        BooleanSupplier executive = () -> plugin.govEnabled && governance.nationRole(player, name, "executive");
        BooleanSupplier leaderChange = () -> plugin.govEnabled && governance.nationRole(player, name, "leader_change");
        BooleanSupplier regimeChange = () -> plugin.govEnabled && governance.nationRole(player, name, "regime_change");
        BooleanSupplier government = () -> plugin.govEnabled && governance.nationRole(player, name, "government");
        BooleanSupplier army = () -> plugin.armyEnabled && governance.nationRole(player, name, "army");
        BooleanSupplier marshal = () -> plugin.armyEnabled && plugin.getGovernmentPositionRegistry() != null
                && plugin.getGovernmentPositionRegistry().hasCapability(name, player.getName(),
                        com.thatguycy.worlddynamicsengine.api.government.GovernmentPositionRegistry
                                .CAPABILITY_MARSHAL_TELEPORT);
        BooleanSupplier authority = () -> plugin.govEnabled && governance.nationRole(player, name, "authority");
        var governmentDefinition = plugin.getNationGovernmentRegistry() == null ? null
                : plugin.getNationGovernmentRegistry().getGovernment(nation.getGovernmentType());
        var leaderSelection = governmentDefinition == null
                ? com.thatguycy.worlddynamicsengine.api.government.NationGovernment.LeaderSelection.APPROVAL_VOTE
                : governmentDefinition.leaderSelection();
        context.button(menu, 4, Material.WRITTEN_BOOK, name, List.of(context.text("management.government", context.managementValue(nation.getGovernmentType())),
                context.text("management.leader", nation.getGovernmentLeader()), context.text("management.army_leader", nation.getArmyCommander()),
                context.text("management.faith", nation.getReligionName()), context.text("management.member_count", nation.getGovernmentMembers().size(),
                        nation.getArmyMembers().size(), nation.getTownNames().size())), null);
        context.button(menu, 8, Material.COMPASS, context.text("management.browse_nations"), List.of(), () -> context.managementChoices(player,
                context.text("management.browse_nations"), plugin.getNationManager().getAllNations().stream().map(WDEnation::getNationName).sorted().toList(),
                0, value -> open(player, value), refresh));
        context.button(menu, 16, Material.GRASS_BLOCK, context.text("management.towns"), List.of(), () -> context.managementChoices(player,
                context.text("management.towns"), nation.getTownNames(), 0, value -> openTown.accept(player, value), refresh));
        var positionRegistry = plugin.getGovernmentPositionRegistry();
        if (positionRegistry != null && !positionRegistry.getPositions().isEmpty()) {
            context.button(menu, 25, Material.BOOKSHELF, context.text("management.positions"),
                    List.of(context.text("management.positions_hint")),
                    () -> openGovernmentPositions(player, name, 0));
        }
        if (executive.getAsBoolean()) {
            if (plugin.armyEnabled) managementPlayerAction(menu, 21, player, name, "appointarmycommander", "management.appoint_commander",
                    governance.nationResidents(name), () -> executive.getAsBoolean() && plugin.armyEnabled, refresh);
            if (!plugin.getNationManager().requiresGovernmentPositionElection(nation)) {
                managementPlayerAction(menu, 22, player, name, "addgovmember", "management.add_government",
                        governance.nationResidents(name), executive, refresh);
                managementPlayerAction(menu, 23, player, name, "kickgovmember", "management.remove_government",
                        nation.getGovernmentMembers(), executive, refresh);
            }
        }
        if (regimeChange.getAsBoolean()) {
            context.button(menu, 19, Material.COMMAND_BLOCK, context.text("management.setgov"), List.of(), () -> context.managementChoices(player,
                    context.text("management.setgov"), plugin.getValidGovernmentTypes(), 0,
                    value -> context.managementSubmit(player, regimeChange, context.managementValue(value), refresh, "nation", name, "setgovtype", value), refresh));
        }
        if (leaderChange.getAsBoolean()
                && leaderSelection != com.thatguycy.worlddynamicsengine.api.government.NationGovernment.LeaderSelection.SCHEDULED_ELECTION
                && leaderSelection != com.thatguycy.worlddynamicsengine.api.government.NationGovernment.LeaderSelection.LIFELONG) {
            managementPlayerAction(menu, 20, player, name,
                    "setgovleader", "management.setleader", governance.nationResidents(name), leaderChange, refresh);
        }
        if (government.getAsBoolean()) {
            if (leaderSelection == com.thatguycy.worlddynamicsengine.api.government.NationGovernment.LeaderSelection.SCHEDULED_ELECTION) context.button(menu, 28, Material.CLOCK,
                    context.text("management.start_election"), List.of(), () -> context.managementSubmit(player, government,
                            context.text("management.start_election"), refresh, "nation", name, "startelection"));
        }
        if (army.getAsBoolean()) {
            managementPlayerAction(menu, 29, player, name, "enlistarmymember", "management.enlist", governance.nationResidents(name), army, refresh);
            managementPlayerAction(menu, 30, player, name, "dischargearmymember", "management.discharge", nation.getArmyMembers(), army, refresh);
        }
        if (army.getAsBoolean() || marshal.getAsBoolean()) {
            managementPlayerAction(menu, 31, player, name, "tpconscript", "management.tpconscript",
                    nation.getTownNames().stream().map(plugin.getTownManager()::getTown).filter(Objects::nonNull)
                            .flatMap(t -> t.getConscripts().keySet().stream()).sorted().toList(),
                    () -> army.getAsBoolean() || marshal.getAsBoolean(), refresh);
            context.button(menu, 32, Material.ENDER_PEARL, context.text("management.tpchair"), List.of(), () ->
                    context.managementSubmit(player, () -> army.getAsBoolean() || marshal.getAsBoolean(),
                            context.text("management.tpchair"), refresh, "nation", name, "tpchaircommander"));
        }
        if (authority.getAsBoolean()) {
            managementPlayerAction(menu, 37, player, name, "adddiplomat", "management.add_diplomat", governance.nationResidents(name), authority, refresh);
            managementPlayerAction(menu, 38, player, name, "removediplomat", "management.remove_diplomat", governance.nationResidents(name), authority, refresh);
            context.button(menu, 39, Material.GOLD_INGOT, context.text("management.settax"), List.of(), () -> context.managementChoices(player,
                    context.text("management.towns"), nation.getTownNames(), 0, town -> context.managementChoices(player,
                            context.text("management.settax"), List.of("fixed"), 0, type -> context.managementNumber(player, refresh, amount -> {
                                try { if (new BigDecimal(amount).signum() < 0 || !Double.isFinite(Double.parseDouble(amount))) return false; }
                                catch (NumberFormatException ex) { return false; }
                                context.managementSubmit(player, authority, context.text("management.tax", context.managementValue(type), amount), refresh,
                                        "nation", name, "settowntax", town, type, amount);
                                return true;
                            }), refresh), refresh));
        }
        if (plugin.religionEnabled && (executive.getAsBoolean() || government.getAsBoolean())) {
            context.button(menu, 24, Material.ENCHANTED_BOOK, context.text("management.setfaith"), List.of(context.text("management.cost_hint")), () ->
                    context.managementChoices(player, context.text("management.setfaith"), governance.faithChoices(), 0, value ->
                            context.managementSubmit(player, () -> plugin.religionEnabled && (executive.getAsBoolean() || government.getAsBoolean()),
                                    context.managementValue(value), refresh, "ideology", "setnation", name, value), refresh));
        }
        if (!"DICTATORSHIP".equalsIgnoreCase(nation.getGovernmentType()) && governance.memberOfNation(player, name)) {
            if (nation.hasActiveElection()) managementPlayerAction(menu, 41, player, name, "voteleader", "management.vote",
                    leaderSelection == com.thatguycy.worlddynamicsengine.api.government.NationGovernment.LeaderSelection.SCHEDULED_ELECTION
                            && !nation.getGovernmentLeaderCandidates().isEmpty()
                            ? nation.getGovernmentLeaderCandidates() : List.of("yes", "no"),
                    () -> plugin.govEnabled && governance.memberOfNation(player, name), refresh);
            if (plugin.armyEnabled && nation.hasActiveArmyCommanderVote()) managementPlayerAction(menu, 42, player, name,
                    "votearmycommander", "management.vote_army",
                    leaderSelection == com.thatguycy.worlddynamicsengine.api.government.NationGovernment.LeaderSelection.SCHEDULED_ELECTION
                            && !nation.getArmyCommanderCandidates().isEmpty()
                            ? nation.getArmyCommanderCandidates() : List.of("yes", "no"),
                    () -> plugin.armyEnabled && governance.memberOfNation(player, name), refresh);
        }
        context.back(menu, () -> context.openHome(player));
        player.openInventory(menu.inventory);
    }

    private void openGovernmentPositions(Player player, String nationName, int requestedPage) {
        WDEnation nation = plugin.getNationManager().getNation(nationName);
        var registry = plugin.getGovernmentPositionRegistry();
        if (!plugin.govEnabled || nation == null || registry == null) {
            player.sendMessage(context.text("management.no_positions"));
            return;
        }

        List<com.thatguycy.worlddynamicsengine.api.government.GovernmentPosition> positions =
                registry.getPositions().stream()
                        .sorted(Comparator.comparing(position -> governmentPositionName(position)
                                .toLowerCase(Locale.ROOT)))
                        .toList();
        MenuView menu = context.menu(player, context.text("management.positions_title", nationName));
        int start = context.paginate(menu, positions.size(), requestedPage,
                page -> openGovernmentPositions(player, nationName, page));
        for (int i = start; i < Math.min(start + 45, positions.size()); i++) {
            var position = positions.get(i);
            List<String> members = registry.getMembers(nationName, position.id());
            int maximum = registry.getMaximumMembers(nationName, position.id());
            String candidate = plugin.getNationManager()
                    .getGovernmentPositionElectionCandidate(nation, position.id());
            List<String> lore = new ArrayList<>();
            lore.add(context.text("management.position_holders",
                    members.isEmpty() ? context.text("management.values.none") : String.join(", ", members)));
            lore.add(context.text("management.position_seats", members.size(), maximum));
            if (candidate != null) {
                lore.add(context.text("management.position_candidate", candidate));
            }
            context.button(menu, i - start, Material.NAME_TAG, governmentPositionName(position), lore,
                    () -> openGovernmentPosition(player, nationName, position.id()));
        }
        context.back(menu, () -> open(player, nationName));
        player.openInventory(menu.inventory);
    }

    private void openGovernmentPosition(Player player, String nationName, String positionId) {
        WDEnation nation = plugin.getNationManager().getNation(nationName);
        var registry = plugin.getGovernmentPositionRegistry();
        var position = registry == null ? null : registry.getPosition(positionId);
        if (!plugin.govEnabled || nation == null || position == null) {
            player.sendMessage(context.text("management.no_positions"));
            open(player, nationName);
            return;
        }

        List<String> holders = registry.getMembers(nationName, position.id());
        int maximum = registry.getMaximumMembers(nationName, position.id());
        String candidate = plugin.getNationManager()
                .getGovernmentPositionElectionCandidate(nation, position.id());
        MenuView menu = context.menu(player, context.text("management.position_title", governmentPositionName(position)));
        Runnable refresh = () -> openGovernmentPosition(player, nationName, position.id());
        BooleanSupplier executive = () -> plugin.govEnabled && governance.nationRole(player, nationName, "executive");
        BooleanSupplier eligibleVoter = () -> plugin.govEnabled && governance.memberOfNation(player, nationName)
                && plugin.getNationManager().isEligibleNationVoter(nation, player.getUniqueId());

        List<String> details = new ArrayList<>();
        details.add(context.text("management.position_holders",
                holders.isEmpty() ? context.text("management.values.none") : String.join(", ", holders)));
        details.add(context.text("management.position_seats", holders.size(), maximum));
        if (candidate != null) {
            details.add(context.text("management.position_candidate", candidate));
        }
        context.button(menu, 4, Material.WRITTEN_BOOK, governmentPositionName(position), details, null);

        if (executive.getAsBoolean() && holders.size() < maximum && candidate == null) {
            List<String> candidates = governance.nationResidents(nationName).stream()
                    .filter(resident -> holders.stream().noneMatch(resident::equalsIgnoreCase))
                    .toList();
            if (!candidates.isEmpty()) {
                context.button(menu, 20, Material.EMERALD, context.text("management.position_nominate"), List.of(),
                        () -> context.managementChoices(player, context.text("management.position_nominate"), candidates, 0,
                                value -> context.managementSubmit(player, executive,
                                        context.text("management.position_nominate_summary",
                                                value, governmentPositionName(position)),
                                        refresh, "nation", nationName, "appointposition", position.id(), value),
                                refresh));
            }
        }
        if (executive.getAsBoolean() && !holders.isEmpty()) {
            context.button(menu, 22, Material.REDSTONE, context.text("management.position_dismiss"), List.of(),
                    () -> context.managementChoices(player, context.text("management.position_dismiss"), holders, 0,
                            value -> context.managementSubmit(player, executive,
                                    context.text("management.position_dismiss_summary",
                                            value, governmentPositionName(position)),
                                    refresh, "nation", nationName, "dismissposition", position.id(), value),
                            refresh));
        }
        if (candidate != null && eligibleVoter.getAsBoolean()) {
            context.button(menu, 24, Material.PAPER, context.text("management.position_vote"),
                    List.of(context.text("management.position_vote_candidate", candidate)),
                    () -> context.managementChoices(player, context.text("management.position_vote"),
                            List.of("yes", "no"), 0,
                            value -> context.managementSubmit(player, eligibleVoter,
                                    context.text("management.position_vote_summary",
                                            context.managementValue(value), governmentPositionName(position)),
                                    refresh, "nation", nationName, "voteposition", position.id(), value),
                            refresh));
        }

        context.back(menu, () -> openGovernmentPositions(player, nationName, 0));
        player.openInventory(menu.inventory);
    }

    private String governmentPositionName(
            com.thatguycy.worlddynamicsengine.api.government.GovernmentPosition position) {
        String key = "government_position_" + position.id();
        String localized = plugin.getLocaleMessage(key);
        return key.equals(localized) ? position.displayName() : localized;
    }

    private void managementPlayerAction(MenuView menu, int slot, Player player, String nation, String action, String title,
                                        List<String> choices, BooleanSupplier allowed, Runnable refresh) {
        context.button(menu, slot, Material.PLAYER_HEAD, context.text(title), List.of(), () -> context.managementChoices(player, context.text(title),
                List.copyOf(choices), 0, value -> context.managementSubmit(player, allowed, value, refresh, "nation", nation, action, value), refresh));
    }
}
