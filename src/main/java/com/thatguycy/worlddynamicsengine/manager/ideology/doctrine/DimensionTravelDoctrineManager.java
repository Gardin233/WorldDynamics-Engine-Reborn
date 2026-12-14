package com.thatguycy.worlddynamicsengine.manager.ideology.doctrine;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.ideology.doctrine.calculator.DimensionTravelDoctrineCalculator;
import com.thatguycy.worlddynamicsengine.model.WDEresident;
import java.util.List;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;

/** Tracks Nether and End visits and maintains their persistent doctrine mood modifiers. */
public final class DimensionTravelDoctrineManager implements Listener {
    private static final String CONFIG_PATH = "mood.doctrineActions.dimensionTravel.";
    private static final long DEFAULT_GRACE_PERIOD_DAYS = 7L;
    private static final long VISIT_PERSIST_INTERVAL_MILLIS = 5L * 60L * 1000L;
    private static final List<DimensionDoctrine> DOCTRINES = List.of(
            new DimensionDoctrine("nether", "gardin233:wder/visit_nether"),
            new DimensionDoctrine("end", "gardin233:wder/visit_end"));

    private record DimensionDoctrine(String dimensionId, String doctrineId) {}

    private final WorldDynamicsEngine plugin;
    private BukkitTask refreshTask;

    public DimensionTravelDoctrineManager(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
    }

    public void start() {
        if (refreshTask != null) refreshTask.cancel();
        long intervalTicks = getCheckIntervalMinutes() * 60L * 20L;
        refreshTask = Bukkit.getScheduler().runTaskTimer(
                plugin, this::refreshOnlinePlayers, intervalTicks, intervalTicks);
        Bukkit.getScheduler().runTask(plugin, this::refreshOnlinePlayers);
    }

    public void stop() {
        if (refreshTask != null) {
            refreshTask.cancel();
            refreshTask = null;
        }
    }

    public void refreshOnlinePlayers() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            refreshPlayer(player);
        }
    }

    public void refreshPlayer(Player player) {
        if (player == null || !player.isOnline() || player.isDead()) return;
        WDEresident resident = plugin.getResidentManager().getResident(player.getUniqueId());
        if (resident == null) return;

        long now = System.currentTimeMillis();
        if (recordCurrentDimensionIfDue(resident, player.getWorld(), now)) {
            plugin.getResidentManager().saveResident(resident);
        }
        if (!isEnabled() || !plugin.religionEnabled
                || !plugin.getMoodManager().shouldProcessMoodAction(player)) {
            clearMood(player);
            return;
        }

        long gracePeriodMillis = getGracePeriodDays() * 24L * 60L * 60L * 1000L;
        for (DimensionDoctrine doctrine : DOCTRINES) {
            String attitude = plugin.getReligionManager()
                    .getMoodDoctrineAttitude(resident, doctrine.doctrineId());
            Boolean compliant = DimensionTravelDoctrineCalculator.assess(
                    attitude, now, resident.getDimensionTravelTrackingStartedAt(),
                    resident.getDimensionLastVisitAt(doctrine.dimensionId()), gracePeriodMillis);
            plugin.getMoodManager().setPersistentDoctrineOutcome(
                    player, doctrine.doctrineId(), attitude, compliant);
        }
    }

    public void onRegistryReload() {
        refreshOnlinePlayers();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            recordCurrentDimension(event.getPlayer(), System.currentTimeMillis());
            refreshPlayer(event.getPlayer());
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        Player player = event.getPlayer();
        WDEresident resident = plugin.getResidentManager().getResident(player.getUniqueId());
        if (resident != null) {
            long now = System.currentTimeMillis();
            boolean changed = recordDimensionVisit(resident, event.getFrom(), now);
            changed |= recordDimensionVisit(resident, player.getWorld(), now);
            if (changed) plugin.getResidentManager().saveResident(resident);
        }
        Bukkit.getScheduler().runTask(plugin, () -> refreshPlayer(player));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        recordCurrentDimension(event.getPlayer(), System.currentTimeMillis());
    }

    private void recordCurrentDimension(Player player, long now) {
        WDEresident resident = plugin.getResidentManager().getResident(player.getUniqueId());
        if (resident != null && recordDimensionVisit(resident, player.getWorld(), now)) {
            plugin.getResidentManager().saveResident(resident);
        }
    }

    private boolean recordCurrentDimensionIfDue(WDEresident resident, World world, long now) {
        String dimensionId = dimensionId(world);
        if (dimensionId.isBlank()) return false;
        long lastVisitAt = resident.getDimensionLastVisitAt(dimensionId);
        if (lastVisitAt > 0L && now >= lastVisitAt
                && now - lastVisitAt < VISIT_PERSIST_INTERVAL_MILLIS) {
            return false;
        }
        return resident.recordDimensionVisit(dimensionId, now);
    }

    private static boolean recordDimensionVisit(WDEresident resident, World world, long now) {
        String dimensionId = dimensionId(world);
        return !dimensionId.isBlank() && resident.recordDimensionVisit(dimensionId, now);
    }

    private static String dimensionId(World world) {
        if (world == null) return "";
        return switch (world.getEnvironment()) {
            case NETHER -> "nether";
            case THE_END -> "end";
            default -> "";
        };
    }

    private void clearMood(Player player) {
        for (DimensionDoctrine doctrine : DOCTRINES) {
            plugin.getMoodManager().setPersistentDoctrineOutcome(
                    player, doctrine.doctrineId(), null, null);
        }
    }

    private boolean isEnabled() {
        var config = plugin.getIdeologyConfig();
        return config == null || config.getBoolean(CONFIG_PATH + "enabled", true);
    }

    private long getGracePeriodDays() {
        var config = plugin.getIdeologyConfig();
        long days = config == null ? DEFAULT_GRACE_PERIOD_DAYS
                : config.getLong(CONFIG_PATH + "gracePeriodDays", DEFAULT_GRACE_PERIOD_DAYS);
        return Math.max(1L, Math.min(3650L, days));
    }

    private long getCheckIntervalMinutes() {
        var config = plugin.getIdeologyConfig();
        long minutes = config == null ? 1L
                : config.getLong(CONFIG_PATH + "checkIntervalMinutes", 1L);
        return Math.max(1L, Math.min(60L, minutes));
    }
}
