package com.thatguycy.worlddynamicsengine.command.admin;

import com.thatguycy.worlddynamicsengine.manager.organization.WarManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.mood.MentalCollapseManager;
import com.palmergames.bukkit.towny.object.Resident;
import com.palmergames.bukkit.towny.TownyUniverse;
import com.thatguycy.worlddynamicsengine.command.CommandPermissions;
import com.thatguycy.worlddynamicsengine.events.EventManager;
import com.thatguycy.worlddynamicsengine.manager.organization.OrgManager;
import com.thatguycy.worlddynamicsengine.model.background.RoleBackgroundStage;
import com.thatguycy.worlddynamicsengine.model.organization.SovereignSubjectState;
import com.thatguycy.worlddynamicsengine.model.war.WarReason;
import com.thatguycy.worlddynamicsengine.model.WDEnation;
import com.thatguycy.worlddynamicsengine.model.WDEorg;
import com.thatguycy.worlddynamicsengine.model.WDEreligion;
import com.thatguycy.worlddynamicsengine.model.WDEresident;
import com.thatguycy.worlddynamicsengine.model.WDEtown;
import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import java.util.*;
import com.thatguycy.worlddynamicsengine.util.TextColors;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

/**
 * 统一处理管理员模块指令，执行动作权限、参数和确认校验，并记录操作结果。
 */
public final class AdminCommand implements CommandExecutor {
    /**
     * 描述管理员动作的模块、名称和参数格式，供帮助与补全共享。
     */
    public record Entry(String module, String action, String parameters) {
        public String usage() { return "/wde admin " + module + " " + action + " " + parameters; }
    }

    public static final List<Entry> ENTRIES = List.of(
            new Entry("system", "save", ""),
            new Entry("system", "reload", ""),
            new Entry("system", "sync", ""),
            new Entry("system", "module", "<gov|org|army|ideology|background|drops|inn> <enabled|disabled>"),
            new Entry("nation", "info", "<nation>"),
            new Entry("nation", "setgov", "<nation> <governmentType>"),
            new Entry("nation", "setleader", "<nation> <player>"),
            new Entry("nation", "setcommander", "<nation> <player|none>"),
            new Entry("nation", "govmember", "<nation> <player> <add|remove>"),
            new Entry("nation", "armymember", "<nation> <player> <add|remove>"),
            new Entry("nation", "diplomat", "<nation> <player> <enabled|disabled>"),
            new Entry("nation", "election", "<nation> <start|cancel|cancelarmy>"),
            new Entry("nation", "relation", "<nation> <target> <friendly|neutral|unfriendly>"),
            new Entry("nation", "trading", "<nation> <target> <enabled|disabled>"),
            new Entry("town", "info", "<town>"),
            new Entry("town", "setgov", "<town> <DICTATORSHIP|REPUBLIC>"),
            new Entry("town", "setleader", "<town> <player>"),
            new Entry("town", "conscript", "<town> <player> <enabled|disabled>"),
            new Entry("town", "taxfree", "<town> <player> <enabled|disabled>"),
            new Entry("town", "tax", "<town> <fixed> <amount>"),
            new Entry("town", "election", "<town> <start|cancel> [candidate]"),
            new Entry("town", "electiondays", "<town> <days>"),
            new Entry("town", "transfer", "<town> <nation> confirm"),
            new Entry("org", "info", "<org>"),
            new Entry("org", "create", "<name> <type> <chairmanNation>"),
            new Entry("org", "dissolve", "<org> confirm"),
            new Entry("org", "addnation", "<org> <nation>"),
            new Entry("org", "removenation", "<org> <nation> confirm"),
            new Entry("org", "chairman", "<org> <nation> confirm"),
            new Entry("org", "sanction", "<org> <nation> <enabled|disabled>"),
            new Entry("org", "subject", "<org> <nation> <tier|suppression|garrison|duty> <value>"),
            new Entry("org", "independence", "<org> <nation> confirm"),
            new Entry("war", "start", "<attackerNation> <defenderNation> <reason> confirm"),
            new Entry("war", "end", "<nation> <opponent> confirm"),
            new Entry("war", "score", "<nation> <opponent> <attackerScore> <defenderScore>"),
            new Entry("war", "independencestart", "<org> <subject> confirm"),
            new Entry("war", "independenceend", "<org> <subject> <SUCCESS|FAILURE|STALEMATE> confirm"),
            new Entry("war", "independencescore", "<org> <subject> <rebelScore> <empireScore>"),
            new Entry("war", "truce", "<nation> <opponent> <hours|0>"),
            new Entry("war", "reviewtreaty", "<org> <receiverNation> <opponent> <accept|reject> confirm"),
            new Entry("ideology", "collapse", "<player> <effect>"),
            new Entry("ideology", "moodclear", "<onlinePlayer> <all|mood|collapse|dehumanized|inspiration>"),
            new Entry("ideology", "create", "<name> <founderPlayer>"),
            new Entry("ideology", "delete", "<ideology> confirm"),
            new Entry("ideology", "leader", "<ideology> <player>"),
            new Entry("ideology", "assign", "<player|town|nation> <target> <ideology|none>"),
            new Entry("ideology", "firstfree", "<player|town|nation> <target> <enabled|disabled>"),
            new Entry("ideology", "memes", "<ideology> <meme1> [meme2] [meme3] [meme4]"),
            new Entry("ideology", "doctrine", "<ideology> <doctrine> <attitude>"),
            new Entry("background", "info", "<player>"),
            new Entry("background", "edit", "<communityId> confirm"),
            new Entry("background", "set", "<player> <role|childhood|adulthood> <id> confirm"),
            new Entry("background", "reset", "<player> <role|childhood|adulthood|all> confirm"),
            new Entry("economy", "orgbalance", "<org> <amount>"),
            new Entry("health", "add", "<onlinePlayer> <disease>"),
            new Entry("health", "remove", "<onlinePlayer> <disease>"),
            new Entry("event", "trigger", "<eventId> <town> [onlinePlayer]"),
            new Entry("event", "close", "<eventIdOrAll> <town> confirm")
    );

