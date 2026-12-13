package com.thatguycy.worlddynamicsengine.command.ideology;

import com.palmergames.bukkit.towny.object.Government;
import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Resident;
import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.TownyUniverse;
import com.thatguycy.worlddynamicsengine.manager.economy.EconomyBridge;
import com.thatguycy.worlddynamicsengine.manager.economy.GovernmentTreasury;
import com.thatguycy.worlddynamicsengine.manager.governance.NationManager;
import com.thatguycy.worlddynamicsengine.manager.governance.ResidentManager;
import com.thatguycy.worlddynamicsengine.manager.governance.TownManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.governance.IdeologyTreasuryManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.governance.IdeologyChurchManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.governance.GoldenBullManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.governance.IdeologyActionManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.ritual.IdeologyRitualManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.religion.ReligionManager;
import com.thatguycy.worlddynamicsengine.model.BannerDesign;
import com.thatguycy.worlddynamicsengine.model.IdeologyCouncilProposal;
import com.thatguycy.worlddynamicsengine.model.IdeologyRitualDefinition;
import com.thatguycy.worlddynamicsengine.model.WDEnation;
import com.thatguycy.worlddynamicsengine.model.WDEChurch;
import com.thatguycy.worlddynamicsengine.model.WDEreligion;
import com.thatguycy.worlddynamicsengine.model.WDEresident;
import com.thatguycy.worlddynamicsengine.model.WDEtown;
import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import com.thatguycy.worlddynamicsengine.util.TextColors;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/**
 * 处理 /wde ideology 指令，校验唯一信仰归属、领袖资格、改信费用和修改冷却。
 */
public class ReligionCommand implements CommandExecutor {
    private final NationManager nationManager;
    private final TownManager townManager;
    private final ResidentManager residentManager;
    private final ReligionManager religionManager;
    private final EconomyBridge economyBridge;
    private final IdeologyChurchManager churchManager;
    private final IdeologyRitualManager ritualManager;

    public ReligionCommand(NationManager nationManager, TownManager townManager, ResidentManager residentManager,
            ReligionManager religionManager, EconomyBridge economyBridge, IdeologyChurchManager churchManager,
            IdeologyRitualManager ritualManager) {
        this.nationManager = nationManager;
        this.townManager = townManager;
        this.residentManager = residentManager;
        this.religionManager = religionManager;
        this.economyBridge = economyBridge;
        this.churchManager = churchManager;
        this.ritualManager = ritualManager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        WorldDynamicsEngine plugin = WorldDynamicsEngine.getInstance();
        if (!plugin.religionEnabled) {
            sender.sendMessage(TextColors.RED + msg("religion_disabled"));
            return true;
        }

        if (sender instanceof Player player && (args.length < 2 || args[1].equalsIgnoreCase("menu"))) {
            plugin.getPlayerMenuManager().openIdeology(player);
            return true;
        }
        if (args.length < 2) {
            sender.sendMessage(TextColors.RED + msg("religion_usage_root"));
            return true;
        }

        String subcommand = args[1].toLowerCase(Locale.ROOT);
        return switch (subcommand) {
            case "create" -> handleCreate(sender, args, plugin);
            case "info" -> handleInfo(sender, args);
            case "list" -> handleList(sender);
            case "setplayer" -> handleSetPlayerReligion(sender, args, plugin);
            case "setnation" -> handleSetNationReligion(sender, args);
            case "settown" -> handleSetTownReligion(sender, args);
            case "action" -> handleCultureAction(sender, args, plugin);
            case "abdicate" -> handleAbdicate(sender, args);
            case "excommunicate" -> handleExcommunicate(sender, args);
            case "setmemes" -> handleSetMemes(sender, args);
            case "donate" -> handleDonate(sender, args, plugin);
            case "settithe" -> handleSetTithe(sender, args, plugin);
            case "governance" -> handleGovernance(sender, args);
            case "cardinal" -> handleCardinal(sender, args);
            case "bull" -> handleGoldenBull(sender, args, plugin);
            case "vote" -> handleElectionVote(sender, args);
            case "church" -> handleChurch(sender, args);
            case "council" -> handleCouncil(sender, args);
            case "banner" -> handleIdeologyBanner(sender, args);
            case "ritual" -> handleRitual(sender, args);
            case "split" -> handleSplit(sender, args);
            case "treasury" -> {
                if (args.length != 3) {
                    sender.sendMessage(TextColors.RED + msg("religion_usage_treasury"));
                } else if (religionManager.getReligion(args[2]) == null) {
                    sender.sendMessage(TextColors.RED + msg("religion_not_found"));
                } else if (sender instanceof Player player) {
                    WDEreligion ideology = religionManager.getReligion(args[2]);
                    if (ideology.getGovernanceMode() == WDEreligion.GovernanceMode.SYNODAL) {
                        sender.sendMessage(TextColors.YELLOW + msg("religion_treasury_synodal_use_church"));
                    } else {
                        plugin.getPlayerMenuManager().openIdeologyTreasury(player, args[2]);
                    }
                } else {
                    handleInfo(sender, args);
                }
                yield true;
            }
            case "withdraw" -> {
                sender.sendMessage(TextColors.RED + msg("religion_treasury_withdraw_forbidden"));
                yield true;
            }
            default -> {
                sender.sendMessage(TextColors.RED + msg("religion_usage_root"));
                yield true;
            }
        };
    }

    private boolean handleDonate(CommandSender sender, String[] args, WorldDynamicsEngine plugin) {
        Player player = requirePlayer(sender);
        if (player == null) return true;
        if (args.length != 4) {
            sender.sendMessage(TextColors.RED + msg("religion_usage_donate"));
            return true;
        }
        WDEreligion targetIdeology = religionManager.getReligion(args[2]);
        if (targetIdeology != null && targetIdeology.getGovernanceMode() == WDEreligion.GovernanceMode.SYNODAL) {
            sender.sendMessage(TextColors.RED + msg("religion_treasury_synodal_use_church"));
            return true;
        }
        BigDecimal amount;
        try {
            amount = new BigDecimal(args[3]);
        } catch (NumberFormatException ex) {
            sender.sendMessage(TextColors.RED + msg("religion_treasury_invalid_amount"));
            return true;
        }
        IdeologyTreasuryManager.DonationResult result = plugin.getIdeologyTreasuryManager().donate(player, args[2], amount);
        if (result.status() == IdeologyTreasuryManager.DonationStatus.SUCCESS) {
            sender.sendMessage(TextColors.GREEN + msg("religion_donation_success", args[2], economyBridge.format(amount)));
            player.playSound(player.getLocation(), org.bukkit.Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 1.3f);
        } else {
            String key = switch (result.status()) {
                case INVALID_AMOUNT -> "religion_treasury_invalid_amount";
                case NOT_FOUND -> "religion_not_found";
                case UNAVAILABLE -> "religion_treasury_unavailable";
                case INSUFFICIENT_FUNDS -> "religion_donation_insufficient";
                default -> "religion_treasury_storage_error";
            };
            sender.sendMessage(TextColors.RED + msg(key));
        }
        return true;
    }

    private boolean handleSetTithe(CommandSender sender, String[] args, WorldDynamicsEngine plugin) {
        Player player = requirePlayer(sender);
        if (player == null) return true;
        if (args.length != 5) {
            sender.sendMessage(TextColors.RED + msg("religion_usage_settithe"));
            return true;
        }
        WDEreligion religion = religionManager.getReligion(args[2]);
        if (religion == null) {
            sender.sendMessage(TextColors.RED + msg("religion_not_found"));
            return true;
        }
        if (religion.getGovernanceMode() == WDEreligion.GovernanceMode.SYNODAL) {
            sender.sendMessage(TextColors.RED + msg("religion_synodal_use_council"));
            return true;
        }
        if (!isPontiff(player, religion)) {
            sender.sendMessage(TextColors.RED + msg("religion_only_pontiff"));
            return true;
        }
        try {
            WDEreligion.TitheType type = WDEreligion.TitheType.valueOf(args[3].toUpperCase(Locale.ROOT));
            BigDecimal amount = new BigDecimal(args[4]);
            if (!religionManager.configureTithe(religion.getReligionName(), player.getUniqueId(), type, amount)) {
                sender.sendMessage(TextColors.RED + msg("religion_only_pontiff"));
                return true;
            }
            sender.sendMessage(TextColors.GREEN + msg("religion_tithe_updated", religion.getReligionName(),
                    msg("religion_tithe_type_" + type.name().toLowerCase(Locale.ROOT)),
                    economyBridge.format(amount)));
        } catch (IllegalArgumentException ex) {
            sender.sendMessage(TextColors.RED + msg("religion_tithe_invalid"));
        } catch (IllegalStateException ex) {
            sender.sendMessage(TextColors.RED + msg("religion_treasury_storage_error"));
            plugin.getLogger().severe("Failed to save ideology tithe: " + ex.getMessage());
        }
        return true;
    }

