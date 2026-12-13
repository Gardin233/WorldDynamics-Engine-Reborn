package com.thatguycy.worlddynamicsengine.manager.menu;

import com.thatguycy.worlddynamicsengine.command.MenuActionExecutor;
import com.thatguycy.worlddynamicsengine.manager.organization.WarManager;
import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.Material;

final class PeaceTreatyMenu {
    private final ManagementMenuContext context;
    private final WorldDynamicsEngine plugin;
    private final MenuActionExecutor actions;

    PeaceTreatyMenu(ManagementMenuContext context, MenuActionExecutor actions) {
        this.context = context;
        this.plugin = context.plugin();
        this.actions = actions;
    }

    void openReceived(Player player, String first, String second) {
        String actor = treatyActor(player);
        if (!plugin.orgEnabled || actor == null) {
            player.sendMessage(context.text("peace.no_authority"));
            return;
        }
        var incoming = plugin.getWarManager().getIncomingPeaceTreaties(actor).stream()
                .filter(t -> first.equalsIgnoreCase(t.proposal().getProposerNationName())
                        && (second == null || second.equalsIgnoreCase(t.organization())))
                .findFirst().orElse(null);
        if (incoming == null) player.sendMessage(context.text("stale"));
        else openReceivedTreaty(player, actor, incoming, 0);
    }

    void openPeaceTreaty(Player player, String organization) {
        String actor = treatyActor(player);
        if (actor == null || !plugin.orgEnabled) {
            player.sendMessage(context.text("peace.no_authority"));
            return;
        }
        List<WarManager.PeaceTreatyMenuTarget> targets = plugin.getWarManager().getPeaceTreatyMenuTargets(actor, plugin.getNationManager()).stream()
                .filter(t -> organization == null || t.organization().equalsIgnoreCase(organization)).toList();
        if (targets.isEmpty()) {
            if (!plugin.getWarManager().getIncomingPeaceTreaties(actor).isEmpty()) {
                openPeaceInbox(player, organization);
                return;
            }
            player.sendMessage(context.text("peace.no_war"));
            return;
        }
        openTreaty(player, new TreatyDraft(actor, organization, targets.getFirst()));
    }

    String treatyActor(Player player) {
        return actions.treatyActor(player);
    }

    private boolean treatyAuthority(Player player, TreatyDraft draft) {
        if (plugin.orgEnabled && draft.actor.equals(treatyActor(player))) return true;
        player.sendMessage(context.text("peace.no_authority"));
        player.closeInventory();
        return false;
    }

    private WarManager.PeaceTreatyMenuPreview treatyPreview(TreatyDraft draft) {
        return plugin.getWarManager().previewPeaceTreaty(
                plugin.getOrgManager().getOrganization(draft.target.organization()), draft.actor,
                draft.target.targetNation(), draft.type, new ArrayList<>(draft.clauses.values()), plugin.getNationManager());
    }

    private List<WarManager.PeaceTreatyMenuClauseOption> treatyOptions(
            TreatyDraft draft, WarManager.PeaceTreatyProposalState.ProposalType direction) {
        return plugin.getWarManager().getPeaceTreatyMenuClauseOptions(
                plugin.getOrgManager().getOrganization(draft.target.organization()), draft.actor,
                draft.target.targetNation(), direction,
                direction == draft.type ? new ArrayList<>(draft.clauses.values()) : List.of(), plugin.getNationManager());
    }

    private boolean canIncludeTreatyClause(TreatyDraft draft, WarManager.PeaceTreatyClauseState clause) {
        return plugin.getWarManager().canIncludePeaceTreatyMenuClause(
                plugin.getOrgManager().getOrganization(draft.target.organization()), draft.actor,
                draft.target.targetNation(), draft.type, new ArrayList<>(draft.clauses.values()),
                clause, plugin.getNationManager());
    }

