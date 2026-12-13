package com.thatguycy.worlddynamicsengine.manager.menu;

import com.thatguycy.worlddynamicsengine.manager.economy.EconomyBridge;
import com.thatguycy.worlddynamicsengine.manager.organization.OrgManager;
import com.thatguycy.worlddynamicsengine.model.organization.SovereignSubjectState;
import com.thatguycy.worlddynamicsengine.model.war.WarReason;
import com.thatguycy.worlddynamicsengine.model.WDEnation;
import com.thatguycy.worlddynamicsengine.model.WDEorg;
import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.function.BooleanSupplier;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import org.bukkit.entity.Player;
import org.bukkit.Material;

final class OrganizationMenu {
    private final ManagementMenuContext context;
    private final WorldDynamicsEngine plugin;
    private final GovernanceMenuSupport governance;
    private final WarMenu warMenu;
    private final PeaceTreatyMenu peace;
    private final BiConsumer<Player, String> openNation;
    private final BiConsumer<Player, String> openTown;
    private final BiConsumer<Player, String> openCulture;

    OrganizationMenu(ManagementMenuContext context, GovernanceMenuSupport governance, WarMenu warMenu,
                     PeaceTreatyMenu peace, BiConsumer<Player, String> openNation,
                     BiConsumer<Player, String> openTown, BiConsumer<Player, String> openCulture) {
        this.context = context;
        this.plugin = context.plugin();
        this.governance = governance;
        this.warMenu = warMenu;
        this.peace = peace;
        this.openNation = openNation;
        this.openTown = openTown;
        this.openCulture = openCulture;
    }

    void openSection(Player player, MenuPage page, String first) {
        WDEorg org = plugin.getOrgManager().getOrganization(first);
        if (org == null || !orgPermission(player, org, "viewer")) {
            player.sendMessage(context.text("orgmenu.missing"));
            return;
        }
        switch (page) {
            case ORG_MEMBERS -> openOrganizationMembers(player, org, 0);
            case ORG_APPLICATIONS -> openOrganizationApplications(player, org, 0);
            case ORG_WAR_VOTES -> openOrganizationWarVotes(player, org, 0);
            case ORG_WARS -> openOrganizationWars(player, org, 0);
            default -> throw new IllegalStateException();
        }
    }

    private String orgType(WDEorg org) {
        return context.text("orgmenu.types." + org.getOrganizationType().toLowerCase(Locale.ROOT));
    }

    private String orgActor(Player player) {
        var town = GovernanceMenuSupport.playerTown(player);
        String nation = town == null || town.getNationOrNull() == null ? null : town.getNationOrNull().getName();
        return nation != null && governance.nationRole(player, nation, "authority") ? nation : null;
    }

    private boolean orgPermission(Player player, WDEorg org, String role) {
        if (!plugin.orgEnabled || plugin.getOrgManager().getOrganization(org.getOrganizationName()) != org) return false;
        String actor = orgActor(player);
        return switch (role) {
            case "member" -> actor != null && org.hasMemberNation(actor);
            case "chairman" -> actor != null && actor.equalsIgnoreCase(org.getChairmanNationName());
            case "leader" -> player.getUniqueId().equals(org.getLeaderUUID()) || orgPermission(player, org, "chairman");
            case "applicant" -> actor != null && !org.hasMemberNation(actor);
            case "viewer" -> true;
            default -> false;
        };
    }

    private String decimal(double value) {
        return String.format(Locale.ROOT, "%.2f", value);
    }