    private boolean handleGovernance(CommandSender sender, String[] args) {
        Player player = requirePlayer(sender);
        if (player == null) return true;
        if (args.length != 4) {
            sender.sendMessage(TextColors.RED + msg("religion_usage_governance"));
            return true;
        }
        WDEreligion.GovernanceMode mode;
        try {
            mode = WDEreligion.GovernanceMode.valueOf(args[3].toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            sender.sendMessage(TextColors.RED + msg("religion_governance_invalid"));
            return true;
        }
        try {
            if (mode == WDEreligion.GovernanceMode.SYNODAL) {
                churchManager.enterSynodal(args[2], player.getUniqueId(), player.getName());
            } else {
                religionManager.changeGovernanceMode(args[2], player.getUniqueId(), mode);
            }
            sender.sendMessage(TextColors.GREEN + msg("religion_governance_changed", args[2],
                    msg("religion_governance_" + mode.name().toLowerCase(Locale.ROOT))));
        } catch (UnsupportedOperationException ex) {
            sender.sendMessage(TextColors.RED + msg("religion_governance_synodal_unavailable"));
        } catch (IllegalArgumentException ex) {
            String key = ex.getMessage() != null && ex.getMessage().contains("leader")
                    ? "religion_only_pontiff" : "religion_governance_rejected";
            sender.sendMessage(TextColors.RED + msg(key));
        } catch (RuntimeException ex) {
            sender.sendMessage(TextColors.RED + msg("religion_treasury_storage_error"));
            WorldDynamicsEngine.getInstance().getLogger().severe("Failed to change ideology governance: " + ex.getMessage());
        }
        return true;
    }

    private boolean handleCardinal(CommandSender sender, String[] args) {
        Player player = requirePlayer(sender);
        if (player == null) return true;
        if (args.length != 5) {
            sender.sendMessage(TextColors.RED + msg("religion_usage_cardinal"));
            return true;
        }
        boolean appoint;
        if ("appoint".equalsIgnoreCase(args[3]) || "任命".equals(args[3])) appoint = true;
        else if ("revoke".equalsIgnoreCase(args[3]) || "撤销".equals(args[3])) appoint = false;
        else {
            sender.sendMessage(TextColors.RED + msg("religion_usage_cardinal"));
            return true;
        }
        Resident target = resolveResident(args[4]);
        if (target == null) {
            sender.sendMessage(TextColors.RED + msg("player_not_found"));
            return true;
        }
        try {
            religionManager.changeCardinal(args[2], player.getUniqueId(), target.getUUID(), target.getName(), appoint);
            sender.sendMessage(TextColors.GREEN + msg(appoint ? "religion_cardinal_appointed" : "religion_cardinal_revoked",
                    target.getName(), args[2]));
        } catch (IllegalArgumentException ex) {
            String detail = ex.getMessage() == null ? "" : ex.getMessage();
            String key = detail.contains("treasury") ? "religion_cardinal_insufficient_treasury"
                    : detail.contains("leader") ? "religion_only_pontiff"
                    : detail.contains("mode") ? "religion_cardinal_requires_mode"
                    : detail.contains("seat") ? "religion_cardinal_seats_full"
                    : detail.contains("eligible") ? "religion_cardinal_ineligible"
                    : detail.contains("already a cardinal") ? "religion_cardinal_already"
                    : detail.contains("not a cardinal") ? "religion_cardinal_missing"
                    : "religion_cardinal_rejected";
            sender.sendMessage(TextColors.RED + msg(key));
        } catch (RuntimeException ex) {
            sender.sendMessage(TextColors.RED + msg("religion_treasury_storage_error"));
            WorldDynamicsEngine.getInstance().getLogger().severe("Failed to update ideology cardinal: " + ex.getMessage());
        }
        return true;
    }

    private boolean handleGoldenBull(CommandSender sender, String[] args, WorldDynamicsEngine plugin) {
        if (args.length != 3 && args.length != 4) {
            sender.sendMessage(TextColors.RED + msg("religion_usage_bull"));
            return true;
        }
        WDEreligion ideology = religionManager.getReligion(args[2]);
        if (ideology == null) {
            sender.sendMessage(TextColors.RED + msg("religion_not_found"));
            return true;
        }
        if (args.length == 3) {
            sender.sendMessage(TextColors.GOLD + msg("religion_bull_status_header", ideology.getReligionName()));
            for (GoldenBullManager.GoldenBullDefinition definition
                    : plugin.getGoldenBullManager().getDefinitions()) {
                boolean issued = ideology.hasGoldenBull(definition.id());
                boolean activated = issued && definition.enabled()
                        && (definition.effectType() != GoldenBullManager.EffectType.HOLY_WAR_STRENGTH
                        || ideology.isGoldenBullActivated(definition.id()));
                sender.sendMessage(TextColors.YELLOW + msg("religion_bull_status_entry",
                        msg(definition.nameKey()),
                        msg(!definition.enabled() ? "religion_bull_disabled"
                                : issued ? "religion_bull_issued" : "religion_bull_not_issued"),
                        msg(activated ? "religion_bull_activated_status" : "religion_bull_not_activated")));
                sender.sendMessage(TextColors.GRAY + msg(definition.descriptionKey()));
            }
            return true;
        }

        Player player = requirePlayer(sender);
        if (player == null) return true;
        String bullId = args[3].toLowerCase(Locale.ROOT);
        var result = plugin.getGoldenBullManager().issue(player, ideology.getReligionName(), bullId);
        String key = switch (result.status()) {
            case SUCCESS -> "religion_bull_issue_success";
            case NOT_FOUND -> "religion_not_found";
            case NOT_LEADER -> "religion_only_pontiff";
            case SYNODAL -> "religion_bull_synodal";
            case INVALID_BULL -> "religion_bull_invalid";
            case DISABLED -> "religion_bull_disabled";
            case PERIOD_LOCKED -> result.remainingDays() > 0
                    ? "religion_bull_period_locked" : "religion_bull_cardinal_term_locked";
            case TREASURY_DISABLED -> "religion_treasury_unavailable";
            case INSUFFICIENT_TREASURY -> "religion_bull_insufficient_treasury";
            case STORAGE_ERROR -> "religion_treasury_storage_error";
        };
        if (result.status() == GoldenBullManager.IssueStatus.SUCCESS) {
            sender.sendMessage(TextColors.GREEN + msg(key, msg(definitionNameKey(bullId, plugin)),
                    economyBridge.format(result.balance())));
        } else if (result.status() == GoldenBullManager.IssueStatus.PERIOD_LOCKED
                && result.remainingDays() > 0) {
            sender.sendMessage(TextColors.RED + msg(key, result.remainingDays()));
        } else if (result.status() == GoldenBullManager.IssueStatus.INSUFFICIENT_TREASURY) {
            sender.sendMessage(TextColors.RED + msg(key, economyBridge.format(
                    new BigDecimal(plugin.getIdeologyConfig().getString(
                            "economy.governance.goldenBullCost", "250.00")))));
        } else {
            sender.sendMessage(TextColors.RED + msg(key));
        }
        return true;
    }

    private String definitionNameKey(String bullId, WorldDynamicsEngine plugin) {
        GoldenBullManager.GoldenBullDefinition definition = plugin.getGoldenBullManager().getDefinition(bullId);
        return definition == null ? "golden_bull_name_" + bullId : definition.nameKey();
    }

    private boolean handleElectionVote(CommandSender sender, String[] args) {
        Player player = requirePlayer(sender);
        if (player == null) return true;
        if (args.length != 4) {
            sender.sendMessage(TextColors.RED + msg("religion_usage_vote"));
            return true;
        }
        String candidate = args[3];
        if (!"abstain".equalsIgnoreCase(candidate) && !"弃权".equals(candidate)) {
            Resident resident = resolveResident(candidate);
            if (resident == null) {
                sender.sendMessage(TextColors.RED + msg("player_not_found"));
                return true;
            }
            candidate = resident.getUUID().toString();
        } else {
            candidate = "ABSTAIN";
        }
        try {
            religionManager.castElectionVote(args[2], player.getUniqueId(), candidate);
            sender.sendMessage(TextColors.GREEN + msg("religion_vote_recorded"));
        } catch (IllegalArgumentException ex) {
            String detail = ex.getMessage() == null ? "" : ex.getMessage();
            String key = detail.contains("one sealed") ? "religion_vote_already_cast"
                    : detail.contains("cardinals") ? "religion_vote_cardinal_only"
                    : detail.contains("candidate") ? "religion_vote_candidate_invalid"
                    : "religion_vote_unavailable";
            sender.sendMessage(TextColors.RED + msg(key));
        } catch (RuntimeException ex) {
            sender.sendMessage(TextColors.RED + msg("religion_treasury_storage_error"));
            WorldDynamicsEngine.getInstance().getLogger().severe("Failed to save ideology election vote: " + ex.getMessage());
        }
        return true;
    }

    private boolean handleChurch(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(TextColors.RED + msg("religion_usage_church"));
            return true;
        }
        String action = args[2].toLowerCase(Locale.ROOT);
        if ("list".equals(action)) {
            if (args.length != 4) {
                sender.sendMessage(TextColors.RED + msg("religion_usage_church"));
                return true;
            }
            WDEreligion ideology = religionManager.getReligion(args[3]);
            if (ideology == null) {
                sender.sendMessage(TextColors.RED + msg("religion_not_found"));
                return true;
            }
            List<WDEChurch> churches = churchManager.getChurches(ideology.getReligionName()).stream()
                    .filter(WDEChurch::isActive).toList();
            sender.sendMessage(TextColors.GOLD + msg("church_list_header", ideology.getReligionName(), churches.size()));
for (WDEChurch church : churches) {
                sender.sendMessage(TextColors.YELLOW + church.getChurchName() + TextColors.GRAY
                        + " [" + church.getChurchUuid() + "] " + msg("church_list_head", church.getHeadName())
                        + " " + msg("church_list_members", church.getMembers().size())
                        + (church.isSanctioned(System.currentTimeMillis()) ? " " + msg("church_sanctioned") : ""));
            }
            return true;
        }
        if ("banner".equals(action)) {
            return handleChurchBanner(sender, args);
        }

        Player player = requirePlayer(sender);
        if (player == null) return true;
        try {
            switch (action) {
                case "create" -> {
                    if (args.length != 5) throw new IllegalArgumentException("usage");
                    churchManager.createChurch(player, args[3], args[4]);
                    sender.sendMessage(TextColors.GREEN + msg("church_created", args[4]));
                }
                case "join" -> {
                    if (args.length != 5) throw new IllegalArgumentException("usage");
                    churchManager.joinChurch(player, args[3], args[4]);
                    sender.sendMessage(TextColors.GREEN + msg("church_joined", args[4]));
                }
                case "leave" -> {
                    if (args.length != 4) throw new IllegalArgumentException("usage");
                    churchManager.leaveChurch(player, args[3]);
                    sender.sendMessage(TextColors.GREEN + msg("church_left"));
                }
                case "abdicate" -> {
                    if (args.length != 6) throw new IllegalArgumentException("usage");
                    Resident successor = resolveResident(args[5]);
                    if (successor == null) {
                        sender.sendMessage(TextColors.RED + msg("player_not_found"));
                        return true;
                    }
                    churchManager.abdicateChurch(player, args[3], args[4], successor.getUUID().toString());
                    sender.sendMessage(TextColors.GREEN + msg("church_abdicated", successor.getName()));
                }
                case "disband" -> {
                    if (args.length != 5) throw new IllegalArgumentException("usage");
                    churchManager.disbandChurch(player, args[3], args[4]);
                    sender.sendMessage(TextColors.GREEN + msg("church_disbanded", args[4]));
                }
                case "treasury" -> {
                    if (args.length != 7) throw new IllegalArgumentException("usage");
                    BigDecimal amount = new BigDecimal(args[6]);
                    BigDecimal balance = "deposit".equalsIgnoreCase(args[5])
                            ? churchManager.deposit(player, args[3], args[4], amount)
                            : "withdraw".equalsIgnoreCase(args[5])
                                    ? churchManager.withdraw(player, args[3], args[4], amount)
                                    : null;
                    if (balance == null) throw new IllegalArgumentException("treasury_action");
                    sender.sendMessage(TextColors.GREEN + msg("church_treasury_updated",
                            economyBridge.format(amount), economyBridge.format(balance)));
                }
                default -> sender.sendMessage(TextColors.RED + msg("religion_usage_church"));
            }
        } catch (NumberFormatException ex) {
            sender.sendMessage(TextColors.RED + msg("church_treasury_invalid"));
        } catch (IllegalArgumentException ex) {
            String detail = ex.getMessage() == null ? "" : ex.getMessage();
            String key = "usage".equals(detail) ? "religion_usage_church"
                    : detail.contains("funds") ? "church_insufficient_funds"
                    : detail.contains("treasury") || detail.contains("amount") ? "church_treasury_invalid"
                    : detail.contains("cooldown") ? "church_cooldown"
                    : detail.contains("head") ? "church_head_required"
                    : detail.contains("sanction") ? "church_sanction_restricted"
                    : detail.contains("member") || detail.contains("follower") ? "church_membership_required"
                    : "church_action_rejected";
            sender.sendMessage(TextColors.RED + msg(key));
        } catch (RuntimeException ex) {
            sender.sendMessage(TextColors.RED + msg("religion_treasury_storage_error"));
            WorldDynamicsEngine.getInstance().getLogger().severe("Failed church operation: " + ex.getMessage());
        }
        return true;
    }