    private void openTreaty(Player player, TreatyDraft draft) {
        if (!treatyAuthority(player, draft)) return;
        var currentTarget = plugin.getWarManager().getPeaceTreatyMenuTargets(draft.actor, plugin.getNationManager())
                .stream().filter(t -> t.equals(draft.target)).findFirst().orElse(null);
        if (currentTarget == null) {
            player.sendMessage(context.text("stale"));
            openPeaceTreaty(player, draft.organization);
            return;
        }
        // 先保留独立前置条款，再逐项移除因状态变化或分数上限失效的草稿内容。
        var selected = new ArrayList<>(plugin.getWarManager().normalizePeaceTreatyClauses(draft.actor,
                draft.target.targetNation(), draft.type, new ArrayList<>(draft.clauses.values()), plugin.getNationManager()));
        if (selected.size() != draft.clauses.size()) player.sendMessage(context.text("peace.dissolution_cancelled"));
        selected.sort(Comparator.comparing(clause ->
                clause.getType() != WarManager.PeaceTreatyClauseState.ClauseType.ALLOW_INDEPENDENCE));
        draft.clauses.clear();
        for (var clause : selected) {
            if (canIncludeTreatyClause(draft, clause)) draft.clauses.put(clause.getType(), clause);
        }
        if (draft.clauses.size() != selected.size()) player.sendMessage(context.text("stale"));
        var options = treatyOptions(draft, draft.type);
        if (options.isEmpty() && draft.clauses.isEmpty()) {
            var other = draft.type == WarManager.PeaceTreatyProposalState.ProposalType.DEMAND
                    ? WarManager.PeaceTreatyProposalState.ProposalType.SURRENDER
                    : WarManager.PeaceTreatyProposalState.ProposalType.DEMAND;
            if (!treatyOptions(draft, other).isEmpty()) {
                draft.type = other;
                options = treatyOptions(draft, other);
            }
        }
        MenuView menu = context.menu(player, context.text("peace.title"));
        WarManager.PeaceTreatyMenuPreview preview = treatyPreview(draft);
        context.button(menu, 4, Material.NETHER_STAR, context.text("peace.score", String.format(Locale.ROOT, "%.2f", preview.scoreDifference())),
                List.of(context.text("peace.cost", preview.points()), context.text("peace.target", draft.target.targetNation()),
                        context.text("peace.score_hint")), null);
        if (!treatyOptions(draft, WarManager.PeaceTreatyProposalState.ProposalType.DEMAND).isEmpty())
            context.button(menu, 12, draft.type == WarManager.PeaceTreatyProposalState.ProposalType.DEMAND ? Material.LIME_DYE : Material.GRAY_DYE,
                context.text("peace.demand"), List.of(context.text("peace.demand_hint")), () -> {
                    if (draft.type == WarManager.PeaceTreatyProposalState.ProposalType.DEMAND) return;
                    draft.type = WarManager.PeaceTreatyProposalState.ProposalType.DEMAND;
                    draft.clauses.clear();
                    openTreaty(player, draft);
                });
        if (!treatyOptions(draft, WarManager.PeaceTreatyProposalState.ProposalType.SURRENDER).isEmpty())
            context.button(menu, 14, draft.type == WarManager.PeaceTreatyProposalState.ProposalType.SURRENDER ? Material.LIME_DYE : Material.GRAY_DYE,
                context.text("peace.give"), List.of(context.text("peace.give_hint")), () -> {
                    if (draft.type == WarManager.PeaceTreatyProposalState.ProposalType.SURRENDER) return;
                    draft.type = WarManager.PeaceTreatyProposalState.ProposalType.SURRENDER;
                    draft.clauses.clear();
                    openTreaty(player, draft);
                });
        context.button(menu, 0, Material.COMPASS, context.text("peace.wars"), List.of(), () -> openTreatyWars(player, draft, 0));
        context.button(menu, 8, Material.CHEST, context.text("peace.inbox"), List.of(), () -> openPeaceInbox(player, draft.organization));
        context.button(menu, 10, Material.RED_BANNER, context.text("peace.attacker_pages"), List.of(), null);
        context.button(menu, 16, Material.BLUE_BANNER, context.text("peace.defender_pages"), List.of(), null);
        drawTreatyNations(player, menu, draft, true);
        drawTreatyNations(player, menu, draft, false);
        var types = new ArrayList<>(options.stream().map(WarManager.PeaceTreatyMenuClauseOption::type).toList());
        int pages = Math.max(1, (types.size() + 14) / 15);
        draft.clausePage = Math.max(0, Math.min(draft.clausePage, pages - 1));
        for (int i = draft.clausePage * 15; i < Math.min(types.size(), draft.clausePage * 15 + 15); i++) {
            var type = types.get(i);
            int index = i % 15;
            context.button(menu, 20 + index / 5 * 9 + index % 5,
                    draft.clauses.containsKey(type) ? Material.ENCHANTED_BOOK : Material.BOOK,
                    clauseTitle(type), List.of(context.text(draft.clauses.containsKey(type) ? "selected" : "pending"), context.text("peace.edit")),
                    () -> openTreatyClause(player, draft, type, new LinkedHashMap<>(
                            draft.clauses.containsKey(type) ? clauseParameters(draft.clauses.get(type)) : Map.of())));
        }
        if (draft.clausePage > 0) context.button(menu, 48, Material.ARROW, context.text("peace.clause_previous"), List.of(), () -> {
            draft.clausePage = Math.max(0, draft.clausePage - 1); openTreaty(player, draft);
        });
        if (draft.clausePage < pages - 1) context.button(menu, 50, Material.ARROW, context.text("peace.clause_next"), List.of(), () -> {
            draft.clausePage = Math.min(pages - 1, draft.clausePage + 1); openTreaty(player, draft);
        });
        context.button(menu, 49, Material.PAPER, context.text("page", draft.clausePage + 1, pages), List.of(context.text("peace.clause_pages")), null);
        context.button(menu, 47, Material.BARRIER, context.text("cancel"), List.of(), player::closeInventory);
        List<String> submitLore = new ArrayList<>(List.of(context.text("peace.submit_hint"), context.text("peace.cost", preview.points())));
        if (preview.error() != null) submitLore.add(plugin.formatLocaleMessage(preview.error()));
        if (preview.error() == null) context.button(menu, 51, Material.LIME_DYE, context.text("peace.agree"), submitLore, () -> {
            if (!treatyAuthority(player, draft)) return;
            var latest = treatyPreview(draft);
            if (latest.error() != null) {
                player.sendMessage(plugin.formatLocaleMessage(latest.error()));
                openTreaty(player, draft);
                return;
            }
            context.confirm(player, context.text("peace.target", draft.target.targetNation()),
                    List.of(context.text("peace.cost", latest.points()), context.text("peace.submit_hint")),
                    () -> openTreaty(player, draft), () -> submitTreaty(player, draft, latest));
        });
        player.openInventory(menu.inventory);
    }