    void openOrganizationBrowser(Player player, String type, int page) {
        if (!plugin.orgEnabled) { player.sendMessage(context.text("unavailable")); return; }
        List<WDEorg> orgs = plugin.getOrgManager().getAllOrganizations().stream()
                .filter(org -> type == null || type.equalsIgnoreCase(org.getOrganizationType())).toList();
        MenuView menu = context.menu(player, context.text("orgmenu.title"));
        int start = context.paginate(menu, orgs.size(), page, p -> openOrganizationBrowser(player, type, p));
        for (int i = start; i < Math.min(start + 45, orgs.size()); i++) {
            WDEorg org = orgs.get(i);
            context.button(menu, i - start, org.isSovereignEmpire() ? Material.NETHERITE_BLOCK : Material.GOLD_BLOCK,
                    org.getOrganizationName(), List.of(orgType(org), context.text("orgmenu.chairman", org.getChairmanNationName()),
                            context.text("orgmenu.members_count", org.getMemberNationNames().size())), () -> openOrganization(player, org.getOrganizationName()));
        }
        context.button(menu, 47, Material.HOPPER, context.text("orgmenu.filter"), List.of(), () -> context.managementChoices(player,
                context.text("orgmenu.filter"), List.of("TRADE_ALLIANCE", "MILITARY_ALLIANCE", "SOVEREIGN_EMPIRE", "IDEOLOGICAL_ALLIANCE"),
                0, value -> openOrganizationBrowser(player, value, 0), () -> openOrganizationBrowser(player, null, 0)));
        if (orgActor(player) != null) context.button(menu, 48, Material.ANVIL, context.text("orgmenu.create"),
                List.of(context.text("orgmenu.creation_cost", formatOrgCharge(plugin.getOrgFormationCostCharge()))), () ->
                context.managementChoices(player, context.text("orgmenu.create"), List.of("TRADE_ALLIANCE", "MILITARY_ALLIANCE", "SOVEREIGN_EMPIRE", "IDEOLOGICAL_ALLIANCE"),
                        0, value -> context.managementInput(player, () -> openOrganizationBrowser(player, null, 0), name -> {
                            if (!name.matches("[\\p{L}\\p{N}_-]{2,24}")) return false;
                            context.managementSubmit(player, () -> plugin.orgEnabled && orgActor(player) != null,
                                    context.text("orgmenu.create_summary", name, context.text("orgmenu.types." + value.toLowerCase(Locale.ROOT)),
                                            formatOrgCharge(plugin.getOrgFormationCostCharge())),
                                    () -> openOrganizationBrowser(player, null, 0), "org", "create", name, value);
                            return true;
                        }, "orgmenu.input_name", "orgmenu.invalid_name"), () -> openOrganizationBrowser(player, null, 0)));
        context.back(menu, () -> context.openHome(player));
        player.openInventory(menu.inventory);
    }

