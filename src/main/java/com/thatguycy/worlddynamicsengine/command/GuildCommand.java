package com.thatguycy.worlddynamicsengine.command;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.manager.GuildManager;
import com.thatguycy.worlddynamicsengine.model.BannerDesign;
import com.thatguycy.worlddynamicsengine.model.WDEGuild;
import com.thatguycy.worlddynamicsengine.model.WDEGuildOrder;
import com.thatguycy.worlddynamicsengine.util.TextColors;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** 行会命令入口：会籍、旗帜、金库、订单和科技操作均委派给行会服务。 */
public final class GuildCommand implements CommandExecutor {
    private final WorldDynamicsEngine plugin;
    private final GuildManager guilds;

    public GuildCommand(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
        guilds = plugin.getGuildManager();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) return openMenu(sender);
        try {
            String action = args[1].toLowerCase(Locale.ROOT);
            return switch (action) {
                case "help" -> usage(sender);
                case "list" -> listGuilds(sender);
                case "info" -> showStatus(sender, args.length >= 3 ? args[2] : null);
                case "menu" -> openMenu(sender);
                case "create" -> create(sender, args);
                case "join" -> join(sender, args);
                case "leave" -> leave(sender);
                case "rename" -> rename(sender, args);
                case "leader" -> transferLeadership(sender, args);
                case "banner" -> banner(sender, args);
                case "treasury" -> treasury(sender, args);
                case "orders", "order" -> order(sender, args);
                case "employment" -> employment(sender, args);
                case "contribute" -> develop(sender, args, false);
                case "build" -> develop(sender, args, true);
                case "skill" -> skills(sender, args);
                default -> usage(sender);
            };
        } catch (IllegalArgumentException exception) {
            sender.sendMessage(TextColors.RED + errorMessage(exception.getMessage()));
            return true;
        } catch (IllegalStateException exception) {
            sender.sendMessage(TextColors.RED + errorMessage(exception.getMessage()));
            plugin.getLogger().warning("Guild command failed: " + exception.getMessage());
            return true;
        }
    }

    private boolean create(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) return error(sender, "common_only_players");
        if (args.length < 4) return usage(sender);
        String name = joinTail(args, 3);
        WDEGuild guild = guilds.createGuild(player, args[2].toLowerCase(Locale.ROOT), name);
        sender.sendMessage(TextColors.GREEN + plugin.formatLocaleMessage(
                "guild_created", guild.getName(), guild.getGuildUuid().toString().substring(0, 8)));
        return true;
    }

    private boolean join(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) return error(sender, "common_only_players");
        if (args.length < 3) return usage(sender);
        WDEGuild guild = guilds.joinGuild(player, joinTail(args, 2));
        sender.sendMessage(TextColors.GREEN + plugin.formatLocaleMessage("guild_joined", guild.getName()));
        return true;
    }

    private boolean leave(CommandSender sender) {
        if (!(sender instanceof Player player)) return error(sender, "common_only_players");
        guilds.leaveGuild(player);
        sender.sendMessage(TextColors.GREEN + plugin.getLocaleMessage("guild_left"));
        return true;
    }

    private boolean rename(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) return error(sender, "common_only_players");
        if (args.length < 3) return usage(sender);
        guilds.renameGuild(player, joinTail(args, 2));
        sender.sendMessage(TextColors.GREEN + plugin.getLocaleMessage("guild_renamed"));
        return true;
    }

    private boolean transferLeadership(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) return error(sender, "common_only_players");
        if (args.length < 3) return usage(sender);
        Player target = Bukkit.getPlayerExact(args[2]);
        if (target == null) return error(sender, "guild_error_leader_target");
        guilds.transferLeadership(player, target.getUniqueId());
        sender.sendMessage(TextColors.GREEN + plugin.formatLocaleMessage(
                "guild_leader_transferred", target.getName()));
        return true;
    }

    private boolean banner(CommandSender sender, String[] args) {
        if (args.length < 3) return usage(sender);
        if (!(sender instanceof Player player) && !args[2].equalsIgnoreCase("info")) {
            return error(sender, "common_only_players");
        }
        Player player = sender instanceof Player value ? value : null;
        WDEGuild guild = player == null ? null : guilds.getPlayerGuild(player.getUniqueId());
        if (guild == null && args[2].equalsIgnoreCase("info") && args.length >= 4) {
            guild = guilds.getGuild(joinTail(args, 3));
        }
        if (guild == null) return error(sender, "guild_error_not_member");

        switch (args[2].toLowerCase(Locale.ROOT)) {
            case "info", "show" -> {
                BannerDesign design = guild.getBanner();
                sender.sendMessage(design == null
                        ? plugin.formatLocaleMessage("guild_banner_none", guild.getName())
                        : plugin.formatLocaleMessage("guild_banner_info", guild.getName(),
                                design.baseColor().name(), design.patternCount(), BannerDesign.MAX_PATTERNS));
            }
            case "bind" -> {
                ItemStack held = player.getInventory().getItemInMainHand();
                try {
                    BannerDesign design = BannerDesign.capture(held);
                    guilds.setBanner(player, design);
                    sender.sendMessage(TextColors.GREEN + plugin.formatLocaleMessage(
                            "guild_banner_bound", design.baseColor().name(), design.patternCount()));
                } catch (BannerDesign.PatternLimitException exception) {
                    return error(sender, "banner_patterns_limit");
                } catch (IllegalArgumentException exception) {
                    return error(sender, "banner_invalid_item");
                }
            }
            case "clear" -> {
                guilds.setBanner(player, null);
                sender.sendMessage(TextColors.GREEN + plugin.getLocaleMessage("guild_banner_cleared"));
            }
            default -> usage(sender);
        }
        return true;
    }

    private boolean treasury(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) return error(sender, "common_only_players");
        WDEGuild guild = guilds.getPlayerGuild(player.getUniqueId());
        if (guild == null) return error(sender, "guild_error_not_member");
        if (args.length == 2 || args[2].equalsIgnoreCase("balance")) {
            sender.sendMessage(plugin.formatLocaleMessage("guild_treasury_balance", guild.getName(),
                    plugin.getEconomyBridge().format(guild.getTreasury())));
            return true;
        }
        if (args.length < 4) return usage(sender);
        BigDecimal amount = new BigDecimal(args[3]);
        BigDecimal balance = switch (args[2].toLowerCase(Locale.ROOT)) {
            case "deposit" -> guilds.deposit(player, amount);
            case "withdraw" -> guilds.withdraw(player, amount);
            default -> throw new IllegalArgumentException("invalid_action");
        };
        sender.sendMessage(TextColors.GREEN + plugin.formatLocaleMessage("guild_treasury_updated",
                plugin.getEconomyBridge().format(amount), plugin.getEconomyBridge().format(balance)));
        return true;
    }

    private boolean order(CommandSender sender, String[] args) {
        if (args.length < 3 || args[2].equalsIgnoreCase("list")) {
            String token = args.length >= 4 ? joinTail(args, 3) : null;
            WDEGuild guild = token == null && sender instanceof Player player
                    ? guilds.getPlayerGuild(player.getUniqueId()) : guilds.getGuild(token);
            if (guild == null) return error(sender, "guild_error_not_member");
            List<WDEGuildOrder> openOrders = guilds.getOrders(guild.getGuildUuid(), true);
            sender.sendMessage(plugin.formatLocaleMessage("guild_orders_title", guild.getName()));
            if (openOrders.isEmpty()) sender.sendMessage(plugin.getLocaleMessage("guild_orders_empty"));
            for (WDEGuildOrder order : openOrders) sendOrderLine(sender, order);
            return true;
        }
        if (!(sender instanceof Player player)) return error(sender, "common_only_players");
        return switch (args[2].toLowerCase(Locale.ROOT)) {
            case "create" -> createOrder(player, args);
            case "complete", "deliver" -> completeOrder(player, args);
            case "cancel" -> cancelOrder(player, args);
            default -> usage(sender);
        };
    }

    private boolean createOrder(Player player, String[] args) {
        if (args.length < 7) return usage(player);
        Material material = Material.matchMaterial(args[4]);
        if (material == null) throw new IllegalArgumentException("invalid_order");
        int amount = Integer.parseInt(args[5]);
        BigDecimal reward = new BigDecimal(args[6]);
        WDEGuildOrder order = guilds.createPlayerOrder(player, args[3], material, amount, reward);
        player.sendMessage(TextColors.GREEN + plugin.formatLocaleMessage(
                "guild_order_created", order.getShortId()));
        return true;
    }

    private boolean completeOrder(Player player, String[] args) {
        if (args.length < 4) return usage(player);
        WDEGuildOrder order = guilds.findOrder(args[3]);
        guilds.completeOrder(player, args[3]);
        player.sendMessage(TextColors.GREEN + plugin.formatLocaleMessage(
                "guild_order_completed", order == null ? args[3] : order.getShortId()));
        return true;
    }

    private boolean cancelOrder(Player player, String[] args) {
        if (args.length < 4) return usage(player);
        guilds.cancelOrder(player, args[3]);
        player.sendMessage(TextColors.GREEN + plugin.getLocaleMessage("guild_order_cancelled"));
        return true;
    }

    private boolean develop(CommandSender sender, String[] args, boolean useTreasury) {
        if (!(sender instanceof Player player)) return error(sender, "common_only_players");
        WDEGuild guild = guilds.getPlayerGuild(player.getUniqueId());
        if (guild == null) return error(sender, "guild_error_not_member");
        int count = parseContributionCount(args, 2);
        GuildManager.DevelopmentResult result = useTreasury
                ? guilds.buildWithTreasury(player, count)
                : guilds.donateForDevelopment(player, count);
        sendDevelopmentResult(player, result, useTreasury);
        return true;
    }

    private boolean skills(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) return error(sender, "common_only_players");
        WDEGuild guild = guilds.getPlayerGuild(player.getUniqueId());
        if (guild == null) return error(sender, "guild_error_not_member");
        if (args.length == 2 || args[2].equalsIgnoreCase("list")) {
            sender.sendMessage(plugin.formatLocaleMessage("guild_skill_title", guild.getName(),
                    guild.getLevel(), guild.getSkillPoints()));
            for (String id : guilds.skillIds(guild.getTypeId())) {
                String status = guild.hasSkill(id) ? "guild_skill_active"
                        : guilds.skillRequires(guild.getTypeId(), id)
                                && !guild.hasSkill(guilds.skillRequirement(guild.getTypeId(), id))
                                ? "guild_skill_locked" : "guild_skill_available";
                sender.sendMessage(plugin.formatLocaleMessage("guild_skill_line",
                        id, guilds.skillName(guild.getTypeId(), id),
                        guilds.skillCost(guild.getTypeId(), id),
                        plugin.getLocaleMessage(status),
                        guilds.skillDescription(guild.getTypeId(), id)));
            }
            return true;
        }
        if (args[2].equalsIgnoreCase("upgrade") && args.length >= 4) {
            guilds.upgradeSkill(player, args[3]);
            sender.sendMessage(TextColors.GREEN + plugin.formatLocaleMessage(
                    "guild_skill_upgraded", guilds.skillName(guild.getTypeId(), args[3])));
            return true;
        }
        return usage(sender);
    }

    private int parseContributionCount(String[] args, int index) {
        if (args.length <= index) return 1;
        if (args.length != index + 1) throw new IllegalArgumentException("invalid_contribution_count");
        try {
            int count = Integer.parseInt(args[index]);
            if (count == 1 || count == 10) return count;
        } catch (NumberFormatException ignored) {
            // Use the dedicated one-or-ten validation below.
        }
        throw new IllegalArgumentException("invalid_contribution_count");
    }

    private void sendDevelopmentResult(Player player, GuildManager.DevelopmentResult result,
                                       boolean fromTreasury) {
        player.sendMessage(plugin.formatLocaleMessage(fromTreasury
                        ? "guild_build_result" : "guild_contribution_result",
                plugin.getEconomyBridge().format(result.cost()),
                result.experience().toPlainString(),
                result.newLevel(),
                result.currentExperience().toPlainString(),
                result.experienceToNextLevel().toPlainString(),
                result.skillPoints()));
        if (result.criticalHits() > 0) {
            player.sendMessage(plugin.formatLocaleMessage(
                    "guild_development_critical", result.criticalHits()));
        }
        if (result.levelsGained() > 0) {
            player.sendMessage(plugin.formatLocaleMessage(
                    "guild_development_level_up", result.levelsGained()));
        }
    }

    private boolean employment(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) return error(sender, "common_only_players");
        WDEGuild guild = guilds.getPlayerGuild(player.getUniqueId());
        if (guild == null) return error(sender, "guild_error_not_member");
        if (args.length == 2 || args[2].equalsIgnoreCase("list")) {
            sender.sendMessage(plugin.formatLocaleMessage("guild_employment_title", guild.getName()));
            List<java.util.Map.Entry<String, Long>> employments =
                    guilds.getActiveEmployments(guild.getGuildUuid());
            if (employments.isEmpty()) sender.sendMessage(plugin.getLocaleMessage("guild_employment_empty"));
            for (var employment : employments) {
                String[] parts = employment.getKey().split(":", 2);
                sender.sendMessage(plugin.formatLocaleMessage("guild_employment_line",
                        parts[0], parts.length > 1 ? parts[1] : employment.getKey(),
                        formatEmploymentExpiry(employment.getValue())));
            }
            return true;
        }
        if (args[2].equalsIgnoreCase("cancel") && args.length >= 5) {
            boolean national = switch (args[3].toLowerCase(Locale.ROOT)) {
                case "nation" -> true;
                case "town" -> false;
                default -> throw new IllegalArgumentException("invalid_employer");
            };
            guilds.endEmploymentByLeader(player, national, joinTail(args, 4));
            sender.sendMessage(TextColors.GREEN + plugin.getLocaleMessage("guild_employment_cancelled"));
            return true;
        }
        return usage(sender);
    }

    private static String formatEmploymentExpiry(long expiry) {
        return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm").format(new java.util.Date(expiry));
    }

    private boolean showStatus(CommandSender sender, String token) {
        WDEGuild guild;
        if (token != null) guild = guilds.getGuild(token);
        else if (sender instanceof Player player) guild = guilds.getPlayerGuild(player.getUniqueId());
        else guild = null;
        if (guild == null) {
            if (token != null) return error(sender, "guild_error_not_found");
            sender.sendMessage(plugin.getLocaleMessage("guild_not_member"));
            return listGuilds(sender);
        }
        sender.sendMessage(plugin.formatLocaleMessage("guild_info_header", guild.getName(),
                guilds.getTypeName(guild.getTypeId()), guild.getGuildUuid().toString().substring(0, 8)));
        sender.sendMessage(plugin.formatLocaleMessage("guild_info_members",
                guild.getMembers().size(), guild.getLeaderUuid()));
        sender.sendMessage(plugin.formatLocaleMessage("guild_info_treasury",
                plugin.getEconomyBridge().format(guild.getTreasury())));
        sender.sendMessage(plugin.formatLocaleMessage("guild_info_development",
                guild.getLevel(), guild.getExperience().toPlainString(),
                guilds.experienceRequiredForNextLevel(guild.getLevel()).toPlainString(),
                guild.getSkillPoints()));
        BannerDesign banner = guild.getBanner();
        if (banner != null) sender.sendMessage(plugin.formatLocaleMessage("guild_banner_info",
                guild.getName(), banner.baseColor().name(), banner.patternCount(), BannerDesign.MAX_PATTERNS));
        sender.sendMessage(plugin.getLocaleMessage("guild_info_hint"));
        return true;
    }

    private boolean openMenu(CommandSender sender) {
        if (!(sender instanceof Player player)) return error(sender, "common_only_players");
        plugin.getPlayerMenuManager().openGuildMenu(player);
        return true;
    }

    private boolean listGuilds(CommandSender sender) {
        List<WDEGuild> all = guilds.getGuilds();
        sender.sendMessage(plugin.getLocaleMessage("guild_list_title"));
        if (all.isEmpty()) sender.sendMessage(plugin.getLocaleMessage("guild_list_empty"));
        for (WDEGuild guild : all) {
            sender.sendMessage(plugin.formatLocaleMessage("guild_list_line",
                    guild.getGuildUuid().toString().substring(0, 8), guild.getName(),
                    guilds.getTypeName(guild.getTypeId()), guild.getMembers().size()));
        }
        return true;
    }

    private void sendOrderLine(CommandSender sender, WDEGuildOrder order) {
        sender.sendMessage(plugin.formatLocaleMessage("guild_order_line",
                order.getShortId(), order.getKind().name(), order.getAmount(), order.getMaterial(),
                plugin.getEconomyBridge().format(order.getReward()), order.getExperienceReward().toPlainString(),
                order.getPublisherName()));
    }

    private boolean usage(CommandSender sender) {
        sender.sendMessage(plugin.getLocaleMessage("guild_usage"));
        return true;
    }

    private boolean error(CommandSender sender, String key) {
        sender.sendMessage(TextColors.RED + plugin.getLocaleMessage(key));
        return true;
    }

    private String errorMessage(String code) {
        String key = switch (code == null ? "" : code) {
            case "already_member" -> "guild_error_already_member";
            case "invalid_type" -> "guild_error_invalid_type";
            case "name_taken" -> "guild_error_name_taken";
            case "invalid_name" -> "guild_error_invalid_name";
            case "not_member" -> "guild_error_not_member";
            case "leader_cannot_leave" -> "guild_error_leader_leave";
            case "leader_only" -> "guild_error_leader_only";
            case "leader_target_not_member" -> "guild_error_leader_target";
            case "guild_not_found" -> "guild_error_not_found";
            case "invalid_amount" -> "guild_error_invalid_amount";
            case "insufficient_personal_funds" -> "guild_error_insufficient_funds";
            case "insufficient_guild_treasury", "guild_treasury_insufficient" -> "guild_error_treasury_insufficient";
            case "wallet_payout_failed" -> "guild_error_payout";
            case "invalid_order" -> "guild_error_invalid_order";
            case "guild_order_board_full" -> "guild_error_order_board_full";
            case "guild_outlawed_in_nation" -> "guild_error_outlawed";
            case "conscript_cannot_join_mercenary" -> "guild_error_conscript_join";
            case "employment_not_active" -> "guild_employment_not_active";
            case "guild_employed_by_nation" -> "guild_error_outlaw_employment";
            case "invalid_guild_economy_config" -> "guild_error_invalid_config";
            case "invalid_employer" -> "guild_error_invalid_employer";
            case "invalid_contribution_count" -> "guild_error_invalid_contribution_count";
            case "invalid_guild_development_config" -> "guild_error_invalid_development_config";
            case "guild_development_storage_failed" -> "guild_error_development_storage";
            case "skill_unknown" -> "guild_error_skill_unknown";
            case "skill_unlocked" -> "guild_error_skill_unlocked";
            case "skill_prerequisite" -> "guild_error_skill_prerequisite";
            case "Insufficient skill points." -> "guild_error_skill_points";
            case "Insufficient guild treasury." -> "guild_error_treasury_insufficient";
            case "order_not_open" -> "guild_error_order_not_open";
            case "cannot_complete_own_order" -> "guild_error_own_order";
            case "missing_items" -> "guild_error_missing_items";
            case "cannot_cancel_order" -> "guild_error_cancel_order";
            case "order_refund_failed" -> "guild_error_refund";
            default -> "guild_error_generic";
        };
        return plugin.getLocaleMessage(key);
    }

    private static String joinTail(String[] args, int start) {
        return Arrays.stream(args, start, args.length).collect(Collectors.joining(" "));
    }
}