    private boolean handleIdeologyBanner(CommandSender sender, String[] args) {
        if (args.length < 4) {
            sender.sendMessage(TextColors.RED + msg("religion_usage_banner"));
            return true;
        }
        WDEreligion ideology = religionManager.getReligion(args[2]);
        if (ideology == null) {
            sender.sendMessage(TextColors.RED + msg("religion_not_found"));
            return true;
        }

        String action = args[3].toLowerCase(Locale.ROOT);
        if ("info".equals(action) || "show".equals(action)) {
            if (args.length != 4) {
                sender.sendMessage(TextColors.RED + msg("religion_usage_banner"));
                return true;
            }
            sendBannerInfo(sender, "ideology", ideology.getReligionName(), ideology.getBannerDesign());
            return true;
        }
        if (!"bind".equals(action) && !"clear".equals(action)) {
            sender.sendMessage(TextColors.RED + msg("religion_usage_banner"));
            return true;
        }

        Player player = requirePlayer(sender);
        if (player == null) return true;
        if (!player.hasPermission("wde.player")) {
            sender.sendMessage(TextColors.RED + msg("command_no_permission"));
            return true;
        }
        boolean synodal = ideology.getGovernanceMode() == WDEreligion.GovernanceMode.SYNODAL;
        String reason = null;
        if (synodal) {
            reason = councilReason(args, 4);
            if (reason == null) {
                sender.sendMessage(TextColors.RED + msg("banner_council_reason_required"));
                return true;
            }
        } else if (args.length != 4) {
            sender.sendMessage(TextColors.RED + msg("religion_usage_banner"));
            return true;
        } else if (!isPontiff(player, ideology)) {
            sender.sendMessage(TextColors.RED + msg("religion_only_pontiff"));
            return true;
        }

        if ("clear".equals(action) && ideology.getBannerDesign() == null) {
            sender.sendMessage(TextColors.YELLOW + msg("banner_not_bound",
                    msg("banner_target_ideology"), ideology.getReligionName()));
            return true;
        }

        BannerDesign design = null;
        if ("bind".equals(action)) {
            design = captureBanner(player);
            if (design == null) return true;
        }
        if (synodal) {
            Map<String, Object> payload = bannerPayload(design);
            try {
                UUID proposal = churchManager.submitProposal(player, ideology.getReligionName(),
                        IdeologyCouncilProposal.Type.SET_IDEOLOGY_BANNER, null, payload, reason);
                sender.sendMessage(TextColors.GREEN + msg("banner_council_proposed",
                        proposal.toString()));
            } catch (IllegalArgumentException ex) {
                sendBannerProposalFailure(sender, ex);
            } catch (RuntimeException ex) {
                sender.sendMessage(TextColors.RED + msg("religion_treasury_storage_error"));
                WorldDynamicsEngine.getInstance().getLogger().severe(
                        "Failed ideology banner proposal: " + ex.getMessage());
            }
            return true;
        }

        try {
            ideology.setBannerDesign(design, player.getUniqueId(), System.currentTimeMillis());
            religionManager.saveReligions();
            sendBannerChange(sender, "ideology", ideology.getReligionName(), design);
        } catch (RuntimeException ex) {
            sender.sendMessage(TextColors.RED + msg("religion_treasury_storage_error"));
            WorldDynamicsEngine.getInstance().getLogger().severe(
                    "Failed to save ideology banner: " + ex.getMessage());
        }
        return true;
    }

    private boolean handleChurchBanner(CommandSender sender, String[] args) {
        if (args.length < 6) {
            sender.sendMessage(TextColors.RED + msg("religion_usage_church_banner"));
            return true;
        }
        WDEreligion ideology = religionManager.getReligion(args[3]);
        if (ideology == null) {
            sender.sendMessage(TextColors.RED + msg("religion_not_found"));
            return true;
        }
        WDEChurch church = findActiveChurch(ideology, args[4]);
        if (church == null) {
            sender.sendMessage(TextColors.RED + msg("church_banner_target_not_found"));
            return true;
        }
        String action = args[5].toLowerCase(Locale.ROOT);
        if ("info".equals(action) || "show".equals(action)) {
            if (args.length != 6) {
                sender.sendMessage(TextColors.RED + msg("religion_usage_church_banner"));
                return true;
            }
            sendBannerInfo(sender, "church", church.getChurchName(), church.getBannerDesign());
            return true;
        }
        if (!"bind".equals(action) && !"clear".equals(action)) {
            sender.sendMessage(TextColors.RED + msg("religion_usage_church_banner"));
            return true;
        }
        if (ideology.getGovernanceMode() != WDEreligion.GovernanceMode.SYNODAL) {
            sender.sendMessage(TextColors.RED + msg("church_banner_synodal_only"));
            return true;
        }
        String reason = councilReason(args, 6);
        if (reason == null) {
            sender.sendMessage(TextColors.RED + msg("banner_council_reason_required"));
            return true;
        }

        Player player = requirePlayer(sender);
        if (player == null) return true;
        if (!player.hasPermission("wde.player")) {
            sender.sendMessage(TextColors.RED + msg("command_no_permission"));
            return true;
        }
        WDEresident resident = residentManager.getResident(player.getUniqueId());
        WDEChurch actorChurch = churchManager.getActiveChurchForResident(resident, ideology);
        if (actorChurch == null || !actorChurch.getChurchUuid().equals(church.getChurchUuid())
                || !player.getUniqueId().equals(church.getHeadUuid())) {
            sender.sendMessage(TextColors.RED + msg("church_head_required"));
            return true;
        }
        if ("clear".equals(action) && church.getBannerDesign() == null) {
            sender.sendMessage(TextColors.YELLOW + msg("banner_not_bound",
                    msg("banner_target_church"), church.getChurchName()));
            return true;
        }

        BannerDesign design = null;
        if ("bind".equals(action)) {
            design = captureBanner(player);
            if (design == null) return true;
        }
        try {
            UUID proposal = churchManager.submitProposal(player, ideology.getReligionName(),
                    IdeologyCouncilProposal.Type.SET_CHURCH_BANNER, church.getChurchUuid().toString(),
                    bannerPayload(design), reason);
            sender.sendMessage(TextColors.GREEN + msg("banner_council_proposed",
                    proposal.toString()));
        } catch (IllegalArgumentException ex) {
            sendBannerProposalFailure(sender, ex);
        } catch (RuntimeException ex) {
            sender.sendMessage(TextColors.RED + msg("religion_treasury_storage_error"));
            WorldDynamicsEngine.getInstance().getLogger().severe(
                    "Failed church banner proposal: " + ex.getMessage());
        }
        return true;
    }

    private BannerDesign captureBanner(Player player) {
        if (!BannerDesign.isBannerItem(player.getInventory().getItemInMainHand())) {
            player.sendMessage(TextColors.RED + msg("banner_invalid_item"));
            return null;
        }
        try {
            return BannerDesign.capture(player.getInventory().getItemInMainHand());
        } catch (BannerDesign.PatternLimitException ex) {
            player.sendMessage(TextColors.RED + msg("banner_patterns_limit"));
        } catch (IllegalArgumentException ex) {
            player.sendMessage(TextColors.RED + msg("banner_invalid_item"));
        }
        return null;
    }

    private Map<String, Object> bannerPayload(BannerDesign design) {
        Map<String, Object> payload = new java.util.LinkedHashMap<>();
        if (design == null) payload.put("clear", true);
        else payload.put("bannerDesign", design.toMap());
        return payload;
    }

    private String councilReason(String[] args, int markerIndex) {
        return args.length > markerIndex + 1 && "--".equals(args[markerIndex])
                ? String.join(" ", java.util.Arrays.copyOfRange(args, markerIndex + 1, args.length))
                : null;
    }

    private WDEChurch findActiveChurch(WDEreligion ideology, String token) {
        if (token == null || token.isBlank()) return null;
        try {
            WDEChurch byUuid = churchManager.getChurch(UUID.fromString(token));
            if (byUuid != null && byUuid.isActive()
                    && byUuid.getSourceIdeologyUuid().equals(ideology.getIdeologyUuid())) {
                return byUuid;
            }
        } catch (IllegalArgumentException ignored) {
        }
        return churchManager.getChurches(ideology.getReligionName()).stream()
                .filter(WDEChurch::isActive)
                .filter(church -> church.getChurchName().equalsIgnoreCase(token))
                .findFirst().orElse(null);
    }

    private void sendBannerInfo(CommandSender sender, String targetType, String targetName,
                                BannerDesign design) {
        String target = msg("banner_target_" + targetType);
        if (design == null) {
            sender.sendMessage(TextColors.YELLOW + msg("banner_not_bound", target, targetName));
        } else {
            sender.sendMessage(TextColors.YELLOW + msg("banner_current", target, targetName,
                    design.baseColor().name(), design.patternCount(), BannerDesign.MAX_PATTERNS));
        }
    }

    private void sendBannerChange(CommandSender sender, String targetType, String targetName,
                                  BannerDesign design) {
        String target = msg("banner_target_" + targetType);
        if (design == null) {
            sender.sendMessage(TextColors.GREEN + msg("banner_cleared", target, targetName));
        } else {
            sender.sendMessage(TextColors.GREEN + msg("banner_bound", target, targetName,
                    design.baseColor().name(), design.patternCount()));
        }
    }

    private void sendBannerProposalFailure(CommandSender sender, IllegalArgumentException exception) {
        String detail = exception.getMessage() == null ? "" : exception.getMessage();
        String key = detail.contains("cooldown") ? "church_cooldown"
                : detail.contains("head") || detail.contains("unsanctioned")
                        ? "church_head_required"
                        : detail.contains("sanction") ? "church_sanction_restricted"
                        : "council_proposal_rejected";
        sender.sendMessage(TextColors.RED + msg(key));
    }

    private boolean handleCouncil(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(TextColors.RED + msg("religion_usage_council"));
            return true;
        }
        String action = args[2].toLowerCase(Locale.ROOT);
        if ("list".equals(action)) {
            if (args.length != 4) {
                sender.sendMessage(TextColors.RED + msg("religion_usage_council"));
                return true;
            }
            List<IdeologyCouncilProposal> entries = churchManager.getProposals(args[3], true);
            sender.sendMessage(TextColors.GOLD + msg("council_list_header", args[3], entries.size()));
            for (IdeologyCouncilProposal proposal : entries) {
                sender.sendMessage(TextColors.YELLOW + proposal.getProposalUuid().toString() + TextColors.GRAY
                        + " " + msg("council_type_" + proposal.getType().name().toLowerCase(Locale.ROOT))
                        + " " + msg("council_state_" + proposal.getState().name().toLowerCase(Locale.ROOT))
                        + " " + proposal.getYesWeight() + "/" + proposal.getTotalWeight());
            }
            return true;
        }