    void openOrganization(Player player, String name) {
        WDEorg org = plugin.getOrgManager().getOrganization(name);
        if (!plugin.orgEnabled || org == null) { player.sendMessage(context.text("orgmenu.missing")); return; }
        OrgManager manager = plugin.getOrgManager();
        MenuView menu = context.menu(player, context.text("orgmenu.detail", orgType(org), name));
        Runnable refresh = () -> openOrganization(player, name);
        List<String> info = new ArrayList<>(List.of(context.text("orgmenu.chairman", org.getChairmanNationName()),
                context.text("orgmenu.founder", org.getNationName()), context.text("orgmenu.members_count", org.getMemberNationNames().size()),
                context.text("orgmenu.balance", decimal(org.getBalance()), plugin.getDefaultEconomyCurrency()),
                context.text("orgmenu.maintenance", formatOrgCharge(plugin.getOrgMaintenanceCostCharge()),
                        plugin.getOrganizationMaintenanceIntervalHours())));
        context.button(menu, 4, Material.WRITTEN_BOOK, name, info, null);
        context.button(menu, 19, Material.PLAYER_HEAD, context.text(org.isSovereignEmpire() ? "orgmenu.subjects" : "orgmenu.members"), List.of(), () ->
                openOrganizationMembers(player, org, 0));
        context.button(menu, 21, Material.PAPER, context.text("orgmenu.applications"), List.of(context.text("orgmenu.applications_hint")), () ->
                openOrganizationApplications(player, org, 0));
        context.button(menu, 23, Material.GOLD_INGOT, context.text("orgmenu.deposit"), List.of(context.text("orgmenu.deposit_hint")), () ->
                organizationMoney(player, org, false));
        if (orgPermission(player, org, "leader")) {
            context.button(menu, 24, Material.GOLD_NUGGET, context.text("orgmenu.withdraw"), List.of(context.text("orgmenu.withdraw_hint")), () ->
                    organizationMoney(player, org, true));
            context.button(menu, 51, Material.TNT, context.text("orgmenu.dissolve"), List.of(context.text("orgmenu.dissolve_warning")), () ->
                    context.managementSubmit(player, () -> orgPermission(player, org, "leader"), context.text("orgmenu.dissolve_warning"),
                            () -> openOrganizationBrowser(player, null, 0), "org", "dissolve", name));
        }
        if (orgPermission(player, org, "applicant")) context.button(menu, 47, Material.LIME_DYE, context.text("orgmenu.apply"), List.of(), () ->
                context.managementSubmit(player, () -> orgPermission(player, org, "applicant"), context.text("orgmenu.apply"), refresh, "org", "applynation", name));
        if (orgPermission(player, org, "member") && (!org.isSovereignEmpire() || !orgPermission(player, org, "chairman"))) {
            context.button(menu, 48, Material.RED_DYE, context.text(org.isSovereignEmpire() ? "orgmenu.independence" : "orgmenu.leave"),
                    List.of(context.text(org.isSovereignEmpire() ? "orgmenu.independence_warning" : "orgmenu.leave_warning")), () ->
                            context.managementSubmit(player, () -> orgPermission(player, org, "member"),
                                    context.text(org.isSovereignEmpire() ? "orgmenu.independence_warning" : "orgmenu.leave_warning"), refresh, "org", "leave", name));
        }
        if (manager.isTradeAlliance(org)) {
            context.button(menu, 30, Material.BARRIER, context.text("orgmenu.sanctions"), List.of(context.text("orgmenu.sanction_rules")), () ->
                    context.managementChoices(player, context.text("orgmenu.sanctions"), new ArrayList<>(manager.getTradeSanctionTargets(org)), 0,
                            target -> openSanctionTarget(player, org, target), refresh));
            if (orgPermission(player, org, "member")) context.button(menu, 32, Material.RED_BANNER, context.text("orgmenu.new_sanction"), List.of(), () ->
                    context.managementChoices(player, context.text("orgmenu.new_sanction"), plugin.getNationManager().getAllNations().stream()
                            .map(WDEnation::getNationName).toList(), 0, target -> openSanctionTarget(player, org, target), refresh));
        } else if (manager.isMilitaryAlliance(org)) {
            context.button(menu, 30, Material.IRON_SWORD, context.text("orgmenu.war_proposals"), List.of(), () -> openOrganizationWarVotes(player, org, 0));
            context.button(menu, 32, Material.MAP, context.text("orgmenu.wars"), List.of(), () -> openOrganizationWars(player, org, 0));
            if (orgPermission(player, org, "member")) context.button(menu, 28, Material.RED_BANNER, context.text("orgmenu.declare"), List.of(context.text("orgmenu.declare_hint")), () ->
                    context.managementChoices(player, context.text("orgmenu.declare"), plugin.getNationManager().getAllNations().stream()
                            .map(WDEnation::getNationName).filter(n -> !org.hasMemberNation(n)).toList(), 0,
                            target -> warMenu.chooseReason(player, org, "nation", target), refresh));
            organizationPeaceButtons(menu, player, org);
        } else if (manager.isIdeologicalAlliance(org)) {
            String ideology = manager.getIdeologicalAllianceIdeology(org);
            context.button(menu, 30, Material.ENCHANTED_BOOK, context.text("orgmenu.ideology", ideology),
                    List.of(context.text("orgmenu.faith_rules"),
                            context.text("orgmenu.faith_multipliers", plugin.getOrganizationConfig().getDouble("ideologicalAlliance.peaceTreaty.sameReligionClauseCostMultiplier", 1.5),
                                    plugin.getOrganizationConfig().getDouble("ideologicalAlliance.peaceTreaty.hereticClauseCostMultiplier", 0.75))),
                    () -> openCulture.accept(player, ideology));
            String actor = orgActor(player);
            double discount = actor != null && org.hasMemberNation(actor) ? manager.getIdeologicalAllianceConversionDiscountRate(actor, plugin.getNationManager()) : 0;
            context.button(menu, 32, Material.EMERALD, context.text("orgmenu.discount", decimal(discount * 100)),
                    List.of(context.text("orgmenu.discount_hint")), null);
        } else if (org.isSovereignEmpire()) {
            context.button(menu, 28, Material.NETHERITE_BLOCK, context.text("orgmenu.capability"),
                    List.of(context.text("orgmenu.capability_values", decimal(manager.getChairmanCapability(org, plugin.getNationManager())),
                            decimal(manager.getWeightedSubjectCapabilityTotal(org, plugin.getNationManager()))),
                            context.text("orgmenu.capability_hint")), null);
            context.button(menu, 30, Material.GOLD_BLOCK, context.text("orgmenu.tribute"), List.of(
                    context.text("orgmenu.regular_tribute", formatOrgCharge(manager.getSovereignTributeCharge()),
                            plugin.getOrganizationConfig().getLong("sovereignEmpire.tribute.intervalHours", 24)),
                    context.text("orgmenu.tribute_enabled", enabledText(plugin.getOrganizationConfig().getBoolean("sovereignEmpire.tribute.enabled", true))),
                    context.text("orgmenu.garrison_hint")), null);
            context.button(menu, 32, Material.IRON_BARS, context.text("orgmenu.independence_wars"), List.of(), () -> openOrganizationWars(player, org, 0));
            organizationPeaceButtons(menu, player, org);
            String actor = orgActor(player);
            if (actor != null && manager.isSovereignSubjectNation(org, actor)) context.button(menu, 37, Material.PLAYER_HEAD,
                    context.text("orgmenu.my_subject"), List.of(), () -> openSovereignSubject(player, name, actor));
        }
        context.back(menu, () -> openOrganizationBrowser(player, null, 0));
        player.openInventory(menu.inventory);
    }

