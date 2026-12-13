package com.thatguycy.worlddynamicsengine.command;

import com.palmergames.bukkit.towny.TownyUniverse;
import com.thatguycy.worlddynamicsengine.api.background.BackgroundSystem;
import com.thatguycy.worlddynamicsengine.manager.ideology.religion.ReligionManager;
import com.thatguycy.worlddynamicsengine.manager.organization.OrgManager;
import com.thatguycy.worlddynamicsengine.model.background.RoleBackgroundStage;
import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import com.thatguycy.worlddynamicsengine.command.admin.AdminTabCompleter;
import com.thatguycy.worlddynamicsengine.command.system.HelpCommand;

/**
 * 根据命令上下文补全国家、城镇、集团、意识形态和背景参数，并过滤受权限限制的入口。
 */
public class MyTabCompleter implements TabCompleter {

    private OrgManager orgManager;
    private ReligionManager religionManager;

    public MyTabCompleter(OrgManager orgManager, ReligionManager religionManager) {
        this.orgManager = orgManager;
        this.religionManager = religionManager;
    }
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        List<String> completions = new ArrayList<>();
        var home = sender instanceof Player player ? com.palmergames.bukkit.towny.TownyAPI.getInstance().getTown(player) : null;
        String actorNation = home == null || home.getNationOrNull() == null ? null : home.getNationOrNull().getName();
        List<String> onlinePlayerNames = Bukkit.getOnlinePlayers().stream()
                .map(Player::getName)
                .collect(Collectors.toList());