        Player player = requirePlayer(sender);
        if (player == null) return true;
        try {
            if ("vote".equals(action)) {
                if (args.length != 5 || !List.of("yes", "no").contains(args[4].toLowerCase(Locale.ROOT))) {
                    throw new IllegalArgumentException("usage");
                }
                churchManager.vote(player, UUID.fromString(args[3]), args[4]);
                sender.sendMessage(TextColors.GREEN + msg("council_vote_recorded"));
                return true;
            }
            if (!"propose".equals(action) || args.length < 7) {
                throw new IllegalArgumentException("usage");
            }
            int reasonMarker = -1;
            for (int i = 5; i < args.length; i++) {
                if ("--".equals(args[i])) {
                    reasonMarker = i;
                    break;
                }
            }
            if (reasonMarker < 5 || reasonMarker >= args.length - 1) {
                throw new IllegalArgumentException("usage");
            }
            String ideology = args[3];
            String proposalType = args[4].toLowerCase(Locale.ROOT);
            String target = null;
            Map<String, Object> payload = new java.util.LinkedHashMap<>();
            IdeologyCouncilProposal.Type type = switch (proposalType) {
                case "memes" -> {
                    payload.put("memes", java.util.Arrays.asList(args).subList(5, reasonMarker));
                    yield IdeologyCouncilProposal.Type.SET_MEMES;
                }
                case "doctrine" -> {
                    if (reasonMarker != 7) throw new IllegalArgumentException("usage");
                    payload.put("doctrineId", args[5]);
                    payload.put("attitudeId", args[6]);
                    yield IdeologyCouncilProposal.Type.SET_DOCTRINE;
                }
                case "tithe" -> {
                    if (reasonMarker != 7) throw new IllegalArgumentException("usage");
                    payload.put("titheType", args[5].toUpperCase(Locale.ROOT));
                    payload.put("titheAmount", args[6]);
                    yield IdeologyCouncilProposal.Type.SET_TITHE;
                }
                case "sanction" -> {
                    if (reasonMarker != 7) throw new IllegalArgumentException("usage");
                    target = args[5];
                    payload.put("durationDays", args[6]);
                    yield IdeologyCouncilProposal.Type.SANCTION_CHURCH;
                }
                case "lift" -> {
                    if (reasonMarker != 6) throw new IllegalArgumentException("usage");
                    target = args[5];
                    yield IdeologyCouncilProposal.Type.LIFT_SANCTION;
                }
                case "appeal" -> {
                    if (reasonMarker != 5) throw new IllegalArgumentException("usage");
                    yield IdeologyCouncilProposal.Type.APPEAL_SANCTION;
                }
                case "reform" -> {
                    if (reasonMarker != 6) throw new IllegalArgumentException("usage");
                    payload.put("governanceMode", args[5].toUpperCase(Locale.ROOT));
                    yield IdeologyCouncilProposal.Type.REFORM_UNION;
                }
                default -> throw new IllegalArgumentException("usage");
            };
            String reason = String.join(" ", java.util.Arrays.copyOfRange(args, reasonMarker + 1, args.length));
            UUID proposal = churchManager.submitProposal(player, ideology, type, target, payload, reason);
            sender.sendMessage(TextColors.GREEN + msg("council_proposal_created", proposal.toString()));
        } catch (NumberFormatException ex) {
            sender.sendMessage(TextColors.RED + msg("council_proposal_invalid"));
        } catch (IllegalArgumentException ex) {
            String detail = ex.getMessage() == null ? "" : ex.getMessage();
            String key = "usage".equals(detail) ? "religion_usage_council"
                    : detail.contains("unsanctioned") ? "council_vote_restricted"
                    : detail.contains("already voted") ? "council_vote_once"
                    : detail.contains("sanction") ? "council_sanction_restricted"
                    : detail.contains("cooldown") ? "church_cooldown"
                    : detail.contains("head") ? "church_head_required"
                    : "council_proposal_rejected";
            sender.sendMessage(TextColors.RED + msg(key));
        } catch (RuntimeException ex) {
            sender.sendMessage(TextColors.RED + msg("religion_treasury_storage_error"));
            WorldDynamicsEngine.getInstance().getLogger().severe("Failed council proposal operation: " + ex.getMessage());
        }
        return true;
    }

    private boolean handleRitual(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(TextColors.RED + msg("religion_usage_ritual"));
            return true;
        }
        String action = args[2].toLowerCase(Locale.ROOT);
        if ("list".equals(action)) {
            if (args.length != 4) {
                sender.sendMessage(TextColors.RED + msg("religion_usage_ritual"));
                return true;
            }
            List<IdeologyRitualDefinition> rituals = ritualManager.getRituals(args[3]);
            sender.sendMessage(TextColors.GOLD + msg("ritual_list_header", args[3], rituals.size()));
            for (IdeologyRitualDefinition ritual : rituals) {
                IdeologyRitualManager.RitualTemplate template =
                        ritualManager.resolveTemplate(ritual.getTemplateId());
                sender.sendMessage(TextColors.YELLOW + ritual.getRitualName() + TextColors.GRAY
                        + " [" + ritual.getRitualUuid() + "] "
                        + msg("ritual_list_template", template == null
                        ? ritual.getTemplateId() : template.displayName()));
            }
            return true;
        }

        Player player = requirePlayer(sender);
        if (player == null) return true;
        try {
            switch (action) {
                case "register" -> {
                    if (args.length != 6) throw new IllegalArgumentException("usage");
                    String ritualName = args[5];
                    IdeologyRitualDefinition definition =
                            ritualManager.registerRitual(player, args[3], args[4], ritualName);
                    sender.sendMessage(TextColors.GREEN + msg("ritual_registered",
                            definition.getRitualName(), economyBridge.format(definition.getCreationCost())));
                }
                case "start" -> {
                    if (args.length < 5 || args.length > 21) throw new IllegalArgumentException("usage");
                    List<Player> duelists = new ArrayList<>();
                    for (int index = 5; index < args.length; index++) {
                        Player duelist = Bukkit.getPlayerExact(args[index]);
                        if (duelist == null) {
                            sender.sendMessage(TextColors.RED + msg("player_not_found"));
                            return true;
                        }
                        duelists.add(duelist);
                    }
                    UUID sessionUuid = ritualManager.startRitual(player, args[3], args[4], duelists);
                    sender.sendMessage(TextColors.GREEN + msg("ritual_started", args[4], sessionUuid.toString()));
                }
                default -> sender.sendMessage(TextColors.RED + msg("religion_usage_ritual"));
            }
        } catch (IllegalArgumentException ex) {
            String detail = ex.getMessage() == null ? "" : ex.getMessage();
            String key = "usage".equals(detail) ? "religion_usage_ritual"
                    : detail.contains("template") ? "ritual_template_invalid"
                    : detail.contains("name") ? "ritual_name_invalid"
                    : detail.contains("already exists") ? "ritual_already_exists"
                    : detail.contains("treasur") || detail.contains("balance") ? "ritual_insufficient_treasury"
                    : detail.contains("leader") || detail.contains("church head") ? "ritual_authority_required"
                    : detail.contains("audience") ? "ritual_audience_invalid"
                    : detail.contains("baptism") || detail.contains("non-follower") ? "ritual_baptism_target_invalid"
                    : detail.contains("Duelists") || detail.contains("duelist") ? "ritual_duelist_invalid"
                    : detail.contains("participant") || detail.contains("count") ? "ritual_participant_invalid"
                    : detail.contains("host") || detail.contains("follow") ? "ritual_membership_required"
                    : "ritual_action_rejected";
            sender.sendMessage(TextColors.RED + msg(key));
        } catch (RuntimeException ex) {
            sender.sendMessage(TextColors.RED + msg("religion_treasury_storage_error"));
            WorldDynamicsEngine.getInstance().getLogger().severe("Failed ritual operation: " + ex.getMessage());
        }
        return true;
    }

    private boolean handleSplit(CommandSender sender, String[] args) {
        Player player = requirePlayer(sender);
        if (player == null) return true;
        if (args.length != 5) {
            sender.sendMessage(TextColors.RED + msg("religion_usage_split"));
            return true;
        }
        try {
            churchManager.splitChurch(player, args[2], args[3], args[4]);
            sender.sendMessage(TextColors.GREEN + msg("church_split_created", args[4]));
        } catch (IllegalArgumentException ex) {
            sender.sendMessage(TextColors.RED + msg("church_split_rejected"));
        } catch (RuntimeException ex) {
            sender.sendMessage(TextColors.RED + msg("religion_treasury_storage_error"));
            WorldDynamicsEngine.getInstance().getLogger().severe("Failed church schism: " + ex.getMessage());
        }
        return true;
    }

    private boolean handleCreate(CommandSender sender, String[] args, WorldDynamicsEngine plugin) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(TextColors.RED + msg("religion_only_players_create"));
            return true;
        }

        if (args.length < 3) {
            sender.sendMessage(TextColors.RED + msg("religion_usage_create"));
            return true;
        }

        if (religionManager.isReligionLeader(player.getUniqueId())) {
            sender.sendMessage(TextColors.RED + msg("religion_leader_cannot_create"));
            return true;
        }

        String religionName = args[2].trim();
        if (!isValidReligionName(religionName)) {
            sender.sendMessage(TextColors.RED + msg("religion_invalid_name"));
            return true;
        }

        if (religionManager.religionExists(religionName)) {
            sender.sendMessage(TextColors.RED + msg("religion_already_exists"));
            return true;
        }

        EconomyBridge.Charge cost = plugin.getReligionCreationCostCharge();
        if (economyBridge == null) {
            sender.sendMessage(TextColors.RED + msg("religion_economy_provider_missing"));
            return true;
        }
        if (economyBridge != null && !economyBridge.has(player, cost)) {
            sender.sendMessage(TextColors.RED + msg("religion_not_enough_money", economyBridge.format(cost)));
            return true;
        }

        if (economyBridge != null && !economyBridge.withdraw(player, cost).success()) {
            sender.sendMessage(TextColors.RED + msg("religion_not_enough_money", economyBridge.format(cost)));
            return true;
        }

        WDEreligion religion = new WDEreligion(religionName, player.getUniqueId(), player.getName(), System.currentTimeMillis());
        religionManager.addReligion(religion);
        WDEresident creator = residentManager.getOrCreateResident(player.getUniqueId(), player.getName());
        creator.setReligionName(religion.getReligionName());
        creator.setReligionChosen(true);
        residentManager.saveResidents();
        religionManager.onResidentIdeologyChanged(player.getUniqueId());
        churchManager.onResidentIdeologyChanged(player.getUniqueId());
        sender.sendMessage(TextColors.GREEN + msg("religion_created", religionName));
        broadcast("religion_broadcast_created", religion.getReligionName(), player.getName());
        return true;
    }

    private boolean handleInfo(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(TextColors.RED + msg("religion_usage_info"));
            return true;
        }

        WDEreligion religion = religionManager.getReligion(args[2]);
        if (religion == null) {
            sender.sendMessage(TextColors.RED + msg("religion_not_found"));
            return true;
        }

        sender.sendMessage(TextColors.GOLD + msg("religion_info_header", religion.getReligionName()));
        sender.sendMessage(TextColors.YELLOW + msg("religion_info_founder") + TextColors.WHITE + religion.getFounderName());
        boolean synodal = religion.getGovernanceMode() == WDEreligion.GovernanceMode.SYNODAL;
        sender.sendMessage(TextColors.YELLOW + msg(synodal ? "religion_info_former_pontiff" : "religion_info_pontiff")
                + TextColors.WHITE + religion.getPontiffName());
        sender.sendMessage(TextColors.YELLOW + msg("religion_info_governance") + TextColors.WHITE
                + msg("religion_governance_" + religion.getGovernanceMode().name().toLowerCase(Locale.ROOT)));
        sender.sendMessage(TextColors.YELLOW + msg("religion_banner_info") + TextColors.WHITE
                + (religion.getBannerDesign() == null ? msg("common_none")
                : religion.getBannerDesign().summary()));
        if (religion.getGovernanceMode() == WDEreligion.GovernanceMode.CARDINAL) {
            sender.sendMessage(TextColors.YELLOW + msg("religion_info_cardinals") + TextColors.WHITE
                    + religion.getCardinals().size() + "/" + religionManager.getCardinalSeatLimit(religion)
                    + " " + String.join(", ", religion.getCardinals().values()));
            sender.sendMessage(TextColors.YELLOW + msg("religion_info_election") + TextColors.WHITE
                    + msg(religion.isElectionOpen() ? "religion_election_open" : "religion_election_waiting"));
        }
        if (synodal) {
            List<WDEChurch> activeChurches = churchManager.getChurches(religion.getReligionName()).stream()
                    .filter(WDEChurch::isActive).toList();
            sender.sendMessage(TextColors.YELLOW + msg("religion_info_church_count") + TextColors.WHITE
                    + activeChurches.size());
            sender.sendMessage(TextColors.GRAY + msg("religion_treasury_synodal_use_church"));
        } else {
            sender.sendMessage(TextColors.YELLOW + msg("religion_info_treasury") + TextColors.WHITE
                    + economyBridge.format(religion.getTreasuryBalance()));
            sender.sendMessage(TextColors.GRAY + msg("religion_treasury_withdraw_forbidden"));
        }
        sender.sendMessage(TextColors.YELLOW + msg("religion_info_tithe") + TextColors.WHITE
                + msg("religion_tithe_type_" + religion.getTitheType().name().toLowerCase(Locale.ROOT)) + " "
                + economyBridge.format(religion.getTitheAmount()));
        sender.sendMessage(TextColors.YELLOW + msg("religion_info_created_at") + TextColors.WHITE + formatTime(religion.getCreatedAt()));
        List<String> configuredMemes = religionManager.getConfiguredMemes(religion.getMemes());
        Map<String, String> configuredDoctrineAttitudes = religionManager.getConfiguredDoctrineAttitudes(religion);
        sender.sendMessage(TextColors.YELLOW + msg("religion_info_memes") + TextColors.WHITE + formatMemeList(configuredMemes));
        sender.sendMessage(TextColors.YELLOW + msg("religion_info_doctrines") + TextColors.WHITE + formatDoctrineList(religion));
        if (!configuredMemes.isEmpty()) {
            sender.sendMessage(TextColors.YELLOW + msg("religion_info_meme_descriptions"));
            for (String meme : configuredMemes) {
                sender.sendMessage(TextColors.GRAY + msg("religion_info_meme_entry", religionManager.getMemeDisplayName(meme), religionManager.getMemeDescription(meme)));
            }
        }
        if (!configuredDoctrineAttitudes.isEmpty()) {
            sender.sendMessage(TextColors.YELLOW + msg("religion_info_doctrine_descriptions"));
            for (Map.Entry<String, String> entry : configuredDoctrineAttitudes.entrySet()) {
                sender.sendMessage(TextColors.GRAY + msg(
                        "religion_info_doctrine_entry",
                        religionManager.getDoctrineDisplayName(entry.getKey()),
                        religionManager.getDoctrineAttitudeDisplayName(entry.getKey(), entry.getValue()),
                        religionManager.getDoctrineAttitudeLore(entry.getKey(), entry.getValue())
                ));
            }
        }
        sender.sendMessage(TextColors.YELLOW + msg("religion_info_excommunicated_players") + TextColors.WHITE + formatExcommunicatedPlayers(religion.getExcommunicatedPlayers()));
        sender.sendMessage(TextColors.YELLOW + msg("religion_info_excommunicated_towns") + TextColors.WHITE + formatNameList(religion.getExcommunicatedTowns()));
        sender.sendMessage(TextColors.YELLOW + msg("religion_info_excommunicated_nations") + TextColors.WHITE + formatNameList(religion.getExcommunicatedNations()));
        return true;
    }

    private boolean handleList(CommandSender sender) {
        List<String> names = religionManager.getAllReligionNames();
        sender.sendMessage(TextColors.GOLD + msg("religion_list_header", names.size()) + TextColors.WHITE + (names.isEmpty() ? msg("common_none") : String.join(", ", names)));
        return true;
    }

    private boolean handleSetPlayerReligion(CommandSender sender, String[] args, WorldDynamicsEngine plugin) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return true;
        }

        if (args.length < 3) {
            sender.sendMessage(TextColors.RED + msg("religion_usage_setplayer"));
            return true;
        }

        if (args.length >= 4) {
            return handleForceSetPlayerReligion(player, args, plugin);
        }

        WDEresident resident = residentManager.getOrCreateResident(player.getUniqueId(), player.getName());
        String requestedReligion = args[2];
        String currentReligion = normalizeReligionName(resident.getReligionName());

        WDEreligion currentLeaderIdeology = religionManager.getLedIdeology(player.getUniqueId());
        if (currentLeaderIdeology != null
                && !matchesReligion(requestedReligion, currentLeaderIdeology.getReligionName())
                && !religionManager.canLeaveLeadership(player.getUniqueId())) {
            sender.sendMessage(TextColors.RED + msg("religion_leader_no_successor"));
            return true;
        }
        WDEreligion currentChurchIdeology = religionManager.getReligion(currentReligion);
        WDEChurch currentChurch = churchManager.getActiveChurchForResident(resident, currentChurchIdeology);
        if (currentChurch != null && currentChurch.getHeadUuid().equals(player.getUniqueId())
                && !matchesReligion(requestedReligion, currentChurchIdeology.getReligionName())) {
            sender.sendMessage(TextColors.RED + msg("church_head_must_abdicate"));
            return true;
        }

        if ("none".equalsIgnoreCase(requestedReligion)) {
            if (isNoneReligion(currentReligion)) {
                sender.sendMessage(TextColors.YELLOW
                        + msg("religion_player_already_set_target", player.getName(), msg("common_none")));
                return true;
            }
            resident.setReligionName("None");
            resident.setReligionChosen(true);
            plugin.getFaithConflictManager().onPersonalFaithChanged(resident, currentReligion);
            residentManager.saveResidents();
            religionManager.onResidentIdeologyChanged(player.getUniqueId());
            churchManager.onResidentIdeologyChanged(player.getUniqueId());
            sender.sendMessage(TextColors.GREEN + msg("religion_player_cleared"));
            return true;
        }

        WDEreligion religion = religionManager.getReligion(requestedReligion);
        if (religion == null) {
            sender.sendMessage(TextColors.RED + msg("religion_not_found"));
            return true;
        }
        if (religion.isPlayerExcommunicated(player.getUniqueId())) {
            sender.sendMessage(TextColors.RED + msg("religion_target_excommunicated"));
            return true;
        }

        if (matchesReligion(currentReligion, religion.getReligionName())) {
            sender.sendMessage(TextColors.YELLOW + msg("religion_player_already_set", religion.getReligionName()));
            return true;
        }

        boolean firstFree = isFirstReligionSelection(resident.isReligionChosen(), currentReligion, religion.getReligionName());
        if (requiresPaidConversion(resident.isReligionChosen(), currentReligion, religion.getReligionName())) {
            EconomyBridge.Charge cost = getPlayerConversionCharge(player, religion.getReligionName());
            double ritualDiscount = resident.getConversionDiscountPercent(
                    religion.getReligionName(), System.currentTimeMillis());
            if (economyBridge == null) {
                sender.sendMessage(TextColors.RED + msg("religion_economy_provider_missing"));
                return true;
            }
            if (!economyBridge.has(player, cost) || !economyBridge.withdraw(player, cost).success()) {
                sender.sendMessage(TextColors.RED + msg("religion_player_not_enough_money", economyBridge.format(cost)));
                return true;
            }
            if (ritualDiscount > 0D) resident.clearConversionDiscount();
            sender.sendMessage(TextColors.YELLOW + msg("religion_player_conversion_paid", economyBridge.format(cost)));
        } else if (firstFree) {
            sender.sendMessage(TextColors.YELLOW + msg("religion_first_selection_free"));
        }

        resident.setReligionName(religion.getReligionName());
        resident.setReligionChosen(true);
        plugin.getFaithConflictManager().onPersonalFaithChanged(resident, currentReligion);
        residentManager.saveResidents();
        religionManager.onResidentIdeologyChanged(player.getUniqueId());
        churchManager.onResidentIdeologyChanged(player.getUniqueId());
        religionManager.awardProselytizingMoodForJoin(religion.getReligionName());
        sender.sendMessage(TextColors.GREEN + msg("religion_player_set", religion.getReligionName()));
        return true;
    }

    private boolean handleForceSetPlayerReligion(Player actor, String[] args, WorldDynamicsEngine plugin) {
        if (args.length < 4) {
            actor.sendMessage(TextColors.RED + msg("religion_usage_setplayer_force"));
            return true;
        }

        Resident targetResident = resolveResident(args[2]);
        if (targetResident == null) {
            actor.sendMessage(TextColors.RED + msg("player_not_found"));
            return true;
        }

        Town targetTown = resolveResidentTown(targetResident);
        if (targetTown == null) {
            actor.sendMessage(TextColors.RED + msg("religion_player_must_have_town"));
            return true;
        }

        WDEtown targetTownData = townManager.getTown(targetTown.getName());
        if (targetTownData == null || !hasDirectTownAuthority(actor, targetTownData)) {
            actor.sendMessage(TextColors.RED + msg("religion_no_authority_force_player"));
            return true;
        }

        String requestedReligion = args[3];
        WDEresident resident = residentManager.getOrCreateResident(targetResident.getUUID(), targetResident.getName());
        String currentReligion = normalizeReligionName(resident.getReligionName());
        String townReligion = normalizeReligionName(targetTownData.getReligionName());
        String nationReligion = normalizeReligionName(resolveNationReligion(targetTownData));
        WDEreligion currentLeaderIdeology = religionManager.getLedIdeology(targetResident.getUUID());
        if (currentLeaderIdeology != null
                && !matchesReligion(requestedReligion, currentLeaderIdeology.getReligionName())
                && !religionManager.canLeaveLeadership(targetResident.getUUID())) {
            actor.sendMessage(TextColors.RED + msg("religion_leader_no_successor"));
            return true;
        }
        WDEreligion currentChurchIdeology = religionManager.getReligion(currentReligion);
        WDEChurch currentChurch = churchManager.getActiveChurchForResident(resident, currentChurchIdeology);
        if (currentChurch != null && currentChurch.getHeadUuid().equals(targetResident.getUUID())
                && !matchesReligion(requestedReligion, currentChurchIdeology.getReligionName())) {
            actor.sendMessage(TextColors.RED + msg("church_head_must_abdicate"));
            return true;
        }

        if (!isAllowedForcedResidentReligion(requestedReligion, townReligion, nationReligion)) {
            actor.sendMessage(TextColors.RED + msg("religion_forced_player_invalid_religion", formatAllowedForcedResidentReligions(townReligion, nationReligion)));
            return true;
        }

        if ("none".equalsIgnoreCase(requestedReligion)) {
            if (isNoneReligion(currentReligion)) {
                actor.sendMessage(TextColors.YELLOW + msg("religion_player_already_set_target", targetResident.getName(), msg("common_none")));
                return true;
            }

            String targetNationName = resolveTownNationName(targetTown);
            EconomyBridge.Charge forceCost = applyIdeologicalAllianceDiscount(targetNationName, plugin.getReligionForcedPlayerConversionCostCharge());
            if (!withdrawGovernmentCharge(targetTown, forceCost, "WorldDynamicsEngine religion force player conversion")) {
                actor.sendMessage(TextColors.RED + msg("religion_forced_player_not_enough_treasury", formatGovernmentCharge(forceCost)));
                return true;
            }

            resident.setReligionName("None");
            resident.setReligionChosen(true);
            plugin.getFaithConflictManager().onPersonalFaithChanged(resident, currentReligion);
            residentManager.saveResidents();
            religionManager.onResidentIdeologyChanged(targetResident.getUUID());
            churchManager.onResidentIdeologyChanged(targetResident.getUUID());
            actor.sendMessage(TextColors.YELLOW + msg("religion_forced_player_conversion_paid", formatGovernmentCharge(forceCost)));
            actor.sendMessage(TextColors.GREEN + msg("religion_forced_player_cleared", targetResident.getName()));
            return true;
        }

        WDEreligion religion = religionManager.getReligion(requestedReligion);
        if (religion != null && religion.isPlayerExcommunicated(targetResident.getUUID())) {
            actor.sendMessage(TextColors.RED + msg("religion_target_excommunicated"));
            return true;
        }
        if (religion == null && !matchesReligion(requestedReligion, townReligion) && !matchesReligion(requestedReligion, nationReligion)) {
            actor.sendMessage(TextColors.RED + msg("religion_not_found"));
            return true;
        }

        String resolvedReligionName = religion != null ? religion.getReligionName()
                : matchesReligion(requestedReligion, townReligion) ? townReligion : nationReligion;

        if (matchesReligion(currentReligion, resolvedReligionName)) {
            actor.sendMessage(TextColors.YELLOW + msg("religion_player_already_set_target", targetResident.getName(), resolvedReligionName));
            return true;
        }

        String targetNationName = resolveTownNationName(targetTown);
        EconomyBridge.Charge forceCost = applyIdeologicalAllianceDiscount(targetNationName, plugin.getReligionForcedPlayerConversionCostCharge());
        if (!withdrawGovernmentCharge(targetTown, forceCost, "WorldDynamicsEngine religion force player conversion")) {
            actor.sendMessage(TextColors.RED + msg("religion_forced_player_not_enough_treasury", formatGovernmentCharge(forceCost)));
            return true;
        }

        resident.setReligionName(resolvedReligionName);
        resident.setReligionChosen(true);
        plugin.getFaithConflictManager().onPersonalFaithChanged(resident, currentReligion);
        residentManager.saveResidents();
        religionManager.onResidentIdeologyChanged(targetResident.getUUID());
        churchManager.onResidentIdeologyChanged(targetResident.getUUID());
        actor.sendMessage(TextColors.YELLOW + msg("religion_forced_player_conversion_paid", formatGovernmentCharge(forceCost)));
        actor.sendMessage(TextColors.GREEN + msg("religion_forced_player_set", targetResident.getName(), resolvedReligionName));
        return true;
    }

    private boolean handleSetNationReligion(CommandSender sender, String[] args) {
        WorldDynamicsEngine plugin = WorldDynamicsEngine.getInstance();
        if (args.length < 4) {
            sender.sendMessage(TextColors.RED + msg("religion_usage_setnation"));
            return true;
        }

        WDEnation nation = nationManager.getNation(args[2]);
        if (nation == null) {
            sender.sendMessage(TextColors.RED + msg("nation_not_found_generic"));
            return true;
        }

        Player player = requirePlayer(sender);
        var positions = plugin.getGovernmentPositionRegistry();
        boolean stateMinister = player != null && positions != null
                && positions.hasCapability(nation.getNationName(), player.getName(),
                        com.thatguycy.worlddynamicsengine.api.government.GovernmentPositionRegistry.CAPABILITY_STATE_RELIGION);
        if (player == null || (!hasNationAuthority(player, nation) && !stateMinister)) {
            sender.sendMessage(TextColors.RED + msg("religion_no_authority_set_nation"));
            return true;
        }

        String religionName = args[3];
        if ("none".equalsIgnoreCase(religionName)) {
            nation.setReligionName("None");
            nationManager.saveNations();
            sender.sendMessage(TextColors.GREEN + msg("religion_nation_cleared"));
            return true;
        }

        WDEreligion religion = religionManager.getReligion(religionName);
        if (religion == null) {
            sender.sendMessage(TextColors.RED + msg("religion_not_found"));
            return true;
        }

        String currentReligion = normalizeReligionName(nation.getReligionName());
        if (matchesReligion(currentReligion, religion.getReligionName())) {
            sender.sendMessage(TextColors.YELLOW + msg("religion_nation_already_set", religion.getReligionName()));
            return true;
        }

        boolean firstFree = isFirstReligionSelection(nation.isReligionChosen(), currentReligion, religion.getReligionName());
        if (requiresPaidConversion(nation.isReligionChosen(), currentReligion, religion.getReligionName())) {
            Nation townyNation = resolveNation(nation.getNationName());
            if (townyNation == null) {
                sender.sendMessage(TextColors.RED + msg("religion_nation_treasury_unavailable"));
                return true;
            }

            EconomyBridge.Charge cost = applyIdeologicalAllianceDiscount(nation.getNationName(), plugin.getReligionNationConversionCostCharge());
            if (!withdrawGovernmentCharge(townyNation, cost, "WorldDynamicsEngine religion nation conversion")) {
                sender.sendMessage(TextColors.RED + msg("religion_nation_not_enough_treasury", formatGovernmentCharge(cost)));
                return true;
            }
            sender.sendMessage(TextColors.YELLOW + msg("religion_nation_conversion_paid", formatGovernmentCharge(cost)));
        } else if (firstFree) {
            sender.sendMessage(TextColors.YELLOW + msg("religion_first_selection_free"));
        }

        nation.setReligionName(religion.getReligionName());
        nation.setReligionChosen(true);
        nationManager.saveNations();
        sender.sendMessage(TextColors.GREEN + msg("religion_nation_set", religion.getReligionName()));
        return true;
    }

    private boolean handleSetTownReligion(CommandSender sender, String[] args) {
        WorldDynamicsEngine plugin = WorldDynamicsEngine.getInstance();
        if (args.length < 4) {
            sender.sendMessage(TextColors.RED + msg("religion_usage_settown"));
            return true;
        }

        WDEtown town = townManager.getTown(args[2]);
        if (town == null) {
            sender.sendMessage(TextColors.RED + msg("town_not_found_generic"));
            return true;
        }

        Player player = requirePlayer(sender);
        boolean directTownAuthority = player != null && hasDirectTownAuthority(player, town);
        boolean nationAuthority = player != null && hasNationAuthorityOverTown(player, town);
        boolean forcedByNation = !directTownAuthority && nationAuthority;
        if (player == null || (!directTownAuthority && !nationAuthority)) {
            sender.sendMessage(TextColors.RED + msg("religion_no_authority_set_town"));
            return true;
        }

        String religionName = args[3];
        if ("none".equalsIgnoreCase(religionName)) {
            if (forcedByNation) {
                String nationReligion = normalizeReligionName(resolveNationReligion(town));
                if (!isNoneReligion(nationReligion)) {
                    sender.sendMessage(TextColors.RED + msg("religion_forced_town_invalid_religion", nationReligion));
                    return true;
                }
            }

            if (isNoneReligion(town.getReligionName())) {
                sender.sendMessage(TextColors.YELLOW + msg("religion_town_already_set", msg("common_none")));
                return true;
            }

            if (forcedByNation) {
                Nation forcingNation = resolveNation(town.getNationName());
                if (forcingNation == null) {
                    sender.sendMessage(TextColors.RED + msg("religion_nation_treasury_unavailable"));
                    return true;
                }

                EconomyBridge.Charge forceCost = applyIdeologicalAllianceDiscount(town.getNationName(), plugin.getReligionForcedTownConversionCostCharge());
                if (!withdrawGovernmentCharge(forcingNation, forceCost, "WorldDynamicsEngine religion force town conversion")) {
                    sender.sendMessage(TextColors.RED + msg("religion_forced_town_not_enough_treasury", formatGovernmentCharge(forceCost)));
                    return true;
                }
                sender.sendMessage(TextColors.YELLOW + msg("religion_forced_town_conversion_paid", formatGovernmentCharge(forceCost)));
            }

            town.setReligionName("None");
            townManager.saveTowns();
            sender.sendMessage(TextColors.GREEN + (forcedByNation
                    ? msg("religion_forced_town_cleared", town.getTownName())
                    : msg("religion_town_cleared")));
            return true;
        }

        WDEreligion religion = religionManager.getReligion(religionName);
        if (religion == null) {
            sender.sendMessage(TextColors.RED + msg("religion_not_found"));
            return true;
        }

        String currentReligion = normalizeReligionName(town.getReligionName());
        if (matchesReligion(currentReligion, religion.getReligionName())) {
            sender.sendMessage(TextColors.YELLOW + msg("religion_town_already_set", religion.getReligionName()));
            return true;
        }

        if (forcedByNation) {
            String nationReligion = normalizeReligionName(resolveNationReligion(town));
            if (!matchesReligion(religion.getReligionName(), nationReligion)) {
                sender.sendMessage(TextColors.RED + msg("religion_forced_town_invalid_religion", nationReligion));
                return true;
            }

            Nation forcingNation = resolveNation(town.getNationName());
            if (forcingNation == null) {
                sender.sendMessage(TextColors.RED + msg("religion_nation_treasury_unavailable"));
                return true;
            }

            EconomyBridge.Charge forceCost = applyIdeologicalAllianceDiscount(town.getNationName(), plugin.getReligionForcedTownConversionCostCharge());
            if (!withdrawGovernmentCharge(forcingNation, forceCost, "WorldDynamicsEngine religion force town conversion")) {
                sender.sendMessage(TextColors.RED + msg("religion_forced_town_not_enough_treasury", formatGovernmentCharge(forceCost)));
                return true;
            }
            sender.sendMessage(TextColors.YELLOW + msg("religion_forced_town_conversion_paid", formatGovernmentCharge(forceCost)));
        } else {
            boolean firstFree = isFirstReligionSelection(town.isReligionChosen(), currentReligion, religion.getReligionName());
            if (requiresPaidConversion(town.isReligionChosen(), currentReligion, religion.getReligionName())) {
                Town townyTown = resolveTown(town.getTownName());
                if (townyTown == null) {
                    sender.sendMessage(TextColors.RED + msg("religion_town_treasury_unavailable"));
                    return true;
                }

                EconomyBridge.Charge cost = applyIdeologicalAllianceDiscount(town.getNationName(), plugin.getReligionTownConversionCostCharge());
                if (!withdrawGovernmentCharge(townyTown, cost, "WorldDynamicsEngine religion town conversion")) {
                    sender.sendMessage(TextColors.RED + msg("religion_town_not_enough_treasury", formatGovernmentCharge(cost)));
                    return true;
                }
                sender.sendMessage(TextColors.YELLOW + msg("religion_town_conversion_paid", formatGovernmentCharge(cost)));
            } else if (firstFree) {
                sender.sendMessage(TextColors.YELLOW + msg("religion_first_selection_free"));
            }
        }

        town.setReligionName(religion.getReligionName());
        town.setReligionChosen(true);
        townManager.saveTowns();
        sender.sendMessage(TextColors.GREEN + (forcedByNation
                ? msg("religion_forced_town_set", town.getTownName(), religion.getReligionName())
                : msg("religion_town_set", religion.getReligionName())));
        return true;
    }

    private boolean handleAbdicate(CommandSender sender, String[] args) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return true;
        }

        if (args.length < 4) {
            sender.sendMessage(TextColors.RED + msg("religion_usage_abdicate"));
            return true;
        }

        WDEreligion religion = religionManager.getReligion(args[2]);
        if (religion == null) {
            sender.sendMessage(TextColors.RED + msg("religion_not_found"));
            return true;
        }
        if (religion.getGovernanceMode() == WDEreligion.GovernanceMode.SYNODAL) {
            sender.sendMessage(TextColors.RED + msg("religion_synodal_use_church"));
            return true;
        }

        if (!isPontiff(player, religion)) {
            sender.sendMessage(TextColors.RED + msg("religion_only_pontiff"));
            return true;
        }

        Resident targetResident = resolveResident(args[3]);
        if (targetResident == null) {
            sender.sendMessage(TextColors.RED + msg("player_not_found"));
            return true;
        }

        UUID targetUuid = targetResident.getUUID();
        if (targetUuid.equals(religion.getPontiffUuid())) {
            sender.sendMessage(TextColors.RED + msg("religion_target_already_pontiff"));
            return true;
        }

        if (religion.isPlayerExcommunicated(targetUuid)) {
            sender.sendMessage(TextColors.RED + msg("religion_target_excommunicated"));
            return true;
        }

        if (!belongsToReligion(targetResident, religion.getReligionName())) {
            sender.sendMessage(TextColors.RED + msg("religion_target_not_same_faith_player"));
            return true;
        }
        if (!religionManager.isEligibleNewLeader(religion.getReligionName(), targetUuid)) {
            sender.sendMessage(TextColors.RED + msg("religion_target_leads_another_ideology"));
            return true;
        }

        try {
            religionManager.abdicateLeadership(religion.getReligionName(), player.getUniqueId(),
                    targetUuid, targetResident.getName());
        } catch (RuntimeException ex) {
            sender.sendMessage(TextColors.RED + msg("religion_treasury_storage_error"));
            WorldDynamicsEngine.getInstance().getLogger().severe("Failed to persist ideology abdication: " + ex.getMessage());
            return true;
        }
        sender.sendMessage(TextColors.GREEN + msg("religion_abdicated", targetResident.getName(), religion.getReligionName()));
        return true;
    }

    private boolean handleExcommunicate(CommandSender sender, String[] args) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return true;
        }

        if (args.length < 5) {
            sender.sendMessage(TextColors.RED + msg("religion_usage_excommunicate"));
            return true;
        }

        WDEreligion religion = religionManager.getReligion(args[2]);
        if (religion == null) {
            sender.sendMessage(TextColors.RED + msg("religion_not_found"));
            return true;
        }
        if (religion.getGovernanceMode() == WDEreligion.GovernanceMode.SYNODAL) {
            sender.sendMessage(TextColors.RED + msg("religion_synodal_use_council"));
            return true;
        }

        if (!isPontiff(player, religion)) {
            sender.sendMessage(TextColors.RED + msg("religion_only_pontiff"));
            return true;
        }

        String targetType = args[3].toLowerCase(Locale.ROOT);
        String targetName = args[4];
        switch (targetType) {
            case "player":
                return handlePlayerExcommunication(sender, religion, targetName);
            case "town":
                return handleTownExcommunication(sender, religion, targetName);
            case "nation":
                return handleNationExcommunication(sender, religion, targetName);
            default:
                sender.sendMessage(TextColors.RED + msg("religion_usage_excommunicate"));
                return true;
        }
    }

    private boolean handleSetMemes(CommandSender sender, String[] args) {
        Player player = requirePlayer(sender);
        if (player == null) {
            return true;
        }

        if (args.length < 4 || args.length > 7) {
            sender.sendMessage(TextColors.RED + msg("religion_usage_setmemes"));
            return true;
        }

        WDEreligion religion = religionManager.getReligion(args[2]);
        if (religion == null) {
            sender.sendMessage(TextColors.RED + msg("religion_not_found"));
            return true;
        }
        if (religion.getGovernanceMode() == WDEreligion.GovernanceMode.SYNODAL) {
            sender.sendMessage(TextColors.RED + msg("religion_synodal_use_council"));
            return true;
        }

        if (!isPontiff(player, religion)) {
            sender.sendMessage(TextColors.RED + msg("religion_only_pontiff_set_memes"));
            return true;
        }

        if (religionManager.isMemeModificationBlocked(religion)) {
            sender.sendMessage(TextColors.RED + msg("religion_memes_cooldown",
                    religionManager.describeMemeModificationCooldown(WorldDynamicsEngine.getInstance().userLang, religion)));
            return true;
        }

        Set<String> selectedMemes = new LinkedHashSet<>();
        for (int i = 3; i < args.length; i++) {
            String normalizedMeme = religionManager.normalizeMeme(args[i]);
            if (normalizedMeme == null) {
                sender.sendMessage(TextColors.RED + msg("religion_invalid_meme", args[i], String.join("、", religionManager.getValidMemes())));
                return true;
            }

            if (!selectedMemes.add(normalizedMeme)) {
                sender.sendMessage(TextColors.RED + msg("religion_duplicate_meme", religionManager.getMemeDisplayName(normalizedMeme)));
                return true;
            }

            String conflictMeme = religionManager.findExclusiveMemeConflict(normalizedMeme, selectedMemes);
            if (conflictMeme != null) {
                sender.sendMessage(TextColors.RED + msg(
                        "religion_mutually_exclusive_meme",
                        religionManager.getMemeDisplayName(normalizedMeme),
                        religionManager.getMemeDisplayName(conflictMeme)
                ));
                return true;
            }
        }

        if (selectedMemes.isEmpty() || selectedMemes.size() > 4) {
            sender.sendMessage(TextColors.RED + msg("religion_memes_must_be_four"));
            return true;
        }

        religion.setMemes(selectedMemes);
        religionManager.reconcileDoctrineAttitudes(religion);
        religionManager.markMemeModified(religion);
        religionManager.saveReligion(religion);
        sender.sendMessage(TextColors.GREEN + msg("religion_memes_set", religion.getReligionName(), formatMemeList(religion.getMemes())));
        broadcast("religion_broadcast_memes_updated", religion.getReligionName(), formatMemeList(religion.getMemes()));
        religionManager.reconcileExcommunicationMoodEffects(religion);
        return true;
    }

    private boolean handleCultureAction(CommandSender sender, String[] args,
                                        WorldDynamicsEngine plugin) {
        Player actor = requirePlayer(sender);
        if (actor == null) return true;
        if (args.length < 3) {
            sender.sendMessage(TextColors.RED + msg("religion_action_usage"));
            return true;
        }

        String action = args[2].toLowerCase(Locale.ROOT);
        try {
            var manager = plugin.getIdeologyActionManager();
            IdeologyActionManager.ActionResult result = switch (action) {
                case "consecrate" -> {
                    if (args.length != 3) throw new IllegalArgumentException("usage");
                    yield manager.consecrate(actor);
                }
                case "bless" -> {
                    if (args.length != 4) throw new IllegalArgumentException("usage");
                    yield manager.bless(actor, args[3]);
                }
                case "excommunicate" -> {
                    if (args.length != 4) throw new IllegalArgumentException("usage");
                    yield manager.excommunicate(actor, args[3]);
                }
                default -> throw new IllegalArgumentException("usage");
            };
            sendCultureActionSuccess(sender, result);
        } catch (IllegalArgumentException exception) {
            String detail = exception.getMessage() == null ? "" : exception.getMessage();
            String key = detail.startsWith("religion_action_")
                    ? detail : "religion_action_usage";
            sender.sendMessage(TextColors.RED + msg(key));
        } catch (RuntimeException exception) {
            sender.sendMessage(TextColors.RED + msg("religion_action_storage_failed"));
            plugin.getLogger().severe("Cultural action failed: " + exception.getMessage());
        }
        return true;
    }

    private void sendCultureActionSuccess(CommandSender sender,
                                          IdeologyActionManager.ActionResult result) {
        String cost = economyBridge.format(result.cost());
        String key = switch (result.action()) {
            case "consecrate" -> "religion_action_consecrated";
            case "bless" -> "religion_action_blessed";
            default -> "religion_action_excommunicated";
        };
        switch (result.action()) {
            case "consecrate" -> sender.sendMessage(TextColors.GREEN + msg(key,
                    result.relicItemName(), result.ideologyName(), cost, result.treasuryName()));
            case "bless" -> sender.sendMessage(TextColors.GREEN + msg(key,
                    result.targetName(), result.moodChange(), result.durationMinutes(),
                    cost, result.treasuryName()));
            default -> sender.sendMessage(TextColors.GREEN + msg(key,
                    result.targetName(), result.ideologyName(), cost, result.treasuryName(),
                    result.moodChange()));
        }
    }

    private boolean handlePlayerExcommunication(CommandSender sender, WDEreligion religion, String playerName) {
        Resident resident = resolveResident(playerName);
        if (resident == null) {
            sender.sendMessage(TextColors.RED + msg("player_not_found"));
            return true;
        }

        if (resident.getUUID().equals(religion.getPontiffUuid())) {
            sender.sendMessage(TextColors.RED + msg("religion_cannot_excommunicate_pontiff"));
            return true;
        }

        if (!belongsToReligion(resident, religion.getReligionName())) {
            sender.sendMessage(TextColors.RED + msg("religion_target_not_same_faith_player"));
            return true;
        }

        if (religion.isPlayerExcommunicated(resident.getUUID())) {
            sender.sendMessage(TextColors.RED + msg("religion_player_already_excommunicated"));
            return true;
        }

        Player actor = requirePlayer(sender);
        if (actor == null) return true;
        try {
            IdeologyActionManager.ActionResult result =
                    WorldDynamicsEngine.getInstance().getIdeologyActionManager()
                            .excommunicate(actor, playerName, religion.getReligionName());
            sendCultureActionSuccess(sender, result);
        } catch (IllegalArgumentException exception) {
            String detail = exception.getMessage() == null ? "" : exception.getMessage();
            sender.sendMessage(TextColors.RED + msg(detail.startsWith("religion_action_")
                    ? detail : "religion_action_usage"));
        } catch (RuntimeException exception) {
            sender.sendMessage(TextColors.RED + msg("religion_action_storage_failed"));
            WorldDynamicsEngine.getInstance().getLogger().severe(
                    "Player excommunication action failed: " + exception.getMessage());
        }
        return true;
    }

    private boolean handleTownExcommunication(CommandSender sender, WDEreligion religion, String townName) {
        WDEtown town = townManager.getTown(townName);
        if (town == null) {
            sender.sendMessage(TextColors.RED + msg("town_not_found_generic"));
            return true;
        }

        if (!matchesReligion(town.getReligionName(), religion.getReligionName())) {
            sender.sendMessage(TextColors.RED + msg("religion_target_not_same_faith_town"));
            return true;
        }

        if (religion.isTownExcommunicated(town.getTownName())) {
            sender.sendMessage(TextColors.RED + msg("religion_town_already_excommunicated"));
            return true;
        }

        religion.excommunicateTown(town.getTownName());
        religionManager.saveReligion(religion);
        sender.sendMessage(TextColors.GREEN + msg("religion_town_excommunicated", town.getTownName(), religion.getReligionName()));
        return true;
    }

    private boolean handleNationExcommunication(CommandSender sender, WDEreligion religion, String nationName) {
        WDEnation nation = nationManager.getNation(nationName);
        if (nation == null) {
            sender.sendMessage(TextColors.RED + msg("nation_not_found_generic"));
            return true;
        }

        if (!matchesReligion(nation.getReligionName(), religion.getReligionName())) {
            sender.sendMessage(TextColors.RED + msg("religion_target_not_same_faith_nation"));
            return true;
        }

        if (religion.isNationExcommunicated(nation.getNationName())) {
            sender.sendMessage(TextColors.RED + msg("religion_nation_already_excommunicated"));
            return true;
        }

        religion.excommunicateNation(nation.getNationName());
        religionManager.saveReligion(religion);
        sender.sendMessage(TextColors.GREEN + msg("religion_nation_excommunicated", nation.getNationName(), religion.getReligionName()));
        return true;
    }

    private Player requirePlayer(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(TextColors.RED + msg("common_only_players"));
            return null;
        }
        return player;
    }

    private boolean hasNationAuthority(Player player, WDEnation nation) {
        try {
            Resident resident = TownyUniverse.getInstance().getResident(player.getUniqueId());
            Nation townyNation = TownyUniverse.getInstance().getNation(nation.getNationName());
            if (resident == null || townyNation == null) {
                return false;
            }

            if (nationManager.hasNationExecutiveAuthority(nation.getNationName(), player.getName())) {
                return true;
            }
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    private boolean hasTownAuthority(Player player, WDEtown town) {
        return hasDirectTownAuthority(player, town) || hasNationAuthorityOverTown(player, town);
    }

    private boolean hasDirectTownAuthority(Player player, WDEtown town) {
        try {
            Resident resident = TownyUniverse.getInstance().getResident(player.getUniqueId());
            if (resident == null || !resident.hasTown()) {
                return false;
            }

            Town playerTown = resident.getTown();
            if (playerTown.getName().equalsIgnoreCase(town.getTownName())) {
                if (town.getTownLeader() != null && town.getTownLeader().equalsIgnoreCase(player.getName())) {
                    return true;
                }
                return playerTown.getMayor() != null && playerTown.getMayor().getUUID().equals(player.getUniqueId());
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private boolean hasNationAuthorityOverTown(Player player, WDEtown town) {
        if (town == null || town.getNationName() == null || isNoneReligion(town.getNationName()) || "none".equalsIgnoreCase(town.getNationName())) {
            return false;
        }

        WDEnation nation = nationManager.getNation(town.getNationName());
        if (nation == null) {
            return false;
        }
        return hasNationAuthority(player, nation);
    }

    private boolean isValidReligionName(String religionName) {
        return religionName != null && religionName.matches("[\\p{L}\\p{N}_-]{2,24}");
    }

    private boolean isPontiff(Player player, WDEreligion religion) {
        return player != null && religion != null
                && religion.getGovernanceMode() != WDEreligion.GovernanceMode.SYNODAL
                && player.getUniqueId().equals(religion.getPontiffUuid());
    }

    private Resident resolveResident(String playerName) {
        try {
            return TownyUniverse.getInstance().getResident(playerName);
        } catch (Exception ignored) {
            return null;
        }
    }

    private Town resolveTown(String townName) {
        try {
            return TownyUniverse.getInstance().getTown(townName);
        } catch (Exception ignored) {
            return null;
        }
    }

    private Nation resolveNation(String nationName) {
        try {
            return TownyUniverse.getInstance().getNation(nationName);
        } catch (Exception ignored) {
            return null;
        }
    }

    private Town resolveResidentTown(Resident resident) {
        try {
            return resident != null && resident.hasTown() ? resident.getTown() : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    private String resolveNationReligion(WDEtown town) {
        if (town == null || town.getNationName() == null || town.getNationName().isBlank() || "none".equalsIgnoreCase(town.getNationName())) {
            return "None";
        }
        WDEnation nation = nationManager.getNation(town.getNationName());
        return nation == null ? "None" : normalizeReligionName(nation.getReligionName());
    }

    private boolean isAllowedForcedResidentReligion(String requestedReligion, String townReligion, String nationReligion) {
        String normalizedRequested = normalizeReligionName(requestedReligion);
        return matchesReligion(normalizedRequested, townReligion)
                || matchesReligion(normalizedRequested, nationReligion)
                || (isNoneReligion(normalizedRequested) && (isNoneReligion(townReligion) || isNoneReligion(nationReligion)));
    }

    private String formatAllowedForcedResidentReligions(String townReligion, String nationReligion) {
        List<String> allowed = new ArrayList<>();
        if (!isNoneReligion(townReligion)) {
            allowed.add(townReligion + "（城镇）");
        }
        if (!isNoneReligion(nationReligion) && allowed.stream().noneMatch(entry -> entry.startsWith(nationReligion + "（"))) {
            allowed.add(nationReligion + "（国家）");
        }
        if (allowed.isEmpty()) {
            allowed.add(msg("common_none"));
        }
        return String.join("、", allowed);
    }

    private boolean belongsToReligion(Resident resident, String religionName) {
        return matchesReligion(resolveResidentReligion(resident), religionName);
    }

    private String resolveResidentReligion(Resident resident) {
        if (resident == null) {
            return "None";
        }

        WDEresident wdeResident = residentManager.getOrCreateResident(resident.getUUID(), resident.getName());
        return normalizeReligionName(wdeResident.getReligionName());
    }

    private boolean matchesReligion(String currentReligion, String expectedReligion) {
        return !isNoneReligion(currentReligion) && currentReligion.equalsIgnoreCase(expectedReligion);
    }

    private String normalizeReligionName(String religionName) {
        return isNoneReligion(religionName) ? "None" : religionName;
    }

    private boolean isNoneReligion(String religionName) {
        return religionName == null || religionName.isBlank() || "none".equalsIgnoreCase(religionName);
    }

    private boolean isFirstReligionSelection(boolean religionChosen, String currentReligion, String targetReligion) {
        return !religionChosen && isNoneReligion(currentReligion) && !isNoneReligion(targetReligion);
    }

    private boolean requiresPaidConversion(boolean religionChosen, String currentReligion, String targetReligion) {
        return religionChosen && !isNoneReligion(targetReligion) && !matchesReligion(currentReligion, targetReligion);
    }

    private EconomyBridge.Charge applyPersonalConversionDiscount(EconomyBridge.Charge charge, double discount) {
        if (charge == null || !Double.isFinite(discount) || discount <= 0D) return charge;
        BigDecimal multiplier = BigDecimal.ONE.subtract(
                BigDecimal.valueOf(Math.max(0D, Math.min(1D, discount))));
        BigDecimal amount = charge.amount().multiply(multiplier)
                .setScale(2, java.math.RoundingMode.HALF_UP);
        return new EconomyBridge.Charge(amount, charge.currency());
    }

    public EconomyBridge.Charge getPlayerConversionCharge(Player player) {
        return applyIdeologicalAllianceDiscount(resolveResidentNationName(player),
                WorldDynamicsEngine.getInstance().getReligionPlayerConversionCostCharge());
    }

    public EconomyBridge.Charge getPlayerConversionCharge(Player player, String targetIdeology) {
        EconomyBridge.Charge cost = getPlayerConversionCharge(player);
        WorldDynamicsEngine plugin = WorldDynamicsEngine.getInstance();
        cost = plugin.getGoldenBullManager() == null ? cost
                : plugin.getGoldenBullManager().applyConversionDiscount(targetIdeology, cost);
        WDEresident resident = player == null ? null : residentManager.getResident(player.getUniqueId());
        double discount = resident == null ? 0D
                : resident.getConversionDiscountPercent(targetIdeology, System.currentTimeMillis());
        return applyPersonalConversionDiscount(cost, discount);
    }

    private EconomyBridge.Charge applyIdeologicalAllianceDiscount(String nationName, EconomyBridge.Charge baseCharge) {
        if (baseCharge == null || baseCharge.amount() == null || nationName == null || nationName.isBlank()) {
            return baseCharge;
        }

        com.thatguycy.worlddynamicsengine.manager.organization.OrgManager orgManager = WorldDynamicsEngine.getInstance().getOrgManager();
        if (orgManager == null) {
            return baseCharge;
        }

        double discountRate = orgManager.getIdeologicalAllianceConversionDiscountRate(nationName, nationManager);
        if (discountRate <= 0.0D) {
            return baseCharge;
        }

        BigDecimal multiplier = BigDecimal.ONE.subtract(BigDecimal.valueOf(discountRate));
        if (multiplier.compareTo(BigDecimal.ZERO) < 0) {
            multiplier = BigDecimal.ZERO;
        }

        BigDecimal discountedAmount = baseCharge.amount().multiply(multiplier).setScale(2, java.math.RoundingMode.HALF_UP);
        return new EconomyBridge.Charge(discountedAmount.max(BigDecimal.ZERO), baseCharge.currency());
    }

    private String resolveResidentNationName(Player player) {
        if (player == null) {
            return null;
        }

        try {
            Resident resident = TownyUniverse.getInstance().getResident(player.getUniqueId());
            if (resident == null || !resident.hasTown() || !resident.getTown().hasNation()) {
                return null;
            }
            return resident.getTown().getNation().getName();
        } catch (Exception ignored) {
            return null;
        }
    }

    private String resolveTownNationName(Town town) {
        if (town == null || !town.hasNation()) {
            return null;
        }

        try {
            Nation nation = town.getNation();
            return nation == null ? null : nation.getName();
        } catch (Exception ignored) {
            return null;
        }
    }

    private boolean withdrawGovernmentCharge(Government government, EconomyBridge.Charge charge, String reason) {
        return GovernmentTreasury.withdraw(government, charge, economyBridge,
                WorldDynamicsEngine.getInstance().getDefaultEconomyCurrency(), reason);
    }

    private String formatGovernmentCharge(EconomyBridge.Charge charge) {
        return GovernmentTreasury.format(charge, economyBridge,
                WorldDynamicsEngine.getInstance().getDefaultEconomyCurrency());
    }

    private String formatExcommunicatedPlayers(Map<String, String> players) {
        if (players == null || players.isEmpty()) {
            return msg("common_none");
        }
        return String.join(", ", new ArrayList<>(players.values()));
    }

    private String formatNameList(Iterable<String> values) {
        List<String> names = new ArrayList<>();
        for (String value : values) {
            names.add(value);
        }
        return names.isEmpty() ? msg("common_none") : String.join(", ", names);
    }

    private String formatMemeList(Iterable<String> values) {
        List<String> names = new ArrayList<>();
        for (String value : values) {
            if (religionManager.getMeme(value) != null) {
                names.add(religionManager.getMemeDisplayName(value));
            }
        }
        return names.isEmpty() ? msg("common_none") : String.join("、", names);
    }

    private String formatDoctrineList(WDEreligion religion) {
        List<String> values = new ArrayList<>();
        for (Map.Entry<String, String> entry : religionManager.getConfiguredDoctrineAttitudes(religion).entrySet()) {
            values.add(religionManager.getDoctrineDisplayName(entry.getKey()) + " -> "
                    + religionManager.getDoctrineAttitudeDisplayName(entry.getKey(), entry.getValue()));
        }
        return values.isEmpty() ? msg("common_none") : String.join("、", values);
    }

    private String formatTime(long timestamp) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date(timestamp));
    }

    private void broadcast(String key, Object... args) {
        Bukkit.broadcastMessage(TextColors.translateAlternateColorCodes('&', msg(key, args)));
    }

    private String msg(String key, Object... args) {
        return WorldDynamicsEngine.getInstance().formatLocaleMessage(key, args);
    }
}