    private String enabledText(boolean enabled) {
        return context.text(enabled ? "orgmenu.enabled" : "orgmenu.disabled");
    }

    private String formatOrgCharge(EconomyBridge.Charge charge) {
        return plugin.getEconomyBridge() == null ? charge.amount().toPlainString() + " " + charge.currency()
                : plugin.getEconomyBridge().format(charge);
    }

    private void organizationPeaceButtons(MenuView menu, Player player, WDEorg org) {
        if (peace.treatyActor(player) == null) return;
        context.button(menu, 39, Material.WRITABLE_BOOK, context.text("peace.title"), List.of(), () -> peace.openPeaceTreaty(player, org.getOrganizationName()));
        context.button(menu, 41, Material.CHEST, context.text("peace.inbox"), List.of(), () -> peace.openPeaceInbox(player, org.getOrganizationName()));
    }

    private void organizationMoney(Player player, WDEorg org, boolean withdraw) {
        context.managementNumber(player, () -> openOrganization(player, org.getOrganizationName()), amount -> {
            try { if (new BigDecimal(amount).signum() <= 0 || !Double.isFinite(Double.parseDouble(amount))) return false; }
            catch (NumberFormatException ex) { return false; }
            context.managementSubmit(player, () -> orgPermission(player, org, withdraw ? "leader" : "viewer"),
                    context.text(withdraw ? "orgmenu.withdraw_summary" : "orgmenu.deposit_summary", amount, plugin.getDefaultEconomyCurrency()),
                    () -> openOrganization(player, org.getOrganizationName()), "org", withdraw ? "withdraw" : "deposit", org.getOrganizationName(), amount);
            return true;
        });
    }

    private void openOrganizationMembers(Player player, WDEorg org, int page) {
        if (!orgPermission(player, org, "viewer")) { player.sendMessage(context.text("stale")); return; }
        List<String> members = new ArrayList<>(org.getMemberNationNames());
        if (org.isSovereignEmpire()) members.removeIf(member -> !plugin.getOrgManager().isSovereignSubjectNation(org, member));
        MenuView menu = context.menu(player, context.text(org.isSovereignEmpire() ? "orgmenu.subjects" : "orgmenu.members"));
        int start = context.paginate(menu, members.size(), page, p -> openOrganizationMembers(player, org, p));
        for (int i = start; i < Math.min(start + 45, members.size()); i++) {
            String member = members.get(i);
            List<String> lore = org.isSovereignEmpire() && plugin.getOrgManager().isSovereignSubjectNation(org, member)
                    ? subjectSummary(org, member)
                    : List.of(context.text("orgmenu.weight", decimal(plugin.getOrgManager().getNationWeight(org, member, plugin.getNationManager()))));
            context.button(menu, i - start, Material.PLAYER_HEAD, member, lore, () -> {
                if (org.isSovereignEmpire() && plugin.getOrgManager().isSovereignSubjectNation(org, member)) openSovereignSubject(player, org.getOrganizationName(), member);
                else openNation.accept(player, member);
            });
        }
        context.back(menu, () -> openOrganization(player, org.getOrganizationName()));
        player.openInventory(menu.inventory);
    }