    private void drawTreatyNations(Player player, MenuView menu, TreatyDraft draft, boolean attackers) {
        var validTargets = plugin.getWarManager().getPeaceTreatyMenuTargets(draft.actor, plugin.getNationManager());
        List<String> nations = (attackers ? draft.target.attackers() : draft.target.defenders()).stream()
                .filter(name -> validTargets.stream().anyMatch(t -> t.organization().equals(draft.target.organization())
                        && t.targetNation().equals(name) && t.attackers().equals(draft.target.attackers())
                        && t.defenders().equals(draft.target.defenders()))).toList();
        int pages = Math.max(1, (nations.size() + 5) / 6);
        int page = Math.max(0, Math.min(attackers ? draft.attackerPage : draft.defenderPage, pages - 1));
        if (attackers) draft.attackerPage = page; else draft.defenderPage = page;
        for (int i = page * 6; i < Math.min(nations.size(), page * 6 + 6); i++) {
            String name = nations.get(i);
            int index = i % 6;
            int slot = 18 + index / 2 * 9 + index % 2 + (attackers ? 0 : 7);
            context.button(menu, slot, Material.PLAYER_HEAD, context.text(attackers ? "peace.attacker" : "peace.defender", name),
                    List.of(context.text(name.equals(draft.target.targetNation()) ? "selected" : "peace.select_target")), () -> {
                        var target = plugin.getWarManager().getPeaceTreatyMenuTargets(draft.actor, plugin.getNationManager())
                                .stream().filter(t -> t.organization().equals(draft.target.organization())
                                        && t.targetNation().equals(name)
                                        && t.attackers().equals(draft.target.attackers())
                                        && t.defenders().equals(draft.target.defenders())).findFirst().orElse(null);
                        if (target == null) {
                            player.sendMessage(context.text("peace.invalid_target"));
                            return;
                        }
                        if (target.targetNation().equals(draft.target.targetNation())) return;
                        draft.target = target;
                        draft.clauses.clear();
                        openTreaty(player, draft);
                    });
            var nation = plugin.getNationManager().getTownyNation(name);
            ItemStack head = menu.inventory.getItem(slot);
            if (nation != null && nation.getKing() != null && head != null && head.getItemMeta() instanceof SkullMeta meta) {
                meta.setOwningPlayer(Bukkit.getOfflinePlayer(nation.getKing().getUUID()));
                head.setItemMeta(meta);
            }
        }
        if (page > 0) context.button(menu, attackers ? 45 : 52, Material.ARROW, context.text("previous"),
                List.of(context.text(attackers ? "peace.attacker_pages" : "peace.defender_pages"), context.text("page", page + 1, pages)), () -> {
                    if (attackers) draft.attackerPage = Math.max(0, page - 1);
                    else draft.defenderPage = Math.max(0, page - 1);
                    openTreaty(player, draft);
                });
        if (page < pages - 1) context.button(menu, attackers ? 46 : 53, Material.ARROW, context.text("next"), List.of(), () -> {
            if (attackers) draft.attackerPage = Math.min(pages - 1, page + 1);
            else draft.defenderPage = Math.min(pages - 1, page + 1);
            openTreaty(player, draft);
        });
    }