        if (cmd.getName().equalsIgnoreCase("wde")) {
            String rootArg = args.length > 0 ? args[0].toLowerCase() : "";
            if (args.length > 1 && !CommandPermissions.root(sender, rootArg)) return List.of();
            if (rootArg.equals("menu") && args.length > 1) return MenuCommand.complete(sender, args, orgManager);
            if (rootArg.equals("admin") && args.length > 1) return AdminTabCompleter.complete(sender, args);
            if (args.length == 3 && HelpCommand.supportsModule(rootArg)
                    && args[1].equalsIgnoreCase("help")) {
                int pages = HelpCommand.getModulePageCount(WorldDynamicsEngine.getInstance(), rootArg);
                for (int page = 1; page <= pages; page++) completions.add(String.valueOf(page));
            } else if (args.length == 1) {
                completions.add("help");
                completions.add("docs");
                if (CommandPermissions.root(sender, "debug")) completions.add("debug");
                if (CommandPermissions.root(sender, "reload")) completions.add("reload");
                if (CommandPermissions.anyAdmin(sender)) completions.add("admin");
                completions.add("background");
                completions.add("tasks");
                completions.add("menu");
                completions.add("honors");
                completions.add("inn");
                completions.add("rally");
                completions.add("war");
                completions.add("history");
                completions.add("town");
                completions.add("nation");
                completions.add("diplomacy");
                completions.add("gift");
                completions.add("alms");
                completions.add("contract");
                completions.add("org"); // Added 'org'
                completions.add("guild");
                completions.add("ideology");
                completions.add("mood");
                completions.add("health");
                // 按需添加更多一级选项
            } else if (rootArg.equals("guild")) {
                var guildManager = WorldDynamicsEngine.getInstance().getGuildManager();
                if (args.length == 2) {
                    completions.addAll(Arrays.asList("help", "list", "info", "menu", "create", "join",
                            "leave", "rename", "leader", "banner", "treasury", "order", "orders",
                            "employment", "contribute", "build", "skill"));
                } else if (args.length == 3) {
                    switch (args[1].toLowerCase(java.util.Locale.ROOT)) {
                        case "create" -> completions.addAll(guildManager.getTypeIds());
                        case "join" -> guildManager.getGuilds().forEach(guild ->
                                completions.add(guild.getGuildUuid().toString().substring(0, 8)));
                        case "leader" -> completions.addAll(onlinePlayerNames);
                        case "banner" -> completions.addAll(Arrays.asList("bind", "clear", "info"));
                        case "treasury" -> completions.addAll(Arrays.asList("balance", "deposit", "withdraw"));
                        case "order", "orders" -> completions.addAll(Arrays.asList("list", "create", "complete", "cancel"));
                        case "employment" -> completions.addAll(Arrays.asList("list", "cancel"));
                        case "contribute", "build" -> completions.addAll(Arrays.asList("1", "10"));
                        case "skill" -> completions.addAll(Arrays.asList("list", "upgrade"));
                    }
                } else if (args.length == 4) {
                    switch (args[1].toLowerCase(java.util.Locale.ROOT)) {
                        case "order", "orders" -> {
                            if (args[2].equalsIgnoreCase("list")) guildManager.getGuilds().forEach(guild ->
                                    completions.add(guild.getGuildUuid().toString().substring(0, 8)));
                            else if (args[2].equalsIgnoreCase("complete") || args[2].equalsIgnoreCase("cancel")) {
                                guildManager.getGuilds().forEach(guild -> guildManager
                                        .getOrders(guild.getGuildUuid(), true).forEach(order -> completions.add(order.getShortId())));
                            } else if (args[2].equalsIgnoreCase("create")) guildManager.getGuilds().forEach(guild ->
                                    completions.add(guild.getGuildUuid().toString().substring(0, 8)));
                        }
                        case "skill" -> {
                            if (args[2].equalsIgnoreCase("upgrade") && sender instanceof Player player) {
                                var guild = guildManager.getPlayerGuild(player.getUniqueId());
                                if (guild != null) completions.addAll(guildManager.skillIds(guild.getTypeId()));
                            }
                        }
                        case "employment" -> {
                            if (args[2].equalsIgnoreCase("cancel")) {
                                completions.addAll(Arrays.asList("nation", "town"));
                            }
                        }
                    }
                } else if (args.length == 5 && rootArg.equals("guild")
                        && args[1].equalsIgnoreCase("employment")
                        && args[2].equalsIgnoreCase("cancel")
                        && sender instanceof Player player) {
                    var guild = guildManager.getPlayerGuild(player.getUniqueId());
                    if (guild != null) {
                        String prefix = args[3].equalsIgnoreCase("nation") ? "nation:" : "town:";
                        guildManager.getActiveEmployments(guild.getGuildUuid()).stream()
                                .filter(entry -> entry.getKey().startsWith(prefix))
                                .map(entry -> entry.getKey().substring(prefix.length()))
                                .forEach(completions::add);
                    }
                } else if (args.length == 5 && args[1].equalsIgnoreCase("order")
                        && args[2].equalsIgnoreCase("create")) {
                    for (org.bukkit.Material material : org.bukkit.Material.values()) {
                        if (material.isItem() && !material.isAir()) completions.add(material.name());
                    }
                }
            } else if (rootArg.equals("gift")) {
                if (args.length == 2) completions.addAll(onlinePlayerNames);
                else if (args.length == 4 && WorldDynamicsEngine.getInstance().getEconomyBridge() != null) {
                    completions.addAll(WorldDynamicsEngine.getInstance().getEconomyBridge().currencies());
                }
            } else if (rootArg.equals("alms")) {
                if (args.length == 2) {
                    completions.addAll(onlinePlayerNames);
                    completions.addAll(Arrays.asList("accept", "reject"));
                } else if (args.length == 3 && args[1].equalsIgnoreCase("accept")
                        && sender instanceof Player player
                        && WorldDynamicsEngine.getInstance().getPlayerGiftManager() != null) {
                    completions.addAll(WorldDynamicsEngine.getInstance()
                            .getPlayerGiftManager().getPendingRequesters(player));
                } else if (args.length == 3 && args[1].equalsIgnoreCase("reject")
                        && sender instanceof Player player
                        && WorldDynamicsEngine.getInstance().getPlayerGiftManager() != null) {
                    completions.addAll(WorldDynamicsEngine.getInstance()
                            .getPlayerGiftManager().getPendingRequesters(player));
                } else if (args.length == 5 && args[1].equalsIgnoreCase("accept")
                        && WorldDynamicsEngine.getInstance().getEconomyBridge() != null) {
                    completions.addAll(WorldDynamicsEngine.getInstance().getEconomyBridge().currencies());
                }
            } else if (rootArg.equals("history")) {
                var history = WorldDynamicsEngine.getInstance().getNationHistoryManager();
                if (args.length == 2) completions.addAll(Arrays.asList(
                        "help", "list", "read", "txt", "book", "town", "ideology", "church"));
                else if (args.length >= 3 && args[1].equalsIgnoreCase("town")) {
                    var townHistory = WorldDynamicsEngine.getInstance().getTownHistoryManager();
                    if (args.length == 3) completions.addAll(Arrays.asList("list", "read", "txt", "book"));
                    else if (args.length == 4 && args[2].equalsIgnoreCase("list") && townHistory != null) {
                        int pages = Math.max(1, (townHistory.list().size() + 7) / 8);
                        for (int page = 1; page <= pages; page++) completions.add(String.valueOf(page));
                    } else if (args.length == 4
                            && List.of("read", "txt", "book").contains(args[2].toLowerCase(java.util.Locale.ROOT))
                            && townHistory != null) {
                        townHistory.list().forEach(book -> {
                            completions.add(book.id);
                            completions.add(townHistory.displayName(book));
                        });
                    }
                }
                else if (args.length >= 3
                        && (args[1].equalsIgnoreCase("ideology") || args[1].equalsIgnoreCase("church"))) {
                    boolean church = args[1].equalsIgnoreCase("church");
                    var ideologyHistory = WorldDynamicsEngine.getInstance().getIdeologyHistoryManager();
                    if (args.length == 3) completions.addAll(Arrays.asList("list", "read", "txt", "book"));
                    else if (args.length == 4 && args[2].equalsIgnoreCase("list") && ideologyHistory != null) {
                        int count = church ? ideologyHistory.churches().size() : ideologyHistory.ideologies().size();
                        int pages = Math.max(1, (count + 7) / 8);
                        for (int page = 1; page <= pages; page++) completions.add(String.valueOf(page));
                    } else if (args.length == 4
                            && List.of("read", "txt", "book").contains(args[2].toLowerCase(java.util.Locale.ROOT))
                            && ideologyHistory != null) {
                        if (church) {
                            ideologyHistory.churches().forEach(book -> {
                                completions.add(book.id);
                                completions.add(ideologyHistory.churchDisplayName(book));
                            });
                        } else {
                            ideologyHistory.ideologies().forEach(book -> {
                                completions.add(book.id);
                                completions.add(ideologyHistory.ideologyDisplayName(book));
                            });
                        }
                    }
                }
                else if (args.length == 3 && !args[1].equalsIgnoreCase("list")) {
                    history.list().forEach(book -> {
                        completions.add(book.id);
                        completions.add(history.displayName(book));
                    });
                }
            } else if (rootArg.equals("war")) {
                if (args.length == 2) completions.addAll(Arrays.asList("help", "menu", "focus", "declare", "surrender"));
                else if (args.length == 3) {
                    if ("focus".equalsIgnoreCase(args[1])) {
                        completions.add("clear");
                        if (sender instanceof Player player) {
                            int count = WorldDynamicsEngine.getInstance().getWarScoreboardManager()
                                    .getAvailableWars(player).size();
                            for (int i = 1; i <= count; i++) completions.add(String.valueOf(i));
                        }
                    } else if ("surrender".equalsIgnoreCase(args[1])) {
                        completions.add("town");
                    } else if ("declare".equalsIgnoreCase(args[1])) {
                        completions.addAll(Arrays.asList("nation", "town"));
                    }
                } else if (args.length == 4 && "declare".equalsIgnoreCase(args[1])) {
                    if ("town".equalsIgnoreCase(args[2])) {
                        if (actorNation != null) completions.add(actorNation);
                        completions.addAll(WorldDynamicsEngine.getInstance().getTownManager().getAllTowns().stream()
                                .map(com.thatguycy.worlddynamicsengine.model.WDEtown::getTownName).toList());
                    } else completions.addAll(WorldDynamicsEngine.getInstance().getNationManager().getAllNations().stream()
                            .map(com.thatguycy.worlddynamicsengine.model.WDEnation::getNationName).toList());
                } else if (args.length == 4 && "surrender".equalsIgnoreCase(args[1])
                        && "town".equalsIgnoreCase(args[2])) {
                    completions.addAll(WorldDynamicsEngine.getInstance().getTownManager().getAllTowns().stream()
                            .map(com.thatguycy.worlddynamicsengine.model.WDEtown::getTownName).toList());
                } else if (args.length == 5 && "declare".equalsIgnoreCase(args[1])) {
                    var targetTown = "town".equalsIgnoreCase(args[2])
                            ? com.palmergames.bukkit.towny.TownyAPI.getInstance().getTown(args[3]) : null;
                    String targetNation = "town".equalsIgnoreCase(args[2])
                            ? (targetTown == null || targetTown.getNationOrNull() == null ? null : targetTown.getNationOrNull().getName())
                            : args[3];
                    Arrays.stream(com.thatguycy.worlddynamicsengine.model.war.WarReason.values())
                            .filter(r -> !("town".equalsIgnoreCase(args[2]) && targetTown == null)
                                    || r == com.thatguycy.worlddynamicsengine.model.war.WarReason.INDEPENDENCE)
                            .filter(r -> !("town".equalsIgnoreCase(args[2]) && r == com.thatguycy.worlddynamicsengine.model.war.WarReason.DESTROY_THREAT))
                            .filter(r -> !("town".equalsIgnoreCase(args[2]) && r == com.thatguycy.worlddynamicsengine.model.war.WarReason.IMPERIAL_CONQUEST))
                            .filter(r -> WorldDynamicsEngine.getInstance().getWarStartJudge().warReasonFailure(r,
                                    r == com.thatguycy.worlddynamicsengine.model.war.WarReason.INDEPENDENCE
                                            && "town".equalsIgnoreCase(args[2]) && home != null ? "town:" + home.getName() : actorNation,
                                    r == com.thatguycy.worlddynamicsengine.model.war.WarReason.INDEPENDENCE
                                            && "town".equalsIgnoreCase(args[2]) ? args[3] : targetNation) == null)
                            .map(r -> r.name().toLowerCase(java.util.Locale.ROOT)).forEach(completions::add);
                } else if (args.length >= 6 && "declare".equalsIgnoreCase(args[1])
                        && "nation".equalsIgnoreCase(args[2])) {
                    var reason = com.thatguycy.worlddynamicsengine.model.war.WarReason.parse(args[4]);
                    if (reason != null && com.thatguycy.worlddynamicsengine.model.war.WarGoalType.forReason(reason)
                            == com.thatguycy.worlddynamicsengine.model.war.WarGoalType.CAPTURE_TOWN) {
                        completions.addAll(WorldDynamicsEngine.getInstance().getWarStartJudge().getWarGoalTownOptions(reason, actorNation, args[3]));
                    } else if (reason == com.thatguycy.worlddynamicsengine.model.war.WarReason.DESTROY_THREAT) {
                        completions.addAll(WorldDynamicsEngine.getInstance().getWarStartJudge().getThreatOrganizationOptions(args[3]));
                    }
                }
            } else if (rootArg.equals("help") && args.length == 2) {
                for (int page = 1; page <= HelpCommand.getPageCount(WorldDynamicsEngine.getInstance(), sender); page++) {
                    completions.add(String.valueOf(page));
                }
            } else if (rootArg.equals("contract")) {
                if (args.length == 2) {
                    completions.addAll(Arrays.asList("create", "resume", "inbox", "list", "view", "accept", "reject"));
                } else if (args.length == 3 && args[1].equalsIgnoreCase("create")) {
                    completions.addAll(Arrays.asList("player", "town", "nation"));
                } else if (args.length == 4 && args[1].equalsIgnoreCase("create")) {
                    switch (args[2].toLowerCase(java.util.Locale.ROOT)) {
                        case "player" -> completions.addAll(Arrays.asList("player", "town", "nation"));
                        case "town" -> completions.addAll(Arrays.asList("town", "nation"));
                        case "nation" -> completions.add("nation");
                    }
                } else if (args.length >= 3 && List.of("view", "accept", "reject").contains(args[1].toLowerCase(java.util.Locale.ROOT))) {
                    var manager = WorldDynamicsEngine.getInstance().getContractManager();
                    if (manager != null && sender instanceof Player player) manager.visibleTo(player)
                            .stream().map(contract -> contract.id).forEach(completions::add);
                } else if (args.length == 5 && args[1].equalsIgnoreCase("create")) {
                    String targetType = args[3].toLowerCase(java.util.Locale.ROOT);
                    if ("player".equals(targetType)) {
                        completions.addAll(TownyUniverse.getInstance().getResidents().stream()
                                .map(com.palmergames.bukkit.towny.object.Resident::getName).toList());
                    } else if ("town".equals(targetType)) {
                        completions.addAll(WorldDynamicsEngine.getInstance().getTownManager().getAllTowns().stream()
                                .map(com.thatguycy.worlddynamicsengine.model.WDEtown::getTownName).toList());
                    } else if ("nation".equals(targetType)) {
                        completions.addAll(WorldDynamicsEngine.getInstance().getNationManager().getAllNations().stream()
                                .map(com.thatguycy.worlddynamicsengine.model.WDEnation::getNationName).toList());
                    }
                }
            } else if (rootArg.equals("inn") && args.length == 2) {
                completions.addAll(Arrays.asList("help", "set"));
            } else if (rootArg.equals("rally") && args.length == 2) {
                completions.addAll(Arrays.asList("help", "nation", "town"));
            } else if (rootArg.equals("inn") && args.length == 3) {
                completions.addAll(Arrays.asList("10", "25", "50"));
            } else if (rootArg.equals("inn") && args.length == 4) {
                completions.add("default");
                completions.addAll(WorldDynamicsEngine.getInstance().getEconomyBridge().currencies());
            } else if (rootArg.equals("debug") && args.length == 2) {
                completions.addAll(Arrays.asList("balance", "craftengine", "realisticseasons"));
            } else if (rootArg.equals("background") && args.length == 2) {
                completions.addAll(Arrays.asList("help", "menu", "list", "info", "choose", "status"));
            } else if (rootArg.equals("background") && args.length == 3
                    && (args[1].equalsIgnoreCase("list") || args[1].equalsIgnoreCase("info") || args[1].equalsIgnoreCase("choose"))) {
                completions.addAll(Arrays.asList("childhood", "adulthood", "儿童时期", "成年时期"));
            } else if (rootArg.equals("background") && args.length == 4
                    && (args[1].equalsIgnoreCase("info") || args[1].equalsIgnoreCase("choose"))) {
                BackgroundSystem backgroundManager = WorldDynamicsEngine.getInstance().getBackgroundSystem();
                RoleBackgroundStage stage = RoleBackgroundStage.fromString(args[2]);
                if (backgroundManager != null && stage != null) {
                    completions.addAll(backgroundManager.getBackgroundIds(stage));
                }
            } else if (rootArg.equals("debug") && args.length == 3 && args[1].equalsIgnoreCase("balance")) {
                completions.addAll(onlinePlayerNames);
            } else if (rootArg.equals("debug") && args.length == 4 && args[1].equalsIgnoreCase("balance")) {
                completions.add("default");
                completions.addAll(WorldDynamicsEngine.getInstance().getCurrencyExchangeRates().keySet());
                if (WorldDynamicsEngine.getInstance().getEconomyBridge() != null) {
                    completions.addAll(WorldDynamicsEngine.getInstance().getEconomyBridge().currencies());
                }
            } else if (rootArg.equals("ideology") && args.length == 2) {
                completions.addAll(Arrays.asList("help", "menu", "create", "info", "list", "setplayer", "setnation", "settown", "setmemes", "abdicate", "action", "excommunicate", "treasury", "donate", "settithe", "governance", "cardinal", "bull", "vote", "church", "council", "ritual", "split", "banner"));
            } else if (rootArg.equals("ideology") && args.length == 3) {
                switch (args[1].toLowerCase()) {
                    case "banner":
                    case "info":
                    case "setmemes":
                    case "abdicate":
                    case "excommunicate":
                    case "treasury":
                    case "donate":
                    case "settithe":
                    case "governance":
                    case "cardinal":
                    case "bull":
                    case "vote":
                        completions.addAll(religionManager.getAllReligionNames());
                        break;
                    case "church":
                        completions.addAll(Arrays.asList("create", "list", "join", "leave", "abdicate", "disband", "treasury", "banner"));
                        break;
                    case "council":
                        completions.addAll(Arrays.asList("propose", "vote", "list"));
                        break;
                    case "ritual":
                        completions.addAll(Arrays.asList("list", "register", "start"));
                        break;
                    case "action":
                        completions.addAll(Arrays.asList("consecrate", "bless", "excommunicate"));
                        break;
                    case "split":
                        completions.addAll(religionManager.getAllReligionNames());
                        break;
                    case "setplayer":
                        completions.add("none");
                        completions.addAll(religionManager.getAllReligionNames());
                        completions.addAll(onlinePlayerNames);
                        break;
                    case "setnation":
                        TownyUniverse.getInstance().getNations().forEach(nation -> completions.add(nation.getName()));
                        break;
                    case "settown":
                        TownyUniverse.getInstance().getTowns().forEach(town -> completions.add(town.getName()));
                        break;
                }
            } else if (rootArg.equals("ideology") && args.length == 4) {
                if (args[1].equalsIgnoreCase("setnation") || args[1].equalsIgnoreCase("settown") || args[1].equalsIgnoreCase("setplayer")) {
                    completions.add("none");
                    completions.addAll(religionManager.getAllReligionNames());
                } else if (args[1].equalsIgnoreCase("setmemes")) {
                    completions.addAll(religionManager.getValidMemes());
                } else if (args[1].equalsIgnoreCase("abdicate")) {
                    completions.addAll(onlinePlayerNames);
                } else if (args[1].equalsIgnoreCase("excommunicate")) {
                    completions.addAll(Arrays.asList("player", "town", "nation"));
                } else if (args[1].equalsIgnoreCase("action")
                        && ("bless".equalsIgnoreCase(args[2])
                        || "excommunicate".equalsIgnoreCase(args[2]))) {
                    completions.addAll(onlinePlayerNames);
                } else if (args[1].equalsIgnoreCase("settithe")) {
                    completions.add("fixed");
                } else if (args[1].equalsIgnoreCase("governance")) {
                    completions.addAll(Arrays.asList("lifetime", "cardinal", "synodal"));
                } else if (args[1].equalsIgnoreCase("cardinal")) {
                    completions.addAll(Arrays.asList("appoint", "revoke"));
                } else if (args[1].equalsIgnoreCase("bull")) {
                    var goldenBulls = WorldDynamicsEngine.getInstance().getGoldenBullManager();
                    if (goldenBulls != null) completions.addAll(goldenBulls.getConfiguredBullIds());
                } else if (args[1].equalsIgnoreCase("vote")) {
                    completions.add("abstain");
                    TownyUniverse.getInstance().getResidents().forEach(resident -> completions.add(resident.getName()));
                } else if (args[1].equalsIgnoreCase("donate")) {
                    completions.addAll(Arrays.asList("100", "1000"));
                } else if (args[1].equalsIgnoreCase("banner")) {
                    completions.addAll(Arrays.asList("bind", "clear", "info"));
                } else if (args[1].equalsIgnoreCase("church")
                        && Arrays.asList("create", "list", "join", "leave", "abdicate", "disband", "treasury", "banner")
                                .contains(args[2].toLowerCase())
                        || args[1].equalsIgnoreCase("council")
                                && Arrays.asList("propose", "list").contains(args[2].toLowerCase())
                        || args[1].equalsIgnoreCase("ritual")
                                && Arrays.asList("list", "register", "start").contains(args[2].toLowerCase())
                        || args[1].equalsIgnoreCase("split")) {
                    completions.addAll(religionManager.getAllReligionNames());
                } else if (args[1].equalsIgnoreCase("council") && args[2].equalsIgnoreCase("vote")) {
                    religionManager.getAllReligionNames().forEach(name ->
                            WorldDynamicsEngine.getInstance().getIdeologyChurchManager()
                                    .getProposals(name, true)
                                    .stream()
                                    .filter(proposal -> proposal.isPending())
                                    .forEach(proposal -> completions.add(proposal.getProposalUuid().toString())));
                }
            } else if (rootArg.equals("ideology") && args.length == 5
                    && ((args[1].equalsIgnoreCase("council") && args[2].equalsIgnoreCase("propose"))
                            || (args[1].equalsIgnoreCase("council") && args[2].equalsIgnoreCase("vote"))
                            || (args[1].equalsIgnoreCase("church")
                                    && Arrays.asList("join", "treasury", "disband", "abdicate", "banner")
                                            .contains(args[2].toLowerCase()))
                            || args[1].equalsIgnoreCase("split"))) {
                if (args[1].equalsIgnoreCase("council") && args[2].equalsIgnoreCase("propose")) {
                    completions.addAll(Arrays.asList("memes", "doctrine", "tithe", "sanction", "lift", "appeal", "reform"));
                } else if (args[1].equalsIgnoreCase("council") && args[2].equalsIgnoreCase("vote")) {
                    completions.addAll(Arrays.asList("yes", "no"));
                } else if (args[1].equalsIgnoreCase("church")) {
                    String action = args[2].toLowerCase();
                    if (action.equals("join") || action.equals("treasury") || action.equals("disband")
                            || action.equals("abdicate") || action.equals("banner")) {
                        WorldDynamicsEngine.getInstance().getIdeologyChurchManager()
                                .getChurches(args[3]).stream().filter(church -> church.isActive())
                                .forEach(church -> completions.add(church.getChurchName()));
                    }
                } else if (args[1].equalsIgnoreCase("split")) {
                    WorldDynamicsEngine.getInstance().getIdeologyChurchManager()
                            .getChurches(args[3]).stream().filter(church -> church.isActive())
                            .forEach(church -> completions.add(church.getChurchName()));
                }
            } else if (rootArg.equals("ideology") && args.length == 5
                    && args[1].equalsIgnoreCase("ritual") && args[2].equalsIgnoreCase("register")) {
                if (WorldDynamicsEngine.getInstance().getIdeologyRitualManager() != null) {
                    completions.addAll(WorldDynamicsEngine.getInstance()
                            .getIdeologyRitualManager().getTemplateTokens());
                }
            } else if (rootArg.equals("ideology") && args.length >= 6 && args.length <= 21
                    && args[1].equalsIgnoreCase("ritual") && args[2].equalsIgnoreCase("start")) {
                completions.addAll(onlinePlayerNames);
            } else if (rootArg.equals("ideology") && args.length == 6
                    && args[1].equalsIgnoreCase("church") && args[2].equalsIgnoreCase("abdicate")) {
                TownyUniverse.getInstance().getResidents().forEach(resident -> completions.add(resident.getName()));
            } else if (rootArg.equals("ideology") && args.length == 6
                    && args[1].equalsIgnoreCase("church") && args[2].equalsIgnoreCase("treasury")) {
                completions.addAll(Arrays.asList("deposit", "withdraw"));
            } else if (rootArg.equals("ideology") && args.length == 6
                    && args[1].equalsIgnoreCase("church") && args[2].equalsIgnoreCase("banner")) {
                completions.addAll(Arrays.asList("bind", "clear", "info"));
            } else if (rootArg.equals("ideology") && args.length == 5 && args[1].equalsIgnoreCase("cardinal")) {
                TownyUniverse.getInstance().getResidents().forEach(resident -> completions.add(resident.getName()));
            } else if (rootArg.equals("ideology") && args.length == 5 && args[1].equalsIgnoreCase("settithe")) {
                completions.addAll(Arrays.asList("0", "100", "1000"));
            } else if (rootArg.equals("ideology") && args.length >= 5 && args.length <= 7 && args[1].equalsIgnoreCase("setmemes")) {
                completions.addAll(religionManager.getValidMemes());
            } else if (rootArg.equals("ideology") && args.length == 5 && args[1].equalsIgnoreCase("excommunicate")) {
                switch (args[3].toLowerCase()) {
                    case "player":
                        completions.addAll(onlinePlayerNames);
                        break;
                    case "town":
                        TownyUniverse.getInstance().getTowns().forEach(town -> completions.add(town.getName()));
                        break;
                    case "nation":
                        TownyUniverse.getInstance().getNations().forEach(nation -> completions.add(nation.getName()));
                        break;
                }
            } else if (args.length == 2 && args[0].equalsIgnoreCase("town")) {
                completions.addAll(Arrays.asList("help", "menu"));
                TownyUniverse.getInstance().getTowns().forEach(town -> completions.add(town.getName()));
            } else if (args[0].equalsIgnoreCase("town") && args.length == 3) {
                completions.addAll(Arrays.asList("menu", "banner", "setgovtype", "setleader", "nominateleader",
                        "voteleader", "setelectiondays", "setconscript", "setconscriptprivilege", "hireguild",
                        "fireguild"));
            } else if (args[0].equalsIgnoreCase("town") && args.length == 4) {
                switch (args[2].toLowerCase()) {
                    case "banner":
                        completions.addAll(Arrays.asList("bind", "clear", "info"));
                        break;
                    case "hireguild":
                    case "fireguild":
                        WorldDynamicsEngine.getInstance().getGuildManager().getGuilds().stream()
                                .filter(WorldDynamicsEngine.getInstance().getGuildManager()::isMercenaryGuild)
                                .forEach(guild -> completions.add(
                                        guild.getGuildUuid().toString().substring(0, 8)));
                        break;
                    case "setgovtype":
                        completions.addAll(WorldDynamicsEngine.getInstance().getValidTownGovernmentTypes());
                        completions.addAll(Arrays.asList("独裁", "共和"));
                        break;
                    case "setleader":
                    case "nominateleader":
                    case "setconscript":
                    case "setconscriptprivilege":
                        completions.addAll(onlinePlayerNames);
                        break;
                    case "voteleader":
                        com.thatguycy.worlddynamicsengine.model.WDEtown wdeTown = WorldDynamicsEngine.getInstance().getTownManager().getTown(args[1]);
                        if (wdeTown != null && "REPUBLIC".equalsIgnoreCase(wdeTown.getGovernmentType()) && !wdeTown.getTownLeaderCandidates().isEmpty()) {
                            completions.addAll(wdeTown.getTownLeaderCandidates());
                        } else {
                            completions.addAll(Arrays.asList("yes", "no"));
                        }
                        break;
                }
            } else if (args[0].equalsIgnoreCase("town") && args.length == 5) {
                switch (args[2].toLowerCase()) {
                    case "setconscript":
                        completions.addAll(Arrays.asList("enabled", "disabled", "启用", "禁用"));
                        break;
                    case "setconscriptprivilege":
                        completions.addAll(Arrays.asList("taxfree", "免税"));
                        break;
                }
            } else if (args[0].equalsIgnoreCase("town") && args.length == 6 && args[2].equalsIgnoreCase("setconscriptprivilege")) {
                completions.addAll(Arrays.asList("enabled", "disabled", "启用", "禁用"));
            } else if (args.length == 2 && args[0].equalsIgnoreCase("nation")) {
                completions.addAll(Arrays.asList("help", "menu"));
                TownyUniverse.getInstance().getNations().forEach(nation -> completions.add(nation.getName()));
            } else if (args[0].equalsIgnoreCase("nation") && args.length == 3) {
                completions.addAll(Arrays.asList("menu", "setgovtype", "setgovleader", "startelection", "addgovmember", "kickgovmember",
                        "appointposition", "dismissposition", "withdraw", "historyadd", "historyedit",
                        "appointarmycommander", "votearmycommander", "voteposition", "enlistarmymember", "dischargearmymember", "tpconscript", "tpchaircommander", "settowntax", "voteleader",
                        "adddiplomat", "removediplomat", "banner", "illegalguild", "hireguild", "fireguild"));
            } else if (args[0].equalsIgnoreCase("nation") && args.length == 5
                    && args[2].equalsIgnoreCase("illegalguild")) {
                completions.addAll(Arrays.asList("enabled", "disabled"));
            } else if (args[0].equalsIgnoreCase("nation") && args.length == 4) {
                switch (args[2].toLowerCase()) {
                    case "banner":
                        completions.addAll(Arrays.asList("bind", "clear", "info"));
                        break;
                    case "illegalguild":
                        WorldDynamicsEngine.getInstance().getGuildManager().getGuilds().forEach(guild ->
                                completions.add(guild.getGuildUuid().toString().substring(0, 8)));
                        break;
                    case "hireguild":
                    case "fireguild":
                        WorldDynamicsEngine.getInstance().getGuildManager().getGuilds().stream()
                                .filter(WorldDynamicsEngine.getInstance().getGuildManager()::isMercenaryGuild)
                                .forEach(guild -> completions.add(
                                        guild.getGuildUuid().toString().substring(0, 8)));
                        break;
                    case "setgovtype":
                        completions.addAll(WorldDynamicsEngine.getInstance().getValidGovernmentTypes());
                        completions.addAll(Arrays.asList("独裁", "民主", "贵族议会", "君主议会制"));
                        break;
                    case "voteleader":
                        com.thatguycy.worlddynamicsengine.model.WDEnation voteNation = WorldDynamicsEngine.getInstance().getNationManager().getNation(args[1]);
                        if (voteNation != null && "DEMOCRACY".equalsIgnoreCase(voteNation.getGovernmentType()) && !voteNation.getGovernmentLeaderCandidates().isEmpty()) {
                            completions.addAll(voteNation.getGovernmentLeaderCandidates());
                        } else {
                            completions.addAll(Arrays.asList("yes", "no"));
                        }
                        break;
                    case "votearmycommander":
                        com.thatguycy.worlddynamicsengine.model.WDEnation armyVoteNation = WorldDynamicsEngine.getInstance().getNationManager().getNation(args[1]);
                        if (armyVoteNation != null && "DEMOCRACY".equalsIgnoreCase(armyVoteNation.getGovernmentType()) && !armyVoteNation.getArmyCommanderCandidates().isEmpty()) {
                            completions.addAll(armyVoteNation.getArmyCommanderCandidates());
                        } else {
                            completions.addAll(Arrays.asList("yes", "no"));
                        }
                        break;
                    case "voteposition":
                        var votePositionNation = WorldDynamicsEngine.getInstance()
                                .getNationManager().getNation(args[1]);
                        var votePositions = WorldDynamicsEngine.getInstance().getGovernmentPositionRegistry();
                        if (votePositionNation != null && votePositions != null) {
                            votePositions.getPositions().stream()
                                    .filter(position -> WorldDynamicsEngine.getInstance().getNationManager()
                                            .getGovernmentPositionElectionCandidate(
                                                    votePositionNation, position.id()) != null)
                                    .forEach(position -> completions.add(position.id()));
                        }
                        break;
                    case "setgovleader":
                    case "addgovmember":
                    case "kickgovmember":
                    case "appointarmycommander":
                    case "enlistarmymember":
                    case "dischargearmymember":
                    case "tpconscript":
                    case "adddiplomat":
                    case "removediplomat":
                        completions.addAll(onlinePlayerNames);
                        break;
                    case "appointposition":
                        var registry = WorldDynamicsEngine.getInstance().getGovernmentPositionRegistry();
                        if (registry != null) {
                            registry.getPositions().forEach(position -> {
                                completions.add(position.id());
                                completions.add(position.displayName());
                            });
                        }
                        break;
                    case "dismissposition":
                        var positionRegistry = WorldDynamicsEngine.getInstance().getGovernmentPositionRegistry();
                        if (positionRegistry != null) {
                            positionRegistry.getPositions().forEach(position -> {
                                if (!positionRegistry.getMembers(args[1], position.id()).isEmpty()) {
                                    completions.add(position.id());
                                }
                            });
                        }
                        break;
                    case "settowntax":
                        TownyUniverse.getInstance().getTowns().forEach(town -> completions.add(town.getName()));
                        break;
                }
            } else if (args[0].equalsIgnoreCase("nation") && args.length == 5
                    && (args[2].equalsIgnoreCase("settowntax")
                            || args[2].equalsIgnoreCase("appointposition")
                            || args[2].equalsIgnoreCase("dismissposition")
                            || args[2].equalsIgnoreCase("voteposition"))) {
                if (args[2].equalsIgnoreCase("settowntax")) completions.addAll(Arrays.asList("fixed", "定额"));
                else if (args[2].equalsIgnoreCase("appointposition")) completions.addAll(onlinePlayerNames);
                else if (args[2].equalsIgnoreCase("voteposition")) completions.addAll(Arrays.asList("yes", "no", "是", "否"));
                else {
                    var registry = WorldDynamicsEngine.getInstance().getGovernmentPositionRegistry();
                    if (registry != null) completions.addAll(registry.getMembers(args[1], args[3]));
                }
            } else if (args[0].equalsIgnoreCase("diplomacy") && args.length == 2) {
                completions.addAll(Arrays.asList("help", "setrelation", "trading", "viewtrading", "relations", "visit", "letter", "letters", "readletter"));
            } else if (args[0].equalsIgnoreCase("diplomacy") && args.length == 3) {
                if (args[1].equalsIgnoreCase("setrelation") || args[1].equalsIgnoreCase("trading")) {
                    TownyUniverse.getInstance().getNations().forEach(nation -> completions.add(nation.getName()));
                } else if (args[1].equalsIgnoreCase("visit")) {
                    TownyUniverse.getInstance().getNations().forEach(nation -> completions.add(nation.getName()));
                } else if (args[1].equalsIgnoreCase("letter")) {
                    completions.add("resume");
                    TownyUniverse.getInstance().getNations().stream()
                            .filter(nation -> !nation.getName().equalsIgnoreCase(actorNation))
                            .forEach(nation -> completions.add(nation.getName()));
                } else if (args[1].equalsIgnoreCase("letters")) {
                    completions.add("1");
                }
            } else if (args[0].equalsIgnoreCase("diplomacy") && args.length == 4) {
                if (args[1].equalsIgnoreCase("setrelation")) {
                    completions.addAll(Arrays.asList("friendly", "neutral", "unfriendly"));
                } else if (args[1].equalsIgnoreCase("trading")) {
                    completions.addAll(Arrays.asList("enabled", "disabled"));
                } else if (args[1].equalsIgnoreCase("letter")) {
                    completions.addAll(Arrays.asList("insult", "notice", "request"));
                }
            } else if (args.length == 2 && args[0].equalsIgnoreCase("org")) {
                completions.addAll(Arrays.asList("help", "menu", "create", "dissolve", "applynation", "votejoin", "reviewjoin", "declarewar", "votewar", "sanction", "discount", "deposit", "withdraw", "leave", "grantindependence", "peacetreaty", "reviewtreaty", "promoteautonomy", "demoteautonomy", "setgarrison", "mobilizewar", "replaceleader", "demandtribute", "info"));
            } else if (args.length == 3 && args[0].equalsIgnoreCase("org")) {
                if (args[1].equalsIgnoreCase("peacetreaty") || args[1].equalsIgnoreCase("reviewtreaty")) completions.add("war");
                if (args[1].equalsIgnoreCase("discount")) {
                    orgManager.getAllOrganizations().stream()
                            .filter(orgManager::isTradeAlliance)
                            .map(com.thatguycy.worlddynamicsengine.model.WDEorg::getOrganizationName)
                            .forEach(completions::add);
                } else if (!args[1].equalsIgnoreCase("create")) {
                    try {
                        completions.addAll(orgManager.getAllOrganizationNames());
                    } catch (Exception ignored) {
                    }
                }
            } else if (args.length == 4 && args[0].equalsIgnoreCase("org")) {
                switch (args[1].toLowerCase()) {
                    case "create":
                        completions.addAll(WorldDynamicsEngine.getInstance().getValidOrganizationTypes());
                        completions.addAll(Arrays.asList("贸易联盟", "军事同盟", "主权帝国", "文化联盟"));
                        break;
                    case "votejoin":
                    case "reviewjoin":
                        try {
                            orgManager.getAllOrganizations().stream()
                                    .filter(org -> org.getOrganizationName().equalsIgnoreCase(args[2]))
                                    .findFirst()
                                    .ifPresent(org -> completions.addAll(org.getPendingNationApplications()));
                        } catch (Exception ignored) {
                        }
                        break;
                    case "declarewar":
                    case "sanction":
                    case "votewar":
                        TownyUniverse.getInstance().getNations().forEach(nation -> completions.add(nation.getName()));
                        break;
                    case "discount":
                        completions.addAll(Arrays.asList("propose", "vote"));
                        break;
                    case "grantindependence":
                        try {
                            orgManager.getAllOrganizations().stream()
                                    .filter(org -> org.getOrganizationName().equalsIgnoreCase(args[2]))
                                    .findFirst()
                                    .ifPresent(org -> WorldDynamicsEngine.getInstance().getWarManager().getActiveIndependenceWars(org)
                                            .forEach(war -> completions.add(war.getRebelNationName())));
                        } catch (Exception ignored) {
                        }
                        break;
                    case "peacetreaty":
                    case "reviewtreaty":
                        TownyUniverse.getInstance().getNations().forEach(nation -> completions.add(nation.getName()));
                        break;
                    case "demoteautonomy":
                    case "setgarrison":
                    case "mobilizewar":
                    case "replaceleader":
                    case "demandtribute":
                        try {
                            orgManager.getAllOrganizations().stream()
                                    .filter(org -> org.getOrganizationName().equalsIgnoreCase(args[2]))
                                    .findFirst()
                                    .ifPresent(org -> org.getMemberNationNames().stream()
                                            .filter(memberNation -> memberNation != null && !memberNation.equalsIgnoreCase(org.getChairmanNationName()))
                                            .forEach(completions::add));
                        } catch (Exception ignored) {
                        }
                        break;
                }
            } else if (args.length == 5 && args[0].equalsIgnoreCase("org")) {
                if (args[1].equalsIgnoreCase("declarewar")) {
                    Arrays.stream(com.thatguycy.worlddynamicsengine.model.war.WarReason.values())
                            .filter(r -> WorldDynamicsEngine.getInstance().getWarStartJudge().warReasonFailure(r, actorNation, args[3]) == null)
                            .map(r -> r.name().toLowerCase(java.util.Locale.ROOT)).forEach(completions::add);
                } else if (args[1].equalsIgnoreCase("votejoin")) {
                    completions.addAll(Arrays.asList("yes", "no"));
                } else if (args[1].equalsIgnoreCase("reviewjoin")) {
                    completions.addAll(Arrays.asList("accept", "reject"));
                } else if (args[1].equalsIgnoreCase("votewar")) {
                    completions.addAll(Arrays.asList("yes", "no"));
                } else if (args[1].equalsIgnoreCase("peacetreaty")) {
                    completions.addAll(Arrays.asList("demand", "surrender", "劝降", "投降"));
                } else if (args[1].equalsIgnoreCase("reviewtreaty")) {
                    completions.addAll(Arrays.asList("accept", "reject"));
                } else if (args[1].equalsIgnoreCase("sanction")) {
                    completions.addAll(Arrays.asList("enabled", "disabled"));
                } else if (args[1].equalsIgnoreCase("discount")) {
                    if (args[3].equalsIgnoreCase("vote")) {
                        completions.addAll(Arrays.asList("yes", "no"));
                    } else if (args[3].equalsIgnoreCase("propose")) {
                        completions.addAll(Arrays.asList("0", "5", "10", "25", "50", "95"));
                    }
                } else if (args[1].equalsIgnoreCase("setgarrison") || args[1].equalsIgnoreCase("mobilizewar")) {
                    completions.addAll(Arrays.asList("enabled", "disabled", "启用", "禁用"));
                } else if (args[1].equalsIgnoreCase("replaceleader")) {
                    try {
                        String nationName = args[3];
                        TownyUniverse.getInstance().getResidents().forEach(resident -> {
                            try {
                                if (resident.hasTown() && resident.getTown().hasNation() && resident.getTown().getNation().getName().equalsIgnoreCase(nationName)) {
                                    completions.add(resident.getName());
                                }
                            } catch (Exception ignored) {
                            }
                        });
                    } catch (Exception ignored) {
                    }
                }
            } else if (args.length >= 6 && args[0].equalsIgnoreCase("org")
                    && args[1].equalsIgnoreCase("declarewar")) {
                var reason = com.thatguycy.worlddynamicsengine.model.war.WarReason.parse(args[4]);
                if (reason != null && com.thatguycy.worlddynamicsengine.model.war.WarGoalType.forReason(reason)
                        == com.thatguycy.worlddynamicsengine.model.war.WarGoalType.CAPTURE_TOWN) {
                    completions.addAll(WorldDynamicsEngine.getInstance().getWarStartJudge().getWarGoalTownOptions(reason, actorNation, args[3]));
                } else if (reason == com.thatguycy.worlddynamicsengine.model.war.WarReason.DESTROY_THREAT) {
                    completions.addAll(WorldDynamicsEngine.getInstance().getWarStartJudge().getThreatOrganizationOptions(args[3]));
                }
            }
        }

        if (args.length == 6 && args[0].equalsIgnoreCase("org") && args[1].equalsIgnoreCase("peacetreaty")) {
            completions.add("forceVassalize");
        }
        if (args.length == 1) completions.removeIf(value -> !CommandPermissions.root(sender, value));
        String partial = args.length == 0 ? "" : args[args.length - 1].toLowerCase(java.util.Locale.ROOT);
        return completions.stream().filter(value -> value.toLowerCase(java.util.Locale.ROOT).startsWith(partial)).distinct().toList();
    }

}