    private void openOrganizationApplications(Player player, WDEorg org, int page) {
        if (!orgPermission(player, org, "viewer")) { player.sendMessage(context.text("stale")); return; }
        MenuView menu = context.menu(player, context.text("orgmenu.applications"));
        List<String> applicants = new ArrayList<>(org.getPendingNationApplications());
        int start = context.paginate(menu, applicants.size(), page, p -> openOrganizationApplications(player, org, p));
        for (int i = start; i < Math.min(start + 45, applicants.size()); i++) {
            String applicant = applicants.get(i);
            Map<String, Boolean> votes = org.getPendingNationVotes().getOrDefault(applicant, Map.of());
            List<String> lore = new ArrayList<>(List.of(context.text(org.isSovereignEmpire() ? "orgmenu.decree_hint" : "orgmenu.vote_hint")));
            votes.forEach((nation, support) -> lore.add(context.text("orgmenu.vote_entry", nation, context.text(support ? "orgmenu.support" : "orgmenu.oppose"))));
            context.button(menu, i - start, Material.PAPER, applicant, lore, () -> {
                String role = org.isSovereignEmpire() ? "chairman" : "member";
                if (!orgPermission(player, org, role)) { player.sendMessage(context.text("management.denied")); return; }
                context.managementChoices(player, context.text("orgmenu.review"), List.of("yes", "no"), 0, decision ->
                        context.managementSubmit(player, () -> orgPermission(player, org, role) && org.hasPendingApplication(applicant),
                                context.text("orgmenu.review_summary", applicant, context.managementValue(decision)), () -> openOrganizationApplications(player, org, page),
                                "org", org.isSovereignEmpire() ? "reviewjoin" : "votejoin", org.getOrganizationName(), applicant,
                                org.isSovereignEmpire() ? ("yes".equals(decision) ? "accept" : "reject") : decision),
                        () -> openOrganizationApplications(player, org, page));
            });
        }
        context.back(menu, () -> openOrganization(player, org.getOrganizationName()));
        player.openInventory(menu.inventory);
    }

    private void openSanctionTarget(Player player, WDEorg org, String target) {
        boolean sanctioned = plugin.getOrgManager().getTradeSanctionTargets(org).stream().anyMatch(target::equalsIgnoreCase);
        Runnable refresh = () -> openOrganization(player, org.getOrganizationName());
        if (!orgPermission(player, org, "member")) { player.sendMessage(context.text("orgmenu.sanction_rules")); return; }
        context.managementSubmit(player, () -> orgPermission(player, org, "member") && plugin.getOrgManager().isTradeAlliance(org)
                        && sanctioned == plugin.getOrgManager().getTradeSanctionTargets(org).stream().anyMatch(target::equalsIgnoreCase),
                context.text(sanctioned ? "orgmenu.remove_sanction" : "orgmenu.set_sanction", target), refresh,
                "org", "sanction", org.getOrganizationName(), target, sanctioned ? "disabled" : "enabled");
    }

    private void openOrganizationWarVotes(Player player, WDEorg org, int page) {
        if (!orgPermission(player, org, "viewer")) { player.sendMessage(context.text("stale")); return; }
        MenuView menu = context.menu(player, context.text("orgmenu.war_proposals"));
        var proposals = plugin.getOrgManager().getActiveMilitaryWarProposals(org);
        int start = context.paginate(menu, proposals.size(), page, p -> openOrganizationWarVotes(player, org, p));
        for (int i = start; i < Math.min(start + 45, proposals.size()); i++) {
            var proposal = proposals.get(i);
            List<String> lore = new ArrayList<>(List.of(context.text("orgmenu.proposer", proposal.getProposerNationName()),
                    context.text("war.reason", plugin.getLocaleMessage(proposal.getReason().messageKey()))));
            proposal.getVotes().forEach((nation, support) -> lore.add(context.text("orgmenu.vote_entry", nation, context.text(support ? "orgmenu.support" : "orgmenu.oppose"))));
            context.button(menu, i - start, Material.IRON_SWORD, proposal.getTargetNationName(), lore, () ->
                    context.managementChoices(player, context.text("orgmenu.war_proposals"), List.of("yes", "no"), 0, decision ->
                            context.managementSubmit(player, () -> orgPermission(player, org, "member")
                                            && plugin.getOrgManager().getActiveMilitaryWarProposals(org).stream().anyMatch(current ->
                                                    current.getTargetNationName().equals(proposal.getTargetNationName())
                                                            && current.getCreatedAt() == proposal.getCreatedAt()
                                                            && current.getProposerNationName().equals(proposal.getProposerNationName())),
                                    context.text("orgmenu.war_vote_summary", proposal.getTargetNationName(), context.managementValue(decision)),
                                    () -> openOrganizationWarVotes(player, org, page), "org", "votewar", org.getOrganizationName(), proposal.getTargetNationName(), decision),
                            () -> openOrganizationWarVotes(player, org, page)));
        }
        context.back(menu, () -> openOrganization(player, org.getOrganizationName()));
        player.openInventory(menu.inventory);
    }