    private static final Map<String, String> CHINESE_HELP_PARAMETERS = Map.ofEntries(
            Map.entry("<nation>", "<国家>"),
            Map.entry("<player>", "<玩家>"),
            Map.entry("<onlinePlayer>", "<在线玩家>"),
            Map.entry("<disease>", "<疾病ID>"),
            Map.entry("<org>", "<集团>"),
            Map.entry("<town>", "<城镇>"),
            Map.entry("<target>", "<目标>"),
            Map.entry("<name>", "<名称>"),
            Map.entry("<founderPlayer>", "<创始玩家>"),
            Map.entry("<chairmanNation>", "<主席国>"),
            Map.entry("<attackerNation>", "<进攻国家>"),
            Map.entry("<defenderNation>", "<防守国家>"),
            Map.entry("<attackerScore>", "<进攻方分数>"),
            Map.entry("<defenderScore>", "<防守方分数>"),
            Map.entry("<empireScore>", "<帝国方分数>"),
            Map.entry("<rebelScore>", "<起义方分数>"),
            Map.entry("<opponent>", "<对方国家>"),
            Map.entry("<receiverNation>", "<接收国家>"),
            Map.entry("<subject>", "<附庸国>"),
            Map.entry("<amount>", "<金额>"),
            Map.entry("<days>", "<天数>"),
            Map.entry("<hours|0>", "<时长小时数|0>"),
            Map.entry("<id>", "<背景ID>"),
            Map.entry("<communityId>", "<已发布背景ID>"),
            Map.entry("<eventId>", "<事件ID>"),
            Map.entry("<eventIdOrAll>", "<事件ID|all>"),
            Map.entry("<ideology>", "<文化>"),
            Map.entry("<doctrine>", "<戒律ID>"),
            Map.entry("<attitude>", "<态度ID>"),
            Map.entry("<effect>", "<崩溃效果ID>"),
            Map.entry("<reason>", "<战争理由>"),
            Map.entry("<meme1>", "<模因1>"),
            Map.entry("<meme2>", "<模因2>"),
            Map.entry("<meme3>", "<模因3>"),
            Map.entry("<meme4>", "<模因4>"),
            Map.entry("[candidate]", "[候选人]"),
            Map.entry("[onlinePlayer]", "[在线玩家]"),
            Map.entry("[meme2]", "[模因2]"),
            Map.entry("[meme3]", "[模因3]"),
            Map.entry("[meme4]", "[模因4]"),
            Map.entry("<type>", "<集团类型>"),
            Map.entry("<value>", "<数值>"),
            Map.entry("<player|none>", "<玩家|none>"),
            Map.entry("<ideology|none>", "<文化|none>"),
            Map.entry("<player|town|nation>", "<目标类型: player|town|nation>"),
            Map.entry("<all|mood|collapse|dehumanized|inspiration>",
                    "<清理范围: all|mood|collapse|dehumanized|inspiration>"),
            Map.entry("<childhood|adulthood|all>", "<阶段: childhood|adulthood|all>"),
            Map.entry("<childhood|adulthood>", "<阶段: childhood|adulthood>"),
            Map.entry("<DICTATORSHIP|DEMOCRACY|NOBLE_COUNCIL>",
                    "<政体: DICTATORSHIP|DEMOCRACY|NOBLE_COUNCIL>"),
            Map.entry("<DICTATORSHIP|REPUBLIC>", "<政体: DICTATORSHIP|REPUBLIC>"),
            Map.entry("<enabled|disabled>", "<状态: enabled|disabled>"),
            Map.entry("<add|remove>", "<操作: add|remove>"),
            Map.entry("<fixed>", "<税制: fixed>"),
            Map.entry("<friendly|neutral|unfriendly>", "<关系: friendly|neutral|unfriendly>"),
            Map.entry("<accept|reject>", "<审核结果: accept|reject>"),
            Map.entry("<start|cancel|cancelarmy>", "<操作: start|cancel|cancelarmy>"),
            Map.entry("<start|cancel>", "<操作: start|cancel>"),
            Map.entry("<SUCCESS|FAILURE|STALEMATE>", "<结果: SUCCESS|FAILURE|STALEMATE>"),
            Map.entry("<tier|suppression|garrison|duty>", "<字段: tier|suppression|garrison|duty>"),
            Map.entry("<gov|org|army|ideology|background|drops|inn>",
                    "<模块: gov|org|army|ideology|background|drops|inn>"));

    private static final Map<String, String> CHINESE_HELP_DESCRIPTIONS = Map.ofEntries(
            Map.entry("system.save", "保存插件数据"),
            Map.entry("system.reload", "重载配置与运行状态"),
            Map.entry("system.sync", "同步 Towny 数据"),
            Map.entry("system.module", "启用或停用指定模块"),
            Map.entry("nation.info", "查看国家状态"),
            Map.entry("nation.setgov", "设置国家政体"),
            Map.entry("nation.setleader", "设置国家领袖"),
            Map.entry("nation.setcommander", "设置国家军队统帅"),
            Map.entry("nation.govmember", "增删国家治理成员"),
            Map.entry("nation.armymember", "增删国家军队成员"),
            Map.entry("nation.diplomat", "设置外交官权限"),
            Map.entry("nation.election", "管理国家选举"),
            Map.entry("nation.relation", "调整国家关系"),
            Map.entry("nation.trading", "设置国家间贸易"),
            Map.entry("town.info", "查看城镇状态"),
            Map.entry("town.setgov", "设置城镇政体"),
            Map.entry("town.setleader", "设置城镇领袖"),
            Map.entry("town.conscript", "设置玩家征召状态"),
            Map.entry("town.taxfree", "设置玩家免税状态"),
            Map.entry("town.tax", "设置城镇税率"),
            Map.entry("town.election", "管理城镇选举"),
            Map.entry("town.electiondays", "设置选举周期"),
            Map.entry("town.transfer", "转移城镇所属国家"),
            Map.entry("org.info", "查看集团状态"),
            Map.entry("org.create", "创建国家集团"),
            Map.entry("org.dissolve", "解散国家集团"),
            Map.entry("org.addnation", "将国家加入集团"),
            Map.entry("org.removenation", "将国家移出集团"),
            Map.entry("org.chairman", "设置集团主席国"),
            Map.entry("org.sanction", "设置集团制裁状态"),
            Map.entry("org.subject", "设置附庸国等级与义务"),
            Map.entry("org.independence", "授予附庸国独立"),
            Map.entry("war.start", "创建战争"),
            Map.entry("war.end", "结束战争"),
            Map.entry("war.score", "设置战争分数"),
            Map.entry("war.independencestart", "创建独立战争"),
            Map.entry("war.independenceend", "结算独立战争"),
            Map.entry("war.independencescore", "设置独立战争分数"),
            Map.entry("war.truce", "设置停战时长"),
            Map.entry("war.reviewtreaty", "审核和平条约"),
            Map.entry("ideology.collapse", "对玩家触发精神崩溃"),
            Map.entry("ideology.moodclear", "清理玩家心情或崩溃状态"),
            Map.entry("ideology.create", "创建文化"),
            Map.entry("ideology.delete", "删除文化"),
            Map.entry("ideology.leader", "设置文化领袖"),
            Map.entry("ideology.assign", "分配玩家、城镇或国家的信仰"),
            Map.entry("ideology.firstfree", "设置首次免费改信"),
            Map.entry("ideology.memes", "修改文化模因"),
            Map.entry("ideology.doctrine", "设置戒律态度"),
            Map.entry("background.info", "查看玩家背景"),
            Map.entry("background.edit", "编辑已发布的共享背景"),
            Map.entry("background.set", "设置玩家背景"),
            Map.entry("background.reset", "重置玩家背景"),
            Map.entry("economy.orgbalance", "设置集团余额"),
            Map.entry("health.add", "为在线玩家添加疾病记录"),
            Map.entry("health.remove", "移除在线玩家的疾病记录"),
            Map.entry("event.trigger", "强制触发随机事件，包括文本事件 mislead_enemies"),
            Map.entry("event.close", "强制关闭城镇内指定类型或全部正在进行的事件"));