    private void openTreatyWars(Player player, TreatyDraft draft, int page) {
        if (!treatyAuthority(player, draft)) return;
        var targets = plugin.getWarManager().getPeaceTreatyMenuTargets(draft.actor, plugin.getNationManager()).stream()
                .filter(t -> draft.organization == null || draft.organization.equalsIgnoreCase(t.organization())).toList();
        MenuView menu = context.menu(player, context.text("peace.wars"));
        int start = context.paginate(menu, targets.size(), page, p -> openTreatyWars(player, draft, p));
        for (int i = start; i < Math.min(start + 45, targets.size()); i++) {
            var target = targets.get(i);
            context.button(menu, i - start, Material.MAP, target.targetNation(), List.of(target.organization()), () -> {
                draft.target = target; draft.clauses.clear();
                draft.attackerPage = 0; draft.defenderPage = 0;
                openTreaty(player, draft);
            });
        }
        context.back(menu, () -> openTreaty(player, draft));
        player.openInventory(menu.inventory);
    }

    private String clauseTitle(WarManager.PeaceTreatyClauseState.ClauseType type) {
        return context.text("peace.clauses." + type.name().toLowerCase(Locale.ROOT));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> clauseParameters(WarManager.PeaceTreatyClauseState clause) {
        return new LinkedHashMap<>((Map<String, Object>) clause.toMap().get("parameters"));
    }

    private void openTreatyClause(Player player, TreatyDraft draft, WarManager.PeaceTreatyClauseState.ClauseType type,
                                  Map<String, Object> params) {
        if (!treatyAuthority(player, draft)) return;
        var option = treatyOptions(draft, draft.type).stream().filter(entry -> entry.type() == type).findFirst().orElse(null);
        if (option == null) {
            openTreaty(player, draft);
            return;
        }
        MenuView menu = context.menu(player, clauseTitle(type));
        context.button(menu, 4, Material.WRITTEN_BOOK, clauseTitle(type), List.of(context.text("peace.effects." + type.name().toLowerCase(Locale.ROOT))), null);
        if (type == WarManager.PeaceTreatyClauseState.ClauseType.REPARATIONS) {
            int max = option.maxPercent();
            int percent = Math.max(1, Math.min(max, new WarManager.PeaceTreatyClauseState(type, params).getInt("percent")));
            params.put("percent", percent);
            context.button(menu, 22, Material.GOLD_INGOT, context.text("peace.percent", percent), List.of(), null);
            if (percent > 1) context.button(menu, 20, Material.RED_DYE, context.text("peace.minus"), List.of(), () -> {
                params.put("percent", Math.max(1, percent - 1)); openTreatyClause(player, draft, type, params);
            });
            if (percent < max) context.button(menu, 24, Material.LIME_DYE, context.text("peace.plus"), List.of(), () -> {
                params.put("percent", Math.min(max, percent + 1)); openTreatyClause(player, draft, type, params);
            });
        } else if (type == WarManager.PeaceTreatyClauseState.ClauseType.TRIBUTE) {
            params.putIfAbsent("amount", "1");
            context.button(menu, 22, Material.GOLD_INGOT,
                    context.text("peace.tribute_amount", params.get("amount")), List.of(), () ->
                            context.managementInput(player, () -> openTreatyClause(player, draft, type, params), raw -> {
                                BigDecimal amount;
                                try {
                                    amount = new BigDecimal(raw);
                                } catch (NumberFormatException ex) {
                                    return false;
                                }
                                if (amount.signum() <= 0 || amount.scale() > 8
                                        || amount.compareTo(new BigDecimal("1000000000000")) > 0) {
                                    return false;
                                }
                                Map<String, Object> candidateParams = new LinkedHashMap<>(params);
                                candidateParams.put("amount", amount.toPlainString());
                                if (!canIncludeTreatyClause(draft,
                                        new WarManager.PeaceTreatyClauseState(type, candidateParams))) {
                                    return false;
                                }
                                params.put("amount", amount.toPlainString());
                                openTreatyClause(player, draft, type, params);
                                return true;
                            }, "peace.input_tribute_amount", "peace.invalid_tribute_amount"));
        } else if (type == WarManager.PeaceTreatyClauseState.ClauseType.TRANSFER_TOWN) {
            if (!option.towns().contains(params.get("town"))) params.remove("town");
            if (!option.destinations().contains(params.get("destinationNation"))) params.remove("destinationNation");
            context.button(menu, 20, Material.GRASS_BLOCK, context.text("peace.town", params.getOrDefault("town", "-")), List.of(), () ->
                    chooseTreatyValue(player, draft, type, params, "town", 0));
            context.button(menu, 24, Material.PLAYER_HEAD, context.text("peace.destination", params.getOrDefault("destinationNation", "-")), List.of(), () ->
                    chooseTreatyValue(player, draft, type, params, "destinationNation", 0));
        } else if (type == WarManager.PeaceTreatyClauseState.ClauseType.LIBERATE_SUBJECT) {
            if (!option.subjects().contains(params.get("subjectNation"))) params.remove("subjectNation");
            context.button(menu, 22, Material.IRON_BARS, context.text("peace.subject", params.getOrDefault("subjectNation", "-")), List.of(), () ->
                    chooseTreatyValue(player, draft, type, params, "subjectNation", 0));
        } else if (type == WarManager.PeaceTreatyClauseState.ClauseType.FORCE_DEMOCRATIZATION) {
            if (!option.subjects().contains(params.get("president"))) params.remove("president");
            context.button(menu, 22, Material.PLAYER_HEAD, context.text("peace.president", params.getOrDefault("president", "-")), List.of(), () ->
                    chooseTreatyValue(player, draft, type, params, "president", 0));
        } else if (type == WarManager.PeaceTreatyClauseState.ClauseType.DISSOLVE_THREAT_ORGANIZATION) {
            if (!option.subjects().contains(params.get("organization"))) params.remove("organization");
            context.button(menu, 22, Material.BARRIER, context.text("peace.organization", params.getOrDefault("organization", "-")), List.of(), () ->
                    chooseTreatyValue(player, draft, type, params, "organization", 0));
        }
        if (canIncludeTreatyClause(draft, new WarManager.PeaceTreatyClauseState(type, params)))
            context.button(menu, 30, Material.LIME_DYE, context.text("peace.include"), List.of(), () -> {
            if (!treatyAuthority(player, draft)) return;
            if ((type == WarManager.PeaceTreatyClauseState.ClauseType.TRANSFER_TOWN
                    && (!params.containsKey("town") || !params.containsKey("destinationNation")))
                    || (type == WarManager.PeaceTreatyClauseState.ClauseType.LIBERATE_SUBJECT && !params.containsKey("subjectNation"))) {
                player.sendMessage(context.text("peace.incomplete")); return;
            }
            if ((type == WarManager.PeaceTreatyClauseState.ClauseType.FORCE_DEMOCRATIZATION
                    && !params.containsKey("president"))
                    || (type == WarManager.PeaceTreatyClauseState.ClauseType.DISSOLVE_THREAT_ORGANIZATION
                    && !params.containsKey("organization"))
                    || (type == WarManager.PeaceTreatyClauseState.ClauseType.TRIBUTE
                    && !params.containsKey("amount"))) {
                player.sendMessage(context.text("peace.incomplete")); return;
            }
            var clause = new WarManager.PeaceTreatyClauseState(type, params);
            if (!canIncludeTreatyClause(draft, clause)) {
                openTreatyClause(player, draft, type, params); return;
            }
            draft.clauses.put(type, clause); openTreaty(player, draft);
        });
        if (draft.clauses.containsKey(type)) context.button(menu, 32, Material.RED_DYE, context.text("peace.remove"), List.of(), () -> {
            draft.clauses.remove(type); openTreaty(player, draft);
        });
        context.back(menu, () -> openTreaty(player, draft));
        player.openInventory(menu.inventory);
    }

    private void chooseTreatyValue(Player player, TreatyDraft draft, WarManager.PeaceTreatyClauseState.ClauseType type,
                                   Map<String, Object> params, String key, int page) {
        if (!treatyAuthority(player, draft)) return;
        var option = treatyOptions(draft, draft.type).stream().filter(entry -> entry.type() == type).findFirst().orElse(null);
        if (option == null) {
            openTreaty(player, draft);
            return;
        }
        List<String> currentChoices = switch (key) {
            case "town" -> option.towns();
            case "destinationNation" -> option.destinations();
            case "subjectNation" -> option.subjects();
            case "president", "organization" -> option.subjects();
            default -> List.of();
        };
        MenuView menu = context.menu(player, clauseTitle(type));
        int start = context.paginate(menu, currentChoices.size(), page, p -> chooseTreatyValue(player, draft, type, params, key, p));
        for (int i = start; i < Math.min(start + 45, currentChoices.size()); i++) {
            String value = currentChoices.get(i);
            context.button(menu, i - start, Material.PAPER, value, List.of(), () -> {
                params.put(key, value); openTreatyClause(player, draft, type, params);
            });
        }
        context.back(menu, () -> openTreatyClause(player, draft, type, params));
        player.openInventory(menu.inventory);
    }

    private void submitTreaty(Player player, TreatyDraft draft, WarManager.PeaceTreatyMenuPreview quote) {
        if (!treatyAuthority(player, draft)) return;
        var latest = treatyPreview(draft);
        if (!latest.equals(quote)) {
            player.sendMessage(context.text("stale")); openTreaty(player, draft); return;
        }
        var result = actions.propose(player, draft.target.organization(), draft.actor,
                draft.target.targetNation(), draft.type, new ArrayList<>(draft.clauses.values()));
        if (!result.isSuccess()) {
            player.sendMessage(plugin.formatLocaleMessage(result.getMessageKey()));
            openTreaty(player, draft); return;
        }
        player.closeInventory();
        context.success(player);
        player.sendMessage(context.text(result.getStatus() == WarManager.PeaceTreatyProposalResult.Status.FORCED_ACCEPTED
                ? "peace.forced" : "peace.submitted"));
        var targetNation = plugin.getNationManager().getTownyNation(draft.target.targetNation());
        if (result.getStatus() != WarManager.PeaceTreatyProposalResult.Status.FORCED_ACCEPTED
                && targetNation != null && targetNation.getKing() != null) {
            Player king = Bukkit.getPlayer(targetNation.getKing().getUUID());
            if (king != null) king.sendMessage(context.text("peace.received", draft.actor, draft.target.organization(), draft.actor));
        }
    }

    void openPeaceInbox(Player player, String organization) {
        String actor = treatyActor(player);
        if (actor == null || !plugin.orgEnabled) {
            player.sendMessage(context.text("peace.no_authority"));
            return;
        }
        openPeaceInboxPage(player, actor, organization, 0);
    }

    private void openPeaceInboxPage(Player player, String actor, String organization, int page) {
        if (!actor.equals(treatyActor(player)) || !plugin.orgEnabled) {
            player.sendMessage(context.text("peace.no_authority")); player.closeInventory(); return;
        }
        var incoming = plugin.getWarManager().getIncomingPeaceTreaties(actor).stream()
                .filter(t -> organization == null || organization.equalsIgnoreCase(t.organization())).toList();
        MenuView menu = context.menu(player, context.text("peace.inbox"));
        int start = context.paginate(menu, incoming.size(), page, p -> openPeaceInboxPage(player, actor, organization, p));
        for (int i = start; i < Math.min(start + 45, incoming.size()); i++) {
            var treaty = incoming.get(i);
            context.button(menu, i - start, Material.WRITTEN_BOOK, treaty.proposal().getProposerNationName(),
                    List.of(context.text("peace.cost", treaty.proposal().getTotalPoints())), () -> openReceivedTreaty(player, actor, treaty, 0));
        }
        context.back(menu, () -> context.openHome(player));
        player.openInventory(menu.inventory);
    }

    private void openReceivedTreaty(Player player, String actor, WarManager.PeaceTreatyMenuIncoming incoming, int requestedPage) {
        if (!actor.equals(treatyActor(player)) || !plugin.orgEnabled) {
            player.sendMessage(context.text("peace.no_authority")); player.closeInventory(); return;
        }
        var proposal = incoming.proposal();
        MenuView menu = context.menu(player, context.text("peace.inbox"));
        context.button(menu, 4, Material.NETHER_STAR, context.text("peace.cost", proposal.getTotalPoints()),
                List.of(context.text("peace.target", proposal.getProposerNationName()), context.text("peace.readonly")), null);
        context.button(menu, 13, Material.PAPER, context.text(proposal.getProposalType() == WarManager.PeaceTreatyProposalState.ProposalType.DEMAND
                ? "peace.incoming_demand" : "peace.incoming_give"), List.of(), null);
        var clauses = proposal.getClauses();
        int pages = Math.max(1, (clauses.size() + 14) / 15);
        int page = Math.max(0, Math.min(requestedPage, pages - 1));
        for (int i = page * 15; i < Math.min(clauses.size(), page * 15 + 15); i++) {
            var clause = clauses.get(i);
            int index = i % 15;
            List<String> lore = new ArrayList<>(List.of(context.text("peace.effects." + clause.getType().name().toLowerCase(Locale.ROOT))));
            if (clause.getType() == WarManager.PeaceTreatyClauseState.ClauseType.REPARATIONS) lore.add(context.text("peace.percent", clause.getInt("percent")));
            if (!clause.getString("town").isBlank()) lore.add(context.text("peace.town", clause.getString("town")));
            if (!clause.getString("destinationNation").isBlank()) lore.add(context.text("peace.destination", clause.getString("destinationNation")));
            if (!clause.getString("subjectNation").isBlank()) lore.add(context.text("peace.subject", clause.getString("subjectNation")));
            if (!clause.getString("president").isBlank()) lore.add(context.text("peace.president", clause.getString("president")));
            if (!clause.getString("organization").isBlank()) lore.add(context.text("peace.organization", clause.getString("organization")));
            context.button(menu, 20 + index / 5 * 9 + index % 5, Material.ENCHANTED_BOOK, clauseTitle(clause.getType()), lore, null);
        }
        if (page > 0) context.button(menu, 45, Material.ARROW, context.text("previous"), List.of(), () -> openReceivedTreaty(player, actor, incoming, page - 1));
        if (page < pages - 1) context.button(menu, 53, Material.ARROW, context.text("next"), List.of(), () -> openReceivedTreaty(player, actor, incoming, page + 1));
        context.button(menu, 49, Material.PAPER, context.text("page", page + 1, pages), List.of(), null);
        context.button(menu, 47, Material.RED_DYE, context.text("peace.reject"), List.of(), () -> reviewReceivedTreaty(player, actor, incoming, false));
        context.button(menu, 51, Material.LIME_DYE, context.text("peace.agree"), List.of(), () ->
                context.confirm(player, context.text("peace.agree"), List.of(context.text("peace.review_warning")),
                        () -> openReceivedTreaty(player, actor, incoming, page), () -> reviewReceivedTreaty(player, actor, incoming, true)));
        context.button(menu, 0, Material.ARROW, context.text("back"), List.of(), () -> openPeaceInbox(player, incoming.organization()));
        player.openInventory(menu.inventory);
    }

    private void reviewReceivedTreaty(Player player, String actor, WarManager.PeaceTreatyMenuIncoming incoming, boolean accept) {
        if (!actor.equals(treatyActor(player)) || !plugin.orgEnabled) {
            player.sendMessage(context.text("peace.no_authority")); player.closeInventory(); return;
        }
        // 不得使用旧物品栏中的确认状态接受替换提案。
        boolean current = plugin.getWarManager().getIncomingPeaceTreaties(actor).stream()
                .anyMatch(t -> t.organization().equals(incoming.organization())
                        && t.proposal().getWarKey().equals(incoming.proposal().getWarKey())
                        && t.proposal().toMap().equals(incoming.proposal().toMap()));
        if (!current) {
            player.sendMessage(context.text("stale")); openPeaceInbox(player, incoming.organization()); return;
        }
        var result = actions.review(player, actor, incoming, accept);
        if (result.getStatus() == WarManager.PeaceTreatyReviewResult.Status.INVALID) {
            player.sendMessage(plugin.formatLocaleMessage(result.getMessageKey()));
        } else {
            player.sendMessage(plugin.formatLocaleMessage(accept ? "org_peace_treaty_accepted" : "org_peace_treaty_rejected",
                    incoming.proposal().getProposerNationName()));
            context.success(player);
        }
        openPeaceInbox(player, incoming.organization());
    }

    /**
     * 保存单个玩家尚未提交的和约草稿，包括对象、方向、条款及独立分页状态。
     */
    private static final class TreatyDraft {
        private final String actor;
        private final String organization;
        private WarManager.PeaceTreatyMenuTarget target;
        private WarManager.PeaceTreatyProposalState.ProposalType type = WarManager.PeaceTreatyProposalState.ProposalType.DEMAND;
        private final Map<WarManager.PeaceTreatyClauseState.ClauseType, WarManager.PeaceTreatyClauseState> clauses = new LinkedHashMap<>();
        private int attackerPage;
        private int defenderPage;
        private int clausePage;

        private TreatyDraft(String actor, String organization, WarManager.PeaceTreatyMenuTarget target) {
            this.actor = actor; this.organization = organization; this.target = target;
        }
    }
}