    private void openOrganizationWars(Player player, WDEorg org, int page) {
        if (!orgPermission(player, org, "viewer")) { player.sendMessage(context.text("stale")); return; }
        MenuView menu = context.menu(player, context.text("orgmenu.wars"));
        if (org.isSovereignEmpire()) {
            var wars = plugin.getWarManager().getActiveMilitaryWars(null).stream()
                    .filter(w -> w.getAttackerNationNames().stream().anyMatch(org::hasMemberNation)
                            || w.getDefenderNationNames().stream().anyMatch(org::hasMemberNation)).toList();
            int start = context.paginate(menu, wars.size(), page, p -> openOrganizationWars(player, org, p));
            for (int i = start; i < Math.min(start + 45, wars.size()); i++) {
                var war = wars.get(i);
                context.button(menu, i - start, Material.MAP, context.text("orgmenu.war_pair", war.getAttackerNationName(), war.getDefenderNationName()),
                        List.of(context.text("orgmenu.war_score", decimal(war.getAttackerScore()), decimal(war.getDefenderScore()))),
                        () -> peace.openPeaceTreaty(player, null));
            }
        } else {
            var wars = plugin.getWarManager().getActiveMilitaryWars(org);
            int start = context.paginate(menu, wars.size(), page, p -> openOrganizationWars(player, org, p));
            for (int i = start; i < Math.min(start + 45, wars.size()); i++) {
                var war = wars.get(i);
                context.button(menu, i - start, Material.MAP, context.text("orgmenu.war_pair", war.getAttackerNationName(), war.getDefenderNationName()),
                        List.of(context.text("orgmenu.war_score", decimal(war.getAttackerScore()), decimal(war.getDefenderScore())),
                                context.text("war.reason", plugin.getLocaleMessage(war.getReason().messageKey()))),
                        () -> peace.openPeaceTreaty(player, org.getOrganizationName()));
            }
        }
        context.back(menu, () -> openOrganization(player, org.getOrganizationName()));
        player.openInventory(menu.inventory);
    }

    private List<String> subjectSummary(WDEorg org, String nation) {
        OrgManager manager = plugin.getOrgManager();
        List<String> summary = new ArrayList<>(List.of(context.text("orgmenu.tier", plugin.formatLocaleMessage("org_subject_tier_"
                        + manager.getSubjectAutonomyTier(org, nation).name().toLowerCase(Locale.ROOT))),
                context.text("orgmenu.suppression", manager.getSubjectSuppression(org, nation)),
                context.text("orgmenu.garrison", enabledText(manager.isGarrisonSubject(org, nation))),
                context.text("orgmenu.duty", enabledText(manager.isSubjectWarParticipationRequired(org, nation))),
                context.text("orgmenu.neutral", enabledText(manager.isNationNeutral(nation)))));
        WDEnation record = plugin.getNationManager().getNation(nation);
        if (record != null) {
            summary.add(context.text("management.leader", record.getGovernmentLeader()));
            summary.add(context.text("management.army_leader", record.getArmyCommander()));
            summary.add(context.text("management.faith", record.getReligionName()));
        }
        return summary;
    }

