package com.thatguycy.worlddynamicsengine.events;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.IntSupplier;
import org.bukkit.Bukkit;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

/**
 *
 * 为袭击事件维护倒计时和剩余敌人数进度条。
 */
final class RaidProgressBar {
    private final Map<UUID, BossBar> bossBars = new HashMap<>();
    private final String townName;
    private final String eventName;
    private final long durationTicks;
    private final IntSupplier remainingEnemies;
    private final Function<Player, String> playerDetails;
    private final Runnable onTick;
    private long ticksRemaining;
    private final BukkitTask updateTask;

    RaidProgressBar(WorldDynamicsEngine plugin, String townName, String eventName,
                    long durationMinutes, IntSupplier remainingEnemies, List<Player> viewers) {
        this(plugin, townName, eventName, durationMinutes, remainingEnemies, viewers,
                player -> "", () -> {});
    }

    RaidProgressBar(WorldDynamicsEngine plugin, String townName, String eventName,
                    long durationMinutes, IntSupplier remainingEnemies, List<Player> viewers,
                    Function<Player, String> playerDetails, Runnable onTick) {
        this.townName = townName;
        this.eventName = eventName;
        this.durationTicks = Math.max(1L, durationMinutes) * 1200L;
        this.ticksRemaining = durationTicks;
        this.remainingEnemies = remainingEnemies;
        this.playerDetails = playerDetails;
        this.onTick = onTick;
        updatePlayers(viewers);
        this.updateTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            ticksRemaining = Math.max(0L, ticksRemaining - 20L);
            update();
            this.onTick.run();
        }, 20L, 20L);
    }

    void updatePlayers(List<Player> players) {
        Map<UUID, Player> onlinePlayers = new HashMap<>();
        for (Player player : players) {
            if (player != null && player.isOnline()) {
                onlinePlayers.put(player.getUniqueId(), player);
            }
        }
        bossBars.entrySet().removeIf(entry -> {
            if (onlinePlayers.containsKey(entry.getKey())) {
                return false;
            }
            entry.getValue().removeAll();
            return true;
        });
        BarColor color = "下界入侵".equals(eventName) ? BarColor.PURPLE : BarColor.RED;
        for (Player player : onlinePlayers.values()) {
            bossBars.computeIfAbsent(player.getUniqueId(), ignored -> {
                BossBar bossBar = Bukkit.createBossBar("", color, BarStyle.SOLID);
                bossBar.addPlayer(player);
                return bossBar;
            });
        }
        update();
    }

    void close() {
        updateTask.cancel();
        bossBars.values().forEach(BossBar::removeAll);
        bossBars.clear();
    }

    private void update() {
        long secondsRemaining = (ticksRemaining + 19L) / 20L;
        long minutes = secondsRemaining / 60L;
        long seconds = secondsRemaining % 60L;
        String baseTitle = "§c" + townName + " " + eventName
                + " §7| 剩余敌人: §f" + Math.max(0, remainingEnemies.getAsInt())
                + " §7| 剩余时间: §f" + String.format("%02d:%02d", minutes, seconds);
        double progress = Math.max(0.0D, Math.min(1.0D,
                ticksRemaining / (double) durationTicks));
        for (Map.Entry<UUID, BossBar> entry : bossBars.entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null || !player.isOnline()) {
                continue;
            }
            String details = playerDetails.apply(player);
            entry.getValue().setTitle(baseTitle + (details == null || details.isBlank() ? "" : " §7| " + details));
            entry.getValue().setProgress(progress);
        }
    }
}
