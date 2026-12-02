package com.thatguycy.worlddynamicsengine.manager.war;

import com.palmergames.bukkit.towny.TownyAPI;
import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.manager.organization.WarManager;
import com.thatguycy.worlddynamicsengine.model.WDEresident;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import com.thatguycy.worlddynamicsengine.util.TextColors;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scheduler.BukkitTask;

/** 为参战玩家刷新当前专注战争的侧边计分板，并处理多场战争间的专注切换。 */
public final class WarScoreboardManager {
    private static final String OBJECTIVE_ID = "wde_war_focus";
    private final WorldDynamicsEngine plugin;
    private final WarManager wars;
    private final Map<UUID, Scoreboard> scoreboards = new LinkedHashMap<>();
    private BukkitTask task;

    public WarScoreboardManager(WorldDynamicsEngine plugin) {
        this(plugin, plugin.getOrgManager().getWarManager());
    }

    public WarScoreboardManager(WorldDynamicsEngine plugin, WarManager wars) {
        this.plugin = plugin;
        this.wars = wars;
    }

    public void start() {
        if (task != null) {
            return;
        }
        task = plugin.getServer().getScheduler().runTaskTimer(plugin, this::refreshAll, 20L, 20L);
    }

    public void clearAll() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            clearPlayer(player);
        }
        scoreboards.clear();
    }

    public void refreshPlayer(Player player) {
        if (player == null || !player.isOnline()) {
            return;
        }
        FocusContext context = resolveContext(player, true);
        if (context == null || context.details() == null) {
            clearPlayer(player);
            return;
        }
        applySidebar(player, context.details());
    }

    public String getFocusedWarKey(Player player) {
        if (player == null) {
            return "";
        }
        return plugin.getResidentManager().getOrCreateResident(player.getUniqueId(), player.getName()).getFocusedWarKey();
    }

    public boolean setFocusedWar(Player player, String focusKey, boolean save) {
        FocusContext context = resolveContext(player, false);
        if (context == null || focusKey == null || focusKey.isBlank()) {
            return false;
        }
        for (WarManager.WarFocusOption option : context.options()) {
            if (option.focusKey().equalsIgnoreCase(focusKey)) {
                WDEresident resident = context.resident();
                resident.setFocusedWarKey(option.focusKey());
                if (save) {
                    plugin.getResidentManager().saveResidents();
                }
                refreshPlayer(player);
                return true;
            }
        }
        return false;
    }

    public void clearFocusedWar(Player player, boolean save) {
        if (player == null) {
            return;
        }
        WDEresident resident = plugin.getResidentManager().getOrCreateResident(player.getUniqueId(), player.getName());
        resident.setFocusedWarKey("");
        if (save) {
            plugin.getResidentManager().saveResidents();
        }
        refreshPlayer(player);
    }

    public List<WarManager.WarFocusOption> getAvailableWars(Player player) {
        FocusContext context = resolveContext(player, false);
        return context == null ? List.of() : context.options();
    }

    private void refreshAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            refreshPlayer(player);
        }
    }

    private FocusContext resolveContext(Player player, boolean allowAutoFocus) {
        if (player == null || !player.isOnline()) {
            return null;
        }
        var town = TownyAPI.getInstance().getTown(player);
        if (town == null) {
            return null;
        }
        String nation = town.getNationOrNull() == null ? "" : town.getNationOrNull().getName();
        String townName = town.getName();
        List<WarManager.WarFocusOption> options = wars.getWarFocusOptions(nation, townName);
        WDEresident resident = plugin.getResidentManager().getOrCreateResident(player.getUniqueId(), player.getName());
        if (options.isEmpty()) {
            if (!resident.getFocusedWarKey().isBlank()) {
                resident.setFocusedWarKey("");
            }
            return new FocusContext(resident, nation, townName, options, null);
        }

        String focused = resident.getFocusedWarKey();
        String savedFocus = focused;
        if (focused.isBlank() || options.stream().noneMatch(option -> option.focusKey().equalsIgnoreCase(savedFocus))) {
            if (!allowAutoFocus) {
                return new FocusContext(resident, nation, townName, options, null);
            }
            focused = options.getFirst().focusKey();
            resident.setFocusedWarKey(focused);
        }

        WarManager.WarFocusDetails details = wars.getWarFocusDetails(focused, nation, townName);
        if (details == null && allowAutoFocus) {
            focused = options.getFirst().focusKey();
            resident.setFocusedWarKey(focused);
            details = wars.getWarFocusDetails(focused, nation, townName);
        }
        return new FocusContext(resident, nation, townName, options, details);
    }

    private void applySidebar(Player player, WarManager.WarFocusDetails details) {
        var manager = Bukkit.getScoreboardManager();
        if (manager == null) {
            return;
        }
        Scoreboard scoreboard = scoreboards.computeIfAbsent(player.getUniqueId(), ignored -> manager.getNewScoreboard());
        Objective objective = scoreboard.getObjective(OBJECTIVE_ID);
        if (objective != null) {
            objective.unregister();
        }
        objective = scoreboard.registerNewObjective(OBJECTIVE_ID, Criteria.DUMMY,
                TextColors.DARK_BLUE + "战争计分");
        objective.setDisplaySlot(DisplaySlot.SIDEBAR);

        List<String> lines = buildLines(details);
        Map<String, Integer> unique = new LinkedHashMap<>();
        int score = lines.size();
        for (String raw : lines) {
            String entry = uniquify(raw, unique);
            objective.getScore(entry).setScore(score--);
        }
        player.setScoreboard(scoreboard);
    }

    private void clearPlayer(Player player) {
        Scoreboard scoreboard = scoreboards.remove(player.getUniqueId());
        if (scoreboard != null && player.getScoreboard() == scoreboard) {
            player.setScoreboard(Bukkit.getScoreboardManager() == null
                    ? scoreboard : Bukkit.getScoreboardManager().getMainScoreboard());
        }
    }

    private List<String> buildLines(WarManager.WarFocusDetails details) {
        List<String> lines = new ArrayList<>();
        lines.add(TextColors.GOLD + shortTitle(details.title()));
        lines.add(TextColors.GRAY + "理由 " + plugin.getLocaleMessage(details.reason().messageKey()));
        WarManager.WarGoalDisplay goal = wars.getWarGoalDisplay(details.focusKey());
        if (goal != null) {
            String goalTypeKey = switch (goal.type()) {
                case CAPTURE_TOWN -> "war_goal_type_capture_town";
                case OCCUPY_CAPITAL -> "war_goal_type_occupy_capital";
                case SHOW_HEGEMONY -> "war_goal_type_show_hegemony";
                case NONE -> "";
            };
            if (!goalTypeKey.isBlank()) {
                lines.add(TextColors.YELLOW + plugin.getLocaleMessage(goalTypeKey) + " " + shortName(goal.target()));
            }
            if (goal.type() == com.thatguycy.worlddynamicsengine.model.war.WarGoalType.SHOW_HEGEMONY) {
                lines.add(TextColors.GOLD + plugin.formatLocaleMessage(plugin.userLang,
                        "war_goal_progress_defeats", goal.progress(), goal.required()));
            } else if (!goal.conditionMet()) {
                lines.add(TextColors.GRAY + plugin.formatLocaleMessage(plugin.userLang,
                        "war_goal_progress_waiting",
                        plugin.getWarConfig().getDouble("warGoals.controlThresholdPercent", 75D)));
            }
            if (!goal.forcedTreatyAllowed()) {
                lines.add(TextColors.GRAY + plugin.getLocaleMessage("war_goal_no_forced_treaty"));
            } else if (goal.forcedReady()) {
                lines.add(TextColors.GREEN + plugin.getLocaleMessage("war_goal_progress_ready"));
            } else if (goal.conditionMet()) {
                lines.add(TextColors.YELLOW + plugin.formatLocaleMessage(plugin.userLang,
                        "war_goal_progress_hold", Math.max(1L, (goal.holdRemainingMillis() + 59_999L) / 60_000L)));
            }
            if (details.defenderPerspective()
                    && wars.canDefenderForceIndependence(details.focusKey())) {
                lines.add(TextColors.GREEN + plugin.getLocaleMessage("war_goal_defender_independence_ready"));
            }
        }
        lines.add((details.defenderPerspective() ? TextColors.BLUE : TextColors.RED)
                + "身份 " + (details.defenderPerspective() ? "防守方" : "进攻方"));
        lines.add(TextColors.GREEN + "我方 " + decimal(details.friendlyScore()));
        lines.add(TextColors.RED + "敌方 " + decimal(details.enemyScore()));

        double friendlyOccupation = sum(details.friendlyOccupation());
        double friendlyKills = sum(details.friendlyKills());
        double enemyOccupation = sum(details.enemyOccupation());
        double enemyKills = sum(details.enemyKills());
        lines.add(TextColors.GREEN + "我占 " + decimal(friendlyOccupation));
        lines.add(TextColors.GREEN + "我杀 " + decimal(friendlyKills));
        lines.add(TextColors.RED + "敌占 " + decimal(enemyOccupation));
        lines.add(TextColors.RED + "敌杀 " + decimal(enemyKills));

        lines.add(TextColors.YELLOW + "我方国数 " + details.friendlyParticipants().size());
        lines.add(TextColors.YELLOW + "敌方国数 " + details.enemyParticipants().size());

        String topFriendly = topEntry(details.friendlyOccupation(), "我方占领");
        String topEnemy = topEntry(details.enemyOccupation(), "敌方占领");
        if (!topFriendly.isBlank()) {
            lines.add(TextColors.AQUA + topFriendly);
        }
        if (!topEnemy.isBlank()) {
            lines.add(TextColors.LIGHT_PURPLE + topEnemy);
        }

        if (details.independenceWar()) {
            lines.add(TextColors.GOLD + "周期 " + details.elapsedCycles());
        }
        lines.add(TextColors.GRAY + elapsed(details.startedAt()));
        lines.add(TextColors.DARK_GRAY + "/wde war focus");
        return lines.size() > 15 ? lines.subList(0, 15) : lines;
    }

    private String topEntry(Map<String, Double> scores, String prefix) {
        String bestKey = "";
        double bestScore = 0D;
        for (Map.Entry<String, Double> entry : scores.entrySet()) {
            if (entry.getValue() != null && entry.getValue() > bestScore) {
                bestScore = entry.getValue();
                bestKey = entry.getKey();
            }
        }
        if (bestKey.isBlank() || bestScore <= 0D) {
            return "";
        }
        return prefix + " " + shortName(bestKey) + " " + decimal(bestScore);
    }

    private String shortTitle(String title) {
        if (title == null || title.isBlank()) {
            return "当前战争";
        }
        return title.length() > 24 ? title.substring(0, 24) : title;
    }

    private String shortName(String value) {
        if (value == null || value.isBlank()) {
            return "-";
        }
        String normalized = value.startsWith("town:") ? value.substring(5) : value;
        return normalized.length() > 10 ? normalized.substring(0, 10) : normalized;
    }

    private double sum(Map<String, Double> scores) {
        double total = 0D;
        for (Double value : scores.values()) {
            if (value != null && Double.isFinite(value)) {
                total += value;
            }
        }
        return total;
    }

    private String decimal(double value) {
        return String.format(Locale.ROOT, "%.1f", value);
    }

    private String elapsed(long startedAt) {
        long seconds = Math.max(0L, (System.currentTimeMillis() - startedAt) / 1000L);
        Duration duration = Duration.ofSeconds(seconds);
        long hours = duration.toHours();
        long minutes = duration.minusHours(hours).toMinutes();
        return hours > 0 ? "已战 " + hours + "h" + minutes + "m" : "已战 " + minutes + "m";
    }

    private String uniquify(String value, Map<String, Integer> seen) {
        int count = seen.getOrDefault(value, 0);
        seen.put(value, count + 1);
        if (count == 0) {
            return value;
        }
        return value + TextColors.RESET.toString().repeat(count);
    }

    /**
     * 保存玩家当前计分板焦点及战争信息展示上下文。
     */
    private record FocusContext(WDEresident resident, String nation, String town,
                                List<WarManager.WarFocusOption> options,
                                WarManager.WarFocusDetails details) {}
}