    private final WorldDynamicsEngine plugin;
    private final AdminAuditLogger audit;

    public AdminCommand(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
        this.audit = new AdminAuditLogger(plugin.getLogger());
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!CommandPermissions.anyAdmin(sender)) {
            send(sender, "command_no_permission");
            audit.record(sender, args, "DENIED");
            return true;
        }
        if (args.length < 2 || args[1].equalsIgnoreCase("help")) {
            try {
                if (args.length > 3) throw new IllegalArgumentException();
                int page = args.length == 3 ? Integer.parseInt(args[2]) : 1;
                help(sender, page);
            } catch (IllegalArgumentException ex) { send(sender, "admin_invalid_argument"); }
            return true;
        }
        String module = args[1].toLowerCase(Locale.ROOT);
        if (!CommandPermissions.admin(sender, module)) {
            send(sender, "command_no_permission");
            audit.record(sender, args, "DENIED");
            return true;
        }
        try {
            require(args.length >= 3, "admin_invalid_argument");
            String action = args[2].toLowerCase(Locale.ROOT);
            require(ENTRIES.stream().anyMatch(e -> e.module().equals(module) && e.action().equals(action)), "admin_invalid_argument");
            audit.record(sender, args, "REQUESTED");
            switch (module) {
                case "system" -> system(action, args);
                case "nation" -> nation(sender, action, args);
                case "town" -> town(sender, action, args);
                case "org" -> organization(sender, action, args);
                case "war" -> war(action, args);
                case "ideology" -> ideology(action, args);
                case "background" -> background(sender, action, args);
                case "health" -> bodyCondition(sender, action, args);
                case "event" -> event(sender, action, args);
                case "economy" -> {
                    size(args, 5);
                    plugin.getOrgManager().setBalance(org(args[3]), number(args[4], Double.MAX_VALUE));
                }
                default -> throw new AdminFailure("admin_invalid_argument");
            }
            if (!action.equals("info") && !(module.equals("background") && action.equals("edit"))
                    && !module.equals("event")) {
                send(sender, "admin_success");
            }
            audit.record(sender, args, "SUCCESS");
        } catch (AdminFailure ex) {
            send(sender, ex.getMessage());
            audit.record(sender, args, "REJECTED " + ex.getMessage());
        } catch (IllegalArgumentException ex) {
            send(sender, "admin_invalid_argument");
            audit.record(sender, args, "INVALID_ARGUMENT");
        } catch (Exception ex) {
            send(sender, "admin_failed");
            plugin.getLogger().log(java.util.logging.Level.WARNING, "Admin operation failed", ex);
            audit.record(sender, args, "FAILED");
        }
        return true;
    }

    private void bodyCondition(CommandSender sender, String action, String[] args) {
        size(args, 5);
        Player target = org.bukkit.Bukkit.getPlayerExact(args[3]);
        require(target != null, "admin_not_found");
        var manager = plugin.getBodyConditionManager();
        require(manager != null, "admin_operation_blocked");
        boolean changed = action.equals("add")
                ? manager.addDisease(target.getUniqueId(), args[4])
                : manager.removeDisease(target.getUniqueId(), args[4]);
        require(changed, "admin_operation_blocked");
    }

    private void help(CommandSender sender, int page) {
        List<Entry> visible = ENTRIES.stream().filter(e -> CommandPermissions.admin(sender, e.module())).toList();
        int pages = Math.max(1, (visible.size() + 7) / 8);
        require(page >= 1 && page <= pages, "admin_invalid_argument");
        send(sender, "admin_help_header", page, pages);
        visible.stream().skip((page - 1L) * 8).limit(8)
                .forEach(entry -> {
                    String description = helpDescription(entry);
                    String suffix = description == null ? ""
                            : TextColors.WHITE + " - " + description;
                    sender.sendMessage(TextColors.YELLOW + helpUsage(entry) + suffix);
                });
        if (page < pages) sender.sendMessage(TextColors.AQUA + "/wde admin help " + (page + 1));
    }

    private String helpDescription(Entry entry) {
        if (plugin.userLang == null || !plugin.userLang.toLowerCase(Locale.ROOT).startsWith("zh")) return null;
        return CHINESE_HELP_DESCRIPTIONS.get(entry.module() + "." + entry.action());
    }

    private String helpUsage(Entry entry) {
        String usage = entry.usage();
        if (plugin.userLang == null || !plugin.userLang.toLowerCase(Locale.ROOT).startsWith("zh")) {
            return usage;
        }
        for (var parameter : CHINESE_HELP_PARAMETERS.entrySet()) {
            usage = usage.replace(parameter.getKey(), parameter.getValue());
        }
        return usage;
    }

    private void system(String action, String[] a) {
        if (action.equals("module")) {
            size(a, 5);
            boolean enabled = enabled(a[4]);
            String file;
            String key;
            switch (a[3].toLowerCase(Locale.ROOT)) {
                case "gov", "org", "army" -> { file = "config.yml"; key = a[3].toLowerCase(Locale.ROOT) + "Enabled"; }
                case "ideology" -> { file = "config/culture/settings.yml"; key = "religionEnabled"; }
                case "background" -> { file = "config/background/definitions.yml"; key = "enabled"; }
                case "drops" -> { file = "config/gameplay/drops.yml"; key = "playerDrops.enabled"; }
                case "inn" -> { file = "config/gameplay/inn.yml"; key = "enabled"; }
                default -> throw new AdminFailure("admin_invalid_argument");
            }
            if (file.equals("config.yml")) {
                plugin.reloadConfig();
                plugin.getConfig().set(key, enabled);
                plugin.saveConfig();
            } else {
                var target = new java.io.File(plugin.getDataFolder(), file);
                var config = new org.bukkit.configuration.file.YamlConfiguration();
                config.options().parseComments(true);
                try {
                    config.load(target);
                    config.set(key, enabled);
                    config.save(target);
                } catch (java.io.IOException | org.bukkit.configuration.InvalidConfigurationException ex) {
                    throw new AdminFailure("admin_failed");
                }
            }
            plugin.reloadPluginState();
            return;
        }
        size(a, 3);
        switch (action) {
            case "save" -> saveAll();
            case "reload" -> plugin.reloadPluginState();
            case "sync" -> {
                plugin.getTownManager().importExistingTownyTowns();
                plugin.getNationManager().importExistingTownyNations();
                plugin.getResidentManager().syncWithTowny();
                saveAll();
            }
            default -> throw new AdminFailure("admin_invalid_argument");
        }
    }

    private void event(CommandSender sender, String action, String[] a) {
        switch (action) {
            case "trigger" -> {
                require(a.length == 5 || a.length == 6, "admin_invalid_argument");
                Player target = null;
                if (a.length == 6) {
                    target = plugin.getServer().getOnlinePlayers().stream()
                            .filter(player -> player.getName().equalsIgnoreCase(a[5]))
                            .findFirst().orElse(null);
                    require(target != null, "admin_event_invalid_target");
                }
                EventManager.ForceEventResult result = plugin.getEventManager().forceEvent(
                        a[3], a[4], target);
                switch (result) {
                    case STARTED -> send(sender, "admin_event_started", a[3], a[4]);
                    case UNKNOWN_EVENT -> throw new AdminFailure("admin_event_unknown");
                    case INVALID_TOWN -> throw new AdminFailure("admin_event_invalid_town");
                    case TOWN_NOT_REGISTERED -> throw new AdminFailure("admin_event_town_not_registered");
                    case NO_ONLINE_PLAYERS -> throw new AdminFailure("admin_event_no_online_players");
                    case INVALID_TARGET -> throw new AdminFailure("admin_event_invalid_target");
                    case NO_ONLINE_MAYOR -> throw new AdminFailure("admin_event_no_online_mayor");
                    case INVALID_STRENGTH_FORMULA -> throw new AdminFailure("admin_event_invalid_strength_formula");
                    case START_FAILED -> throw new AdminFailure("admin_event_start_failed");
                    case FAILED -> throw new AdminFailure("admin_failed");
                }
            }
            case "close" -> {
                require(a.length == 6, "admin_invalid_argument");
                confirm(a[5]);
                EventManager.CloseEventsResult result = plugin.getEventManager().closeEvents(
                        a[3], a[4]);
                switch (result.status()) {
                    case CLOSED -> send(sender, "admin_event_closed", a[3], a[4], result.closedCount());
                    case UNKNOWN_EVENT -> throw new AdminFailure("admin_event_unknown");
                    case INVALID_TOWN -> throw new AdminFailure("admin_event_invalid_town");
                    case NO_ACTIVE_EVENTS -> throw new AdminFailure("admin_event_not_active");
                    case FAILED -> throw new AdminFailure("admin_failed");
                }
            }
            default -> throw new AdminFailure("admin_invalid_argument");
        }
    }

    private void nation(CommandSender sender, String action, String[] a) {
        require(a.length >= 4, "admin_invalid_argument");
        WDEnation n = nation(a[3]);
        switch (action) {
            case "info" -> {
                size(a, 4);
                send(sender, "admin_nation_info", n.getNationName(), n.getGovernmentType(), n.getGovernmentLeader(), n.getArmyCommander(), n.getReligionName());
                return;
            }
            case "setgov" -> {
                size(a, 5);
                String type = a[4].toUpperCase(Locale.ROOT);
                require(plugin.getValidGovernmentTypes().stream().anyMatch(valid -> valid.equalsIgnoreCase(type)), "admin_invalid_argument");
                require(!plugin.getNationManager().isNationRegimeLocked(n), "nation_regime_locked");
                if ("MONARCHIC_PARLIAMENT".equals(type)) {
                    int minimum = plugin.getGovernmentPositionRegistry() instanceof
                            com.thatguycy.worlddynamicsengine.manager.governance.GovernmentPositionRegistryImpl registry
                            ? registry.getParliamentMinimumMembers() : 3;
                    int members = plugin.getGovernmentPositionRegistry() == null ? 0
                            : plugin.getGovernmentPositionRegistry().getMembers(
                                    n.getNationName(), "parliamentarian").size();
                    require(members >= minimum, "admin_operation_blocked");
                }
                n.setGovernmentType(type); cancelNationElection(n); cancelArmyElection(n);
                plugin.getNationManager().cancelGovernmentPositionElections(n);
                n.setLastElectionAt(System.currentTimeMillis());
                n.setElectionIntervalDays(plugin.getNationManager().getDefaultNationElectionIntervalDays());
            }
            case "setleader" -> {
                size(a, 5);
                require(plugin.getNationManager().forceNationLeader(n, resident(a[4]).getName()), "admin_invalid_candidate");
                cancelNationElection(n);
                n.setLastElectionAt(System.currentTimeMillis());
            }
            case "setcommander" -> {
                size(a, 5);
                String name = none(a[4]) ? "None" : nationalResident(n, a[4]).getName();
                n.setArmyCommander(name); cancelArmyElection(n);
            }
            case "govmember", "armymember" -> {
                size(a, 6);
                boolean add = choice(a[5], "add", "remove");
                Resident target = resident(a[4]);
                if (add) nationalResident(n, target.getName());
                List<String> list = action.equals("govmember") ? n.getGovernmentMembers() : n.getArmyMembers();
                list.removeIf(name -> name.equalsIgnoreCase(target.getName()));
                if (add) list.add(target.getName());
            }
            case "diplomat" -> {
                size(a, 6);
                Resident target = nationalResident(n, a[4]);
                WDEresident data = plugin.getResidentManager().getOrCreateResident(target.getUUID(), target.getName());
                if (enabled(a[5])) data.addFlag("diplomat"); else data.removeFlag("diplomat");
                plugin.getResidentManager().saveResidents();
                if (plugin.getGovernmentPositionRegistry()
                        instanceof com.thatguycy.worlddynamicsengine.manager.governance.GovernmentPositionRegistryImpl positions) {
                    positions.refreshAllOnlinePermissions();
                }
            }
            case "election" -> {
                size(a, 5);
                switch (a[4].toLowerCase(Locale.ROOT)) {
                    case "start" -> {
                        require(n.getGovernmentType().equalsIgnoreCase("DEMOCRACY"), "admin_invalid_argument");
                        require(plugin.getNationManager().startEarlyDemocracyLeadershipElection(n, null), "admin_operation_blocked");
                    }
                    case "cancel" -> { cancelNationElection(n); n.setLastElectionAt(System.currentTimeMillis()); }
                    case "cancelarmy" -> cancelArmyElection(n);
                    default -> throw new AdminFailure("admin_invalid_argument");
                }
            }
            case "relation", "trading" -> {
                size(a, 6);
                WDEnation target = nation(a[4]);
                require(n != target, "admin_invalid_argument");
                if (action.equals("relation")) {
                    String relation = a[5].toLowerCase(Locale.ROOT);
                    require(List.of("friendly", "neutral", "unfriendly").contains(relation), "admin_invalid_argument");
                    n.setDiplomaticRelation(target.getNationName(), relation);
                } else n.setTradingStatus(target.getNationName(), enabled(a[5]));
            }
            default -> throw new AdminFailure("admin_invalid_argument");
        }
        plugin.getNationManager().saveNations();
    }

    private void town(CommandSender sender, String action, String[] a) {
        require(a.length >= 4, "admin_invalid_argument");
        WDEtown t = town(a[3]);
        switch (action) {
            case "info" -> {
                size(a, 4); send(sender, "admin_town_info", t.getTownName(), t.getGovernmentType(), t.getTownLeader(), t.getNationName(), t.getReligionName());
                return;
            }
            case "setgov" -> {
                size(a, 5); String type = a[4].toUpperCase(Locale.ROOT);
                require(List.of("DICTATORSHIP", "REPUBLIC").contains(type), "admin_invalid_argument");
                t.setGovernmentType(type); cancelTownElection(t); t.setLastElectionAt(System.currentTimeMillis());
                t.setElectionIntervalDays(plugin.getDefaultTownElectionIntervalDays());
            }
            case "setleader" -> {
                size(a, 5); Resident r = townResident(t, a[4]);
                String previous = t.getTownLeader();
                t.setTownLeader(r.getName());
                if (!plugin.getTownManager().applyTownLeaderToTowny(t)) {
                    t.setTownLeader(previous); throw new AdminFailure("admin_invalid_candidate");
                }
                cancelTownElection(t); t.setLastElectionAt(System.currentTimeMillis());
            }
            case "conscript", "taxfree" -> {
                size(a, 6);
                boolean enabled = enabled(a[5]);
                Resident r = enabled ? townResident(t, a[4]) : resident(a[4]);
                if (action.equals("conscript")) {
                    if (enabled) t.setConscript(r.getName(), t.isConscriptTaxExempt(r.getName())); else t.removeConscript(r.getName());
                } else {
                    require(t.isConscript(r.getName()), "admin_invalid_candidate");
                    t.setConscriptTaxExempt(r.getName(), enabled);
                }
            }
            case "tax" -> {
                size(a, 6); String type = a[4].toLowerCase(Locale.ROOT);
                require("fixed".equals(type), "admin_invalid_argument");
                require(plugin.getTownManager().configureResidentTax(t, type, number(a[5], Double.MAX_VALUE), true), "admin_operation_blocked");
            }
            case "electiondays" -> { size(a, 5); t.setElectionIntervalDays(integer(a[4], 1, 36500)); }
            case "election" -> {
                require(a.length >= 5, "admin_invalid_argument");
                if (a[4].equalsIgnoreCase("cancel")) {
                    size(a, 5); cancelTownElection(t); t.setLastElectionAt(System.currentTimeMillis());
                } else {
                    size(a, 6); require(a[4].equalsIgnoreCase("start") && t.getGovernmentType().equalsIgnoreCase("REPUBLIC"), "admin_invalid_argument");
                    plugin.getTownManager().startTownElection(t, townResident(t, a[5]).getName());
                }
            }
            case "transfer" -> {
                size(a, 6); confirm(a[5]);
                WDEnation destination = nation(a[4]);
                require(!plugin.getOrgManager().getWarManager().isNationInActiveWar(t.getNationName())
                        && !plugin.getOrgManager().getWarManager().isNationInActiveWar(destination.getNationName()), "admin_operation_blocked");
                require(plugin.getTownManager().transferTownToNation(t.getTownName(), destination.getNationName()), "admin_operation_blocked");
            }
            default -> throw new AdminFailure("admin_invalid_argument");
        }
        plugin.getTownManager().saveTowns();
    }

    private void organization(CommandSender sender, String action, String[] a) {
        var manager = plugin.getOrgManager();
        if (action.equals("create")) {
            size(a, 6); validName(a[3]);
            require(!manager.organizationExists(a[3]), "admin_operation_blocked");
            String type = a[4].toUpperCase(Locale.ROOT);
            require(List.of("TRADE_ALLIANCE", "MILITARY_ALLIANCE", "SOVEREIGN_EMPIRE", "IDEOLOGICAL_ALLIANCE").contains(type), "admin_invalid_argument");
            WDEnation chair = nation(a[5]);
            var towny = plugin.getNationManager().getTownyNation(chair.getNationName());
            require(towny != null && towny.getKing() != null, "admin_invalid_candidate");
            require(!type.equals("SOVEREIGN_EMPIRE") || manager.getSovereignEmpireByNation(chair.getNationName()) == null, "admin_operation_blocked");
            WDEorg created = new WDEorg(a[3], towny.getKing().getUUID(), chair.getNationName(), "None", type);
            if (type.equals("IDEOLOGICAL_ALLIANCE")) {
                require(!none(chair.getReligionName()), "admin_operation_blocked");
                created.setSetting("allianceIdeology", chair.getReligionName());
            }
            require(manager.addOrganization(created), "admin_operation_blocked");
            return;
        }
        require(a.length >= 4, "admin_invalid_argument");
        WDEorg o = org(a[3]);
        switch (action) {
            case "info" -> {
                size(a, 4); send(sender, "admin_org_info", o.getOrganizationName(), o.getOrganizationType(), o.getChairmanNationName(), String.join(", ", o.getMemberNationNames()), o.getBalance()); return;
            }
            case "dissolve" -> {
                size(a, 5); confirm(a[4]);
                require(o.getMemberNationNames().stream().noneMatch(manager.getWarManager()::isNationInActiveWar), "admin_operation_blocked");
                manager.removeOrganization(o);
            }
            case "addnation" -> {
                size(a, 5); WDEnation n = nation(a[4]);
                require(!manager.getWarManager().isNationInActiveWar(n.getNationName()), "admin_operation_blocked");
                require(!o.isSovereignEmpire() || manager.getSovereignEmpireByNation(n.getNationName()) == null, "admin_operation_blocked");
                require(manager.canNationJoinOrganization(o, n.getNationName(), plugin.getNationManager())
                        && manager.addMemberNation(o, n.getNationName()), "admin_operation_blocked");
            }
            case "removenation", "independence", "chairman" -> {
                size(a, 6); confirm(a[5]); WDEnation n = nation(a[4]);
                require(o.hasMemberNation(n.getNationName()), "admin_not_found");
                if (action.equals("chairman")) require(manager.adminSetChairman(o, n.getNationName()), "admin_operation_blocked");
                else {
                    require(!o.getChairmanNationName().equalsIgnoreCase(n.getNationName())
                            && !manager.getWarManager().isNationInActiveWar(n.getNationName()), "admin_operation_blocked");
                    if (action.equals("independence")) require(o.isSovereignEmpire(), "admin_invalid_argument");
                    manager.removeMemberNationAndAdjust(o, n.getNationName());
                }
            }
            case "sanction" -> {
                size(a, 6); require(manager.isTradeAlliance(o), "admin_invalid_argument");
                manager.setTradeSanction(o, nation(a[4]).getNationName(), enabled(a[5]));
            }
            case "subject" -> {
                size(a, 7); String field = a[5].toLowerCase(Locale.ROOT);
                String value = a[6];
                switch (field) {
                    case "tier" -> value = SovereignSubjectState.AutonomyTier.valueOf(value.toUpperCase(Locale.ROOT)).name();
                    case "suppression" -> value = String.valueOf(integer(value, 0, 100));
                    case "garrison", "duty" -> value = String.valueOf(enabled(value));
                    default -> throw new AdminFailure("admin_invalid_argument");
                }
                require(manager.adminSetSubject(o, nation(a[4]).getNationName(), field, value), "admin_operation_blocked");
            }
            default -> throw new AdminFailure("admin_invalid_argument");
        }
        manager.saveOrganizations();
    }

    private void war(String action, String[] a) {
        var manager = plugin.getOrgManager();
        switch (action) {
            case "start", "end" -> {
                size(a, action.equals("start") ? 7 : 6); confirm(a[a.length - 1]);
                String first = nation(a[3]).getNationName(), second = nation(a[4]).getNationName();
                require(!first.equalsIgnoreCase(second), "admin_invalid_argument");
                if (action.equals("end")) require(manager.getWarManager().adminEndMilitaryWar(first, second), "admin_not_found");
                else {
                    require(!manager.getWarManager().hasActiveWarBetween(first, second)
                            && !plugin.getNationManager().hasActiveWarTruce(first, second), "admin_operation_blocked");
                    var reason = com.thatguycy.worlddynamicsengine.model.war.WarReason.parse(a[5]);
                    require(manager.getWarManager().validWarReason(reason, second), "admin_invalid_argument");
                    require(manager.getWarManager().handleMilitaryAllianceWar(first, second, plugin.getNationManager(), reason)
                            .getHostilePairsApplied() > 0, "admin_operation_blocked");
                    manager.saveOrganizations();
                }
            }
            case "score" -> {
                size(a, 7); require(manager.getWarManager().adminSetMilitaryScores(nation(a[3]).getNationName(), nation(a[4]).getNationName(),
                        number(a[5], Double.MAX_VALUE), number(a[6], Double.MAX_VALUE)), "admin_not_found");
            }
            case "truce" -> {
                size(a, 6); WDEnation first = nation(a[3]), second = nation(a[4]);
                require(first != second, "admin_invalid_argument");
                double hours = number(a[5], 876000);
                plugin.getNationManager().setWarTruce(first.getNationName(), second.getNationName(),
                        hours == 0 ? 0 : System.currentTimeMillis() + (long) (hours * 3600000));
            }
            case "independencestart" -> {
                size(a, 6); confirm(a[5]); WDEorg o = org(a[3]); String subject = nation(a[4]).getNationName();
                require(manager.isSovereignSubjectNation(o, subject) && manager.getWarManager().startIndependenceWar(o, subject), "admin_operation_blocked");
            }
            case "independenceend" -> {
                size(a, 7); confirm(a[6]);
                require(manager.getWarManager().adminResolveIndependence(org(a[3]), nation(a[4]).getNationName(),
                        WarManager.IndependenceWarOutcome.valueOf(a[5].toUpperCase(Locale.ROOT))), "admin_not_found");
            }
            case "independencescore" -> {
                size(a, 7);
                require(manager.getWarManager().adminSetIndependenceScores(org(a[3]), nation(a[4]).getNationName(),
                        number(a[5], Double.MAX_VALUE), number(a[6], Double.MAX_VALUE)), "admin_not_found");
            }
            case "reviewtreaty" -> {
                size(a, 8); confirm(a[7]);
                var result = manager.getWarManager().reviewPeaceTreaty(org(a[3]), nation(a[4]).getNationName(), nation(a[5]).getNationName(),
                        choice(a[6], "accept", "reject"), plugin.getNationManager());
                require(result.getStatus() != WarManager.PeaceTreatyReviewResult.Status.INVALID, "admin_operation_blocked");
            }
            default -> throw new AdminFailure("admin_invalid_argument");
        }
    }

    private void ideology(String action, String[] a) {
        var manager = plugin.getReligionManager();
        switch (action) {
            case "collapse" -> {
                size(a, 5);
                var target = org.bukkit.Bukkit.getPlayerExact(a[3]);
                require(target != null, "admin_not_found");
                MentalCollapseManager collapseManager = plugin.getMentalCollapseManager();
                require(collapseManager != null, "admin_collapse_unavailable");
                MentalCollapseManager.ManualCollapseResult result =
                        collapseManager.triggerManualCollapseDetailed(target, a[4]);
                String failureKey = manualCollapseFailureKey(result);
                if (failureKey != null) throw new AdminFailure(failureKey);
            }
            case "moodclear" -> {
                size(a, 5);
                var target = org.bukkit.Bukkit.getPlayerExact(a[3]);
                require(target != null, "admin_not_found");
                WDEresident resident = plugin.getResidentManager().getResident(target.getUniqueId());
                require(resident != null, "admin_not_found");
                boolean wasDehumanized = resident.isDehumanized();
                switch (a[4].toLowerCase(Locale.ROOT)) {
                    case "all" -> {
                        if (plugin.getMentalCollapseManager() != null) {
                            plugin.getMentalCollapseManager().cancelCollapse(target);
                        }
                        if (plugin.getInspirationManager() != null) {
                            plugin.getInspirationManager().clearStretchInspiration(target);
                        }
                        resident.setDehumanized(false);
                        resident.clearMoodChanges();
                        resident.clearInspirationCharges();
                    }
                    case "mood" -> resident.clearMoodChanges();
                    case "collapse" -> {
                        if (plugin.getMentalCollapseManager() != null) {
                            plugin.getMentalCollapseManager().cancelCollapse(target);
                        }
                    }
                    case "dehumanized" -> resident.setDehumanized(false);
                    case "inspiration" -> {
                        if (plugin.getInspirationManager() != null) {
                            plugin.getInspirationManager().clearStretchInspiration(target);
                        }
                        resident.clearInspirationCharges();
                    }
                    default -> throw new AdminFailure("admin_invalid_argument");
                }
                if (wasDehumanized || resident.isDehumanized()) {
                    var nonhumanizationManager = plugin.getNonhumanizationMoodManager();
                    if (nonhumanizationManager != null) {
                        nonhumanizationManager.refreshResident(resident.getUserUUID());
                    }
                }
                plugin.getResidentManager().saveResident(resident);
            }
            case "create" -> {
                size(a, 5); validName(a[3]); Resident founder = resident(a[4]);
                require(!manager.religionExists(a[3]), "admin_operation_blocked");
                require(!manager.isReligionLeader(founder.getUUID()), "religion_leader_cannot_create");
                manager.addReligion(new WDEreligion(a[3], founder.getUUID(), founder.getName(), System.currentTimeMillis()));
                WDEresident founderData = plugin.getResidentManager()
                        .getOrCreateResident(founder.getUUID(), founder.getName());
                founderData.setReligionName(a[3]);
                founderData.setReligionChosen(true);
                plugin.getResidentManager().saveResidents();
                manager.onResidentIdeologyChanged(founder.getUUID());
                plugin.getIdeologyChurchManager().onResidentIdeologyChanged(founder.getUUID());
                broadcast("religion_broadcast_created", a[3], founder.getName());
            }
            case "delete" -> {
                size(a, 5); confirm(a[4]); WDEreligion r = religion(a[3]);
                manager.forceRemoveReligion(r);
            }
            case "leader" -> {
                size(a, 5); WDEreligion r = religion(a[3]); Resident player = resident(a[4]);
                require(manager.isEligibleNewLeader(r.getReligionName(), player.getUUID()),
                        "religion_target_not_same_faith_player");
                manager.restoreLeadership(r.getReligionName(), player.getUUID(), player.getName());
            }
            case "assign", "firstfree" -> {
                size(a, 6); String targetType = a[3].toLowerCase(Locale.ROOT);
                require(List.of("player", "town", "nation").contains(targetType), "admin_invalid_argument");
                String name = action.equals("assign") ? (none(a[5]) ? "None" : religion(a[5]).getReligionName()) : null;
                boolean chosen = action.equals("firstfree") ? !enabled(a[5]) : !none(name);
                switch (targetType) {
                    case "player" -> {
                        WDEresident r = playerData(a[4]);
                        if (name != null) {
                            require(name.equalsIgnoreCase(r.getReligionName())
                                    || plugin.getReligionManager().canLeaveLeadership(r.getUserUUID()),
                                    "religion_leader_no_successor");
                            require(!plugin.getIdeologyChurchManager().isChurchHead(r.getUserUUID())
                                    || name.equalsIgnoreCase(r.getReligionName()), "church_head_must_abdicate");
                            r.setReligionName(name);
                        }
                        if (!action.equals("assign") || chosen) r.setReligionChosen(chosen);
                        plugin.getResidentManager().saveResidents();
                        plugin.getReligionManager().onResidentIdeologyChanged(r.getUserUUID());
                        plugin.getIdeologyChurchManager().onResidentIdeologyChanged(r.getUserUUID());
                    }
                    case "town" -> {
                        WDEtown t = town(a[4]);
                        if (name != null) t.setReligionName(name);
                        if (!action.equals("assign") || chosen) t.setReligionChosen(chosen);
                        plugin.getTownManager().saveTowns();
                    }
                    case "nation" -> {
                        WDEnation n = nation(a[4]);
                        if (name != null) {
                            require(plugin.getOrgManager().getOrganizationsByNation(n.getNationName()).stream()
                                    .filter(plugin.getOrgManager()::isIdeologicalAlliance)
                                    .allMatch(o -> name.equalsIgnoreCase(plugin.getOrgManager().getIdeologicalAllianceIdeology(o))), "admin_in_use");
                            n.setReligionName(name);
                        }
                        if (!action.equals("assign") || chosen) n.setReligionChosen(chosen);
                        plugin.getNationManager().saveNations();
                    }
                    default -> throw new AdminFailure("admin_invalid_argument");
                }
            }
            case "memes" -> {
                require(a.length >= 5 && a.length <= 8, "admin_invalid_argument"); WDEreligion r = religion(a[3]);
                require(r.getGovernanceMode() != WDEreligion.GovernanceMode.SYNODAL, "admin_operation_blocked");
                require(!manager.isMemeModificationBlocked(r), "admin_operation_blocked");
                Set<String> selected = new LinkedHashSet<>();
                for (int i = 4; i < a.length; i++) {
                    require(manager.isValidMeme(a[i]), "admin_invalid_argument");
                    String meme = manager.normalizeMeme(a[i]);
                    require(manager.findExclusiveMemeConflict(meme, selected) == null, "admin_operation_blocked");
                    selected.add(meme);
                }
                r.setMemes(selected); manager.markMemeModified(r); manager.saveReligion(r);
                broadcast("religion_broadcast_memes_updated", r.getReligionName(), String.join("、", selected.stream()
                        .map(manager::getMemeDisplayName)
                        .toList()));
            }
            case "doctrine" -> {
                size(a, 6); WDEreligion r = religion(a[3]);
                require(r.getGovernanceMode() != WDEreligion.GovernanceMode.SYNODAL, "admin_operation_blocked");
                var doctrine = manager.getDoctrine(a[4]);
                require(doctrine != null, "admin_not_found");
                require(!manager.isDoctrineModificationBlocked(r, doctrine.getId()), "admin_operation_blocked");
                String attitude = doctrine.getAttitudes().keySet().stream()
                        .filter(id -> id.equalsIgnoreCase(a[5]) || id.equalsIgnoreCase(doctrine.getId() + "/" + a[5]))
                        .findFirst().orElse(null);
                require(attitude != null && manager.canUseDoctrineAttitude(r, doctrine.getId(), attitude), "admin_operation_blocked");
                manager.setDoctrineAttitude(r, doctrine.getId(), attitude);
                manager.markDoctrineModified(r, doctrine.getId());
                manager.saveReligion(r);
            }
            default -> throw new AdminFailure("admin_invalid_argument");
        }
    }

    private void background(CommandSender sender, String action, String[] a) {
        if (action.equals("edit")) {
            size(a, 5);
            confirm(a[4]);
            require(sender instanceof Player, "admin_background_edit_player_only");
            Player player = (Player) sender;
            require(plugin.getPlayerMenuManager() != null
                            && plugin.getPlayerMenuManager().openCommunityBackgroundAdminEditor(player, a[3]),
                    "admin_not_found");
            return;
        }
        require(a.length >= 4, "admin_invalid_argument"); WDEresident r = playerData(a[3]);
        if (action.equals("info")) {
            size(a, 4);
            plugin.getBackgroundSystem().hasCompletedSelection(r);
            String childhood = backgroundSummary(r, RoleBackgroundStage.CHILDHOOD);
            String adulthood = backgroundSummary(r, RoleBackgroundStage.ADULTHOOD);
            send(sender, "admin_background_info", r.getUsername(), childhood, adulthood);
            return;
        }
        if (action.equals("reset")) {
            size(a, 6); confirm(a[5]);
            switch (a[4].toLowerCase(Locale.ROOT)) {
                case "childhood" -> plugin.getBackgroundSystem().clearBackground(r, RoleBackgroundStage.CHILDHOOD);
                case "adulthood" -> plugin.getBackgroundSystem().clearBackground(r, RoleBackgroundStage.ADULTHOOD);
                case "role" -> plugin.getBackgroundSystem().clearRoleBackground(r);
                case "all" -> {
                    plugin.getBackgroundSystem().clearBackground(r, RoleBackgroundStage.CHILDHOOD);
                    plugin.getBackgroundSystem().clearBackground(r, RoleBackgroundStage.ADULTHOOD);
                    plugin.getBackgroundSystem().clearRoleBackground(r);
                }
                default -> throw new AdminFailure("admin_invalid_argument");
            }
        } else {
            size(a, 7); confirm(a[6]);
            if (a[4].equalsIgnoreCase("role")) {
                var definition = plugin.getBackgroundSystem().getRoleDefinition(a[5]);
                require(definition != null, "admin_not_found");
                require(plugin.getBackgroundSystem().assignRoleBackground(r, definition.getId()),
                        "admin_operation_blocked");
            } else {
                RoleBackgroundStage stage = RoleBackgroundStage.fromString(a[4]);
                var definition = stage == null ? null : plugin.getBackgroundSystem().getDefinition(stage, a[5]);
                require(stage != null && definition != null, "admin_not_found");
                if (stage == RoleBackgroundStage.ADULTHOOD) {
                    require(plugin.getBackgroundSystem().hasSelectedStage(r, RoleBackgroundStage.CHILDHOOD),
                            "admin_operation_blocked");
                }
                require(plugin.getBackgroundSystem().assignBackground(r, stage, definition.getId()),
                        "admin_operation_blocked");
            }
        }
        plugin.getResidentManager().saveResidents();
    }

    private String backgroundSummary(WDEresident resident, RoleBackgroundStage stage) {
        var selection = plugin.getBackgroundSystem().getSelection(resident, stage);
        String id = selection.id();
        if (id.isBlank()) return "none";
        String title = selection.title();
        StringBuilder summary = new StringBuilder(title.isBlank() ? id : title + " (" + id + ")");
        selection.skillPoints().forEach((skill, points) -> summary
                .append(" [").append(plugin.getBackgroundSystem().getSkillDisplayName(null, skill))
                .append(": ").append(points).append(']'));
        return summary.toString();
    }

    private void saveAll() {
        plugin.getTownManager().saveTowns(); plugin.getNationManager().saveNations();
        plugin.getResidentManager().saveResidents(); plugin.getOrgManager().saveOrganizations();
        plugin.getReligionManager().saveReligions();
    }

    private WDEnation nation(String name) {
        WDEnation n = plugin.getNationManager().getAllNations().stream().filter(v -> v.getNationName().equalsIgnoreCase(name)).findFirst().orElse(null);
        require(n != null && plugin.getNationManager().getTownyNation(n.getNationName()) != null, "admin_not_found"); return n;
    }
    private WDEtown town(String name) {
        WDEtown t = plugin.getTownManager().getAllTowns().stream().filter(v -> v.getTownName().equalsIgnoreCase(name)).findFirst().orElse(null);
        require(t != null, "admin_not_found"); return t;
    }
    private WDEorg org(String name) {
        WDEorg o = plugin.getOrgManager().getAllOrganizations().stream().filter(v -> v.getOrganizationName().equalsIgnoreCase(name)).findFirst().orElse(null);
        require(o != null, "admin_not_found"); return o;
    }
    private WDEreligion religion(String name) {
        WDEreligion r = plugin.getReligionManager().getReligion(name);
        require(r != null, "admin_not_found"); return r;
    }
    private Resident resident(String name) {
        Resident r = TownyUniverse.getInstance().getResidents().stream()
                .filter(v -> v.getName().equalsIgnoreCase(name) || v.getUUID().toString().equalsIgnoreCase(name)).findFirst().orElse(null);
        require(r != null, "admin_not_found"); return r;
    }
    private WDEresident playerData(String name) {
        WDEresident data = plugin.getResidentManager().getAllResidents().stream()
                .filter(v -> v.getUsername().equalsIgnoreCase(name) || v.getUserUUID().toString().equalsIgnoreCase(name)).findFirst().orElse(null);
        if (data != null) return data;
        Resident r = resident(name);
        return plugin.getResidentManager().getOrCreateResident(r.getUUID(), r.getName());
    }
    private Resident nationalResident(WDEnation n, String name) {
        Resident r = resident(name);
        require(plugin.getNationManager().isNationResidentCandidate(n, r.getName()), "admin_invalid_candidate"); return r;
    }
    private Resident townResident(WDEtown t, String name) {
        Resident r = resident(name);
        require(plugin.getTownManager().isTownResident(t.getTownName(), r.getUUID()), "admin_invalid_candidate"); return r;
    }
    private void cancelNationElection(WDEnation n) {
        n.setPendingGovernmentLeader("None"); n.getGovernmentLeaderVotes().clear();
        n.getGovernmentLeaderCandidates().clear(); n.getGovernmentLeaderBallots().clear(); n.setElectionEndAt(0);
    }
    private void cancelArmyElection(WDEnation n) {
        n.setPendingArmyCommander("None"); n.getArmyCommanderVotes().clear();
        n.getArmyCommanderCandidates().clear(); n.getArmyCommanderBallots().clear(); n.setArmyElectionEndAt(0);
    }
    private void cancelTownElection(WDEtown t) {
        t.setPendingTownLeader("None"); t.getTownLeaderVotes().clear();
        t.getTownLeaderCandidates().clear(); t.getTownLeaderBallots().clear(); t.setElectionEndAt(0);
    }
    private boolean none(String value) { return value == null || value.equalsIgnoreCase("none"); }
    private boolean enabled(String value) {
        if (value.equalsIgnoreCase("enabled") || value.equalsIgnoreCase("true")) return true;
        if (value.equalsIgnoreCase("disabled") || value.equalsIgnoreCase("false")) return false;
        throw new AdminFailure("admin_invalid_argument");
    }
    private boolean choice(String value, String yes, String no) {
        require(value.equalsIgnoreCase(yes) || value.equalsIgnoreCase(no), "admin_invalid_argument");
        return value.equalsIgnoreCase(yes);
    }
    private double number(String value, double max) {
        double n = Double.parseDouble(value);
        require(Double.isFinite(n) && n >= 0 && n <= max, "admin_invalid_argument"); return n;
    }
    private int integer(String value, int min, int max) {
        int n = Integer.parseInt(value); require(n >= min && n <= max, "admin_invalid_argument"); return n;
    }
    private void validName(String name) { require(name.matches("[\\p{L}\\p{N}_-]{2,24}") && !none(name), "admin_invalid_argument"); }
    private void size(String[] a, int length) { require(a.length == length, "admin_invalid_argument"); }
    private void confirm(String value) { require(value.equalsIgnoreCase("confirm"), "admin_confirmation_required"); }
    private void require(boolean condition, String key) { if (!condition) throw new AdminFailure(key); }

    static String manualCollapseFailureKey(MentalCollapseManager.ManualCollapseResult result) {
        return switch (result) {
            case STARTED -> null;
            case CULTURE_DISABLED -> "admin_collapse_culture_disabled";
            case PLAYER_OFFLINE -> "admin_collapse_player_offline";
            case RESIDENT_NOT_FOUND -> "admin_collapse_resident_not_found";
            case UNKNOWN_EFFECT -> "admin_collapse_unknown_effect";
            case EFFECT_DISABLED -> "admin_collapse_effect_disabled";
            case ALREADY_ACTIVE -> "admin_collapse_already_active";
            case NO_ELIGIBLE_FOOD -> "admin_collapse_no_eligible_food";
            case DEHUMANIZATION_REQUIRED -> "admin_collapse_dehumanization_required";
            case START_FAILED -> "admin_collapse_start_failed";
        };
    }

    private void send(CommandSender sender, String key, Object... values) {
        sender.sendMessage(TextColors.translateAlternateColorCodes('&', plugin.formatLocaleMessage(key, values)));
    }
    private void broadcast(String key, Object... values) {
        org.bukkit.Bukkit.broadcastMessage(TextColors.translateAlternateColorCodes('&', plugin.formatLocaleMessage(key, values)));
    }
    /**
     * 在管理员命令内部携带可展示的校验失败原因，不把业务拒绝视为服务端故障。
     */
    private static final class AdminFailure extends RuntimeException {
        private AdminFailure(String key) { super(key); }
    }
}