    void openSovereignSubject(Player player, String orgName, String nation) {
        WDEorg org = plugin.getOrgManager().getOrganization(orgName);
        OrgManager manager = plugin.getOrgManager();
        if (org == null || !orgPermission(player, org, "viewer") || !manager.isSovereignSubjectNation(org, nation)) {
            player.sendMessage(context.text("stale")); return;
        }
        MenuView menu = context.menu(player, context.text("orgmenu.subject_detail", nation));
        Runnable refresh = () -> {
            WDEorg current = manager.getOrganization(orgName);
            if (current != null && manager.isSovereignSubjectNation(current, nation)) openSovereignSubject(player, orgName, nation);
            else if (current != null) openOrganization(player, orgName);
            else openOrganizationBrowser(player, null, 0);
        };
        BooleanSupplier subjectExists = () -> orgPermission(player, org, "viewer") && manager.isSovereignSubjectNation(org, nation);
        BooleanSupplier chairman = () -> subjectExists.getAsBoolean() && orgPermission(player, org, "chairman");
        BooleanSupplier peace = () -> subjectExists.getAsBoolean() && !plugin.getWarManager().hasActiveIndependenceWar(org, nation);
        BooleanSupplier ownSubject = () -> subjectExists.getAsBoolean() && nation.equalsIgnoreCase(orgActor(player));
        boolean garrison = manager.isGarrisonSubject(org, nation);
        context.button(menu, 4, Material.PLAYER_HEAD, nation, subjectSummary(org, nation), null);
        context.button(menu, 19, Material.COMPARATOR, context.text("orgmenu.suppression_rules"), List.of(
                context.text("orgmenu.suppression_period", plugin.getOrganizationConfig().getLong("sovereignEmpire.subjectControl.intervalHours", 24)),
                context.text("orgmenu.suppression_changes", plugin.getOrganizationConfig().getInt("sovereignEmpire.subjectControl.suppressionDecrease", 10),
                        plugin.getOrganizationConfig().getInt("sovereignEmpire.subjectControl.suppressionIncrease", 10)), context.text("orgmenu.capability_hint")), null);
        context.button(menu, 20, Material.GOLD_INGOT, context.text("orgmenu.tribute"), List.of(
                context.text("orgmenu.subject_tribute", garrison ? context.text("orgmenu.exempt") : formatOrgCharge(manager.getSovereignTributeCharge())),
                context.text("orgmenu.tribute_enabled", enabledText(plugin.getOrganizationConfig().getBoolean("sovereignEmpire.tribute.enabled", true))),
                context.text("orgmenu.forced_tribute", formatOrgCharge(manager.getForcedTributeCharge(org, nation))),
                context.text("orgmenu.force_reductions", manager.getForcedLeaderChangeSuppressionReduction(), manager.getForcedTributeSuppressionReduction())), null);
        context.button(menu, 21, Material.PAPER, context.text("orgmenu.tax_caps"),
                List.of(context.text("orgmenu.tax_caps_fixed", capText(manager.getSubjectTownTaxCap(org, nation, "FIXED")))), null);
        context.button(menu, 22, Material.IRON_SWORD, context.text("orgmenu.military_rules"), List.of(context.text("orgmenu.garrison_hint"),
                context.text("orgmenu.inspection", plugin.getOrganizationConfig().getLong("sovereignEmpire.warParticipation.checkIntervalSeconds", 180),
                        plugin.getOrganizationConfig().getDouble("sovereignEmpire.warParticipation.commanderRadius", 200)), context.text("orgmenu.neutral_hint")), null);
        context.button(menu, 23, Material.GRASS_BLOCK, context.text("management.towns"), List.of(), () -> {
            WDEnation record = plugin.getNationManager().getNation(nation);
            if (record == null) { player.sendMessage(context.text("stale")); return; }
            context.managementChoices(player, context.text("management.towns"), record.getTownNames(), 0, value -> openTown.accept(player, value), refresh);
        });
        var war = plugin.getWarManager().getActiveMilitaryWars(null).stream().filter(w -> w.getReason() == WarReason.INDEPENDENCE
                && w.getDefenderNationName().equalsIgnoreCase(nation)).findFirst().orElse(null);
        List<String> warInfo = new ArrayList<>(war == null ? List.of(context.text("orgmenu.no_independence_war"))
                : List.of(context.text("orgmenu.independence_war_score",
                        decimal(war.getDefenderScore()), decimal(war.getAttackerScore()))));
        warInfo.add(context.text("orgmenu.independence_treaty_hint"));
        context.button(menu, 24, Material.IRON_BARS, context.text("orgmenu.independence_status"), warInfo, null);
        if (chairman.getAsBoolean()) {
            subjectAction(menu, 28, player, org, nation, "demoteautonomy", "orgmenu.demote",
                    () -> chairman.getAsBoolean() && peace.getAsBoolean() && manager.canDemoteSubjectAutonomy(org, nation),
                    List.of(context.text("orgmenu.demote_rules")), refresh);
            subjectAction(menu, 29, player, org, nation, "setgarrison", garrison ? "orgmenu.unset_garrison" : "orgmenu.set_garrison",
                    () -> chairman.getAsBoolean() && garrison == manager.isGarrisonSubject(org, nation),
                    List.of(context.text("orgmenu.garrison_hint")), refresh, garrison ? "disabled" : "enabled");
            boolean duty = manager.isSubjectWarParticipationRequired(org, nation);
            subjectAction(menu, 30, player, org, nation, "mobilizewar", duty ? "orgmenu.unmobilize" : "orgmenu.mobilize",
                    () -> chairman.getAsBoolean() && peace.getAsBoolean() && duty == manager.isSubjectWarParticipationRequired(org, nation)
                            && (!duty ? !manager.isNationNeutral(nation) : !manager.isGarrisonSubject(org, nation)),
                    List.of(context.text("orgmenu.mobilize_rules")), refresh, duty ? "disabled" : "enabled");
            context.button(menu, 31, peace.getAsBoolean() ? Material.PLAYER_HEAD : Material.BARRIER, context.text("orgmenu.replace_leader"),
                    List.of(context.text("orgmenu.replace_warning")), peace.getAsBoolean() ? () -> context.managementChoices(player, context.text("orgmenu.replace_leader"),
                            governance.nationResidents(nation), 0, value -> context.managementSubmit(player, () -> chairman.getAsBoolean() && peace.getAsBoolean(),
                                    context.text("orgmenu.replace_summary", nation, value), refresh, "org", "replaceleader", orgName, nation, value), refresh) : null);
            subjectAction(menu, 32, player, org, nation, "demandtribute", "orgmenu.demand_tribute",
                    () -> chairman.getAsBoolean() && peace.getAsBoolean(), List.of(context.text("orgmenu.forced_tribute", formatOrgCharge(manager.getForcedTributeCharge(org, nation)))),
                    refresh);
            subjectAction(menu, 33, player, org, nation, "grantindependence", "orgmenu.grant_independence",
                    () -> chairman.getAsBoolean() && plugin.getWarManager().hasActiveIndependenceWar(org, nation),
                    List.of(context.text("orgmenu.grant_warning")), refresh);
        }
        if (ownSubject.getAsBoolean()) {
            boolean dominion = manager.getSubjectAutonomyTier(org, nation) == SovereignSubjectState.AutonomyTier.DOMINION;
            String promotionTitle = context.text(dominion ? "orgmenu.peaceful_independence" : "orgmenu.promote");
            context.button(menu, 37, plugin.getWarApplication().canPromoteSubjectAutonomy(org, nation) && peace.getAsBoolean() ? Material.EMERALD : Material.BARRIER,
                    promotionTitle, List.of(context.text(dominion ? "orgmenu.peaceful_independence_rules" : "orgmenu.promote_rules"),
                            context.text("orgmenu.upgrade_cost", formatOrgCharge(manager.getSovereignAutonomyUpgradeCharge()))),
                    () -> context.managementSubmit(player, () -> ownSubject.getAsBoolean() && peace.getAsBoolean()
                                    && dominion == (manager.getSubjectAutonomyTier(org, nation) == SovereignSubjectState.AutonomyTier.DOMINION)
                                    && plugin.getWarApplication().canPromoteSubjectAutonomy(org, nation),
                            promotionTitle, refresh, "org", "promoteautonomy", orgName));
            context.button(menu, 38, Material.RED_BANNER, context.text("orgmenu.independence"), List.of(context.text("orgmenu.independence_warning")), () ->
                    context.managementSubmit(player, () -> ownSubject.getAsBoolean() && peace.getAsBoolean(), context.text("orgmenu.independence_warning"),
                            refresh, "org", "leave", orgName));
        }
        organizationPeaceButtons(menu, player, org);
        context.back(menu, () -> openOrganizationMembers(player, org, 0));
        player.openInventory(menu.inventory);
    }

    private String capText(double value) {
        return value == Double.MAX_VALUE ? context.text("orgmenu.unlimited") : decimal(value);
    }

    private void subjectAction(MenuView menu, int slot, Player player, WDEorg org, String nation, String action, String key,
                               BooleanSupplier allowed, List<String> lore, Runnable refresh, String... extra) {
        List<String> description = new ArrayList<>(lore);
        if (!allowed.getAsBoolean()) description.add(context.text("orgmenu.action_blocked"));
        String[] args = new String[4 + extra.length];
        args[0] = "org"; args[1] = action; args[2] = org.getOrganizationName(); args[3] = nation;
        System.arraycopy(extra, 0, args, 4, extra.length);
        context.button(menu, slot, allowed.getAsBoolean() ? Material.LEVER : Material.BARRIER, context.text(key), description,
                allowed.getAsBoolean() ? () -> context.managementSubmit(player, allowed, context.text("orgmenu.action_target", context.text(key), nation), refresh, args) : null);
    }
}
