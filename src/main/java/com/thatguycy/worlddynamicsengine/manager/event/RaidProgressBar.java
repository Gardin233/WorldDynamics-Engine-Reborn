package com.thatguycy.worlddynamicsengine.manager.event;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import java.util.List;
import java.util.function.IntSupplier;
import org.bukkit.Bukkit;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

final class RaidProgressBar {
    private final BossBar bossBar;
    private final String townName;
    private final String eventName;
    private final long durationTicks;
    private final IntSupplier remainingEnemies;
    private long ticksRemaining;
    private final BukkitTask updateTask;

    RaidProgressBar(WorldDynamicsEngine plugin, String townName, String eventName,
                    long durationMinutes, IntSupplier remainingEnemies, List<Player> viewers) {
        this.townName = townName;
        this.eventName = eventName;
        this.durationTicks = Math.max(1L, durationMinutes) * 1200L;
        this.ticksRemaining = durationTicks;
        this.remainingEnemies = remainingEnemies;
        BarColor color = "下界入侵".equals(eventName) ? BarColor.PURPLE : BarColor.RED;
        this.bossBar = Bukkit.createBossBar("", color, BarStyle.SOLID);
        update();
        updatePlayers(viewers);
        this.updateTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            ticksRemaining = Math.max(0L, ticksRemaining - 20L);
            update();
        }, 20L, 20L);
    }

    void updatePlayers(List<Player> players) {
        bossBar.removeAll();
        for (Player player : players) {
            if (player != null && player.isOnline()) {
                bossBar.addPlayer(player);
            }
        }
    }

    void close() {
        updateTask.cancel();
        bossBar.removeAll();
    }

    private void update() {
        long secondsRemaining = (ticksRemaining + 19L) / 20L;
        long minutes = secondsRemaining / 60L;
        long seconds = secondsRemaining % 60L;
        bossBar.setTitle("§c" + townName + " " + eventName
                + " §7| 剩余敌人: §f" + Math.max(0, remainingEnemies.getAsInt())
                + " §7| 剩余时间: §f" + String.format("%02d:%02d", minutes, seconds));
        bossBar.setProgress(Math.max(0.0D, Math.min(1.0D,
                ticksRemaining / (double) durationTicks)));
    }
}
