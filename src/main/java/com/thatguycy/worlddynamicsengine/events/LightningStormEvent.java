package com.thatguycy.worlddynamicsengine.events;

import com.palmergames.bukkit.towny.object.TownBlock;
import com.palmergames.bukkit.towny.object.WorldCoord;
import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.api.event.RandomEventContext;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;

/** 在选定的城镇已认领地块上安排多次原版闪电打击。 */
final class LightningStormEvent implements GameEvent {
    private static final int MINIMUM_PLOTS = 3;
    private static final int MAXIMUM_PLOTS = 5;

    private final WorldDynamicsEngine plugin;
    private final Random random = new Random();

    LightningStormEvent(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "lightning_storm";
    }

    @Override
    public EventOccurrence execute(RandomEventContext context) {
        if (context == null || context.town() == null || context.town().getWorld() == null) {
            return null;
        }

        ConfigurationSection config = plugin.getEventManager().getConfig()
                .getConfigurationSection("lightning-storm");
        int minimumStrikes = boundedInt(config, "minimum-strikes-per-plot", 10, 1, 100);
        int maximumStrikes = boundedInt(config, "maximum-strikes-per-plot", 15,
                minimumStrikes, 100);
        int minimumInterval = boundedInt(config, "minimum-interval-seconds", 1, 1, 60);
        int maximumInterval = boundedInt(config, "maximum-interval-seconds", 3,
                minimumInterval, 60);

        List<WorldCoord> plots = townPlots(context);
        if (plots.size() < MINIMUM_PLOTS) {
            return null;
        }
        Collections.shuffle(plots, random);
        int maximumAvailablePlots = Math.min(MAXIMUM_PLOTS, plots.size());
        int plotCount = randomBetween(random, MINIMUM_PLOTS, maximumAvailablePlots);
        List<StrikePoint> strikePoints = new ArrayList<>(plotCount);
        for (WorldCoord plot : plots) {
            Location location = chooseStrikeLocation(plot);
            if (location == null) {
                continue;
            }
            strikePoints.add(new StrikePoint(
                    location, randomBetween(random, minimumStrikes, maximumStrikes)));
            if (strikePoints.size() == plotCount) {
                break;
            }
        }
        if (strikePoints.size() < MINIMUM_PLOTS) {
            return null;
        }

        StormOccurrence occurrence = new StormOccurrence(
                context.eventId(), context.target().getUniqueId(), context.townName(),
                strikePoints, minimumInterval, maximumInterval);
        int totalStrikes = strikePoints.stream().mapToInt(StrikePoint::strikeCount).sum();
        plugin.getEventManager().sendTownMessage(context.townName(),
                plugin.getEventManager().message("lightning-storm", "started")
                        .replace("%town%", context.townName())
                        .replace("%plots%", String.valueOf(strikePoints.size()))
                        .replace("%strikes%", String.valueOf(totalStrikes)));
        occurrence.start();
        return occurrence;
    }

    private List<WorldCoord> townPlots(RandomEventContext context) {
        World townWorld = context.town().getWorld();
        List<WorldCoord> plots = new ArrayList<>();
        for (TownBlock townBlock : context.town().getTownBlocks()) {
            WorldCoord plot = townBlock.getWorldCoord();
            if (plot != null && townWorld.equals(plot.getBukkitWorld())) {
                plots.add(plot);
            }
        }
        return plots;
    }

    private Location chooseStrikeLocation(WorldCoord plot) {
        World world = plot.getBukkitWorld();
        if (world == null) {
            return null;
        }
        BoundingBox bounds = plot.getBoundingBox();
        int minX = (int) Math.floor(bounds.getMinX());
        int maxX = (int) Math.ceil(bounds.getMaxX()) - 1;
        int minZ = (int) Math.floor(bounds.getMinZ());
        int maxZ = (int) Math.ceil(bounds.getMaxZ()) - 1;
        int x = randomBetween(random, minX, maxX);
        int z = randomBetween(random, minZ, maxZ);
        int y = world.getHighestBlockYAt(x, z) + 1;
        if (y >= world.getMaxHeight()) {
            return null;
        }
        return new Location(world, x + 0.5D, y, z + 0.5D);
    }

    private static int boundedInt(ConfigurationSection section, String path, int fallback,
                                  int minimum, int maximum) {
        int value = section == null ? fallback : section.getInt(path, fallback);
        return Math.max(minimum, Math.min(maximum, value));
    }

    static int randomBetween(Random random, int minimum, int maximum) {
        if (minimum > maximum) {
            throw new IllegalArgumentException("minimum must not exceed maximum");
        }
        return minimum + random.nextInt(maximum - minimum + 1);
    }

    /**
     * 保存一次闪电打击的地块位置和剩余次数。
     */
    private record StrikePoint(Location location, int strikeCount) {
    }

    /**
     * 跟踪整场闪电风暴的落点、计时任务和取消状态。
     */
    private final class StormOccurrence implements EventOccurrence {
        private final UUID eventId;
        private final UUID ownerId;
        private final String townName;
        private final List<StrikePoint> strikePoints;
        private final int minimumIntervalSeconds;
        private final int maximumIntervalSeconds;
        private BukkitTask strikeTask;
        private int currentPointIndex;
        private int strikesAtCurrentPoint;
        private boolean finished;

        private StormOccurrence(UUID eventId, UUID ownerId, String townName,
                                List<StrikePoint> strikePoints, int minimumIntervalSeconds,
                                int maximumIntervalSeconds) {
            this.eventId = eventId;
            this.ownerId = ownerId;
            this.townName = townName;
            this.strikePoints = List.copyOf(strikePoints);
            this.minimumIntervalSeconds = minimumIntervalSeconds;
            this.maximumIntervalSeconds = maximumIntervalSeconds;
        }

        @Override
        public String eventTypeId() {
            return "lightning_storm";
        }

        @Override
        public UUID ownerId() {
            return ownerId;
        }

        @Override
        public UUID eventId() {
            return eventId;
        }

        @Override
        public String townName() {
            return townName;
        }

        @Override
        public boolean isOngoing() {
            return true;
        }

        @Override
        public void finish(boolean successful) {
            finished = true;
            if (strikeTask != null) {
                strikeTask.cancel();
                strikeTask = null;
            }
        }

        private void start() {
            scheduleNextStrike();
        }

        private void scheduleNextStrike() {
            long delayTicks = LightningStormEvent.randomBetween(
                    random, minimumIntervalSeconds, maximumIntervalSeconds) * 20L;
            strikeTask = plugin.getServer().getScheduler().runTaskLater(
                    plugin, this::strike, delayTicks);
        }

        private void strike() {
            if (finished || currentPointIndex >= strikePoints.size()) {
                return;
            }
            StrikePoint point = strikePoints.get(currentPointIndex);
            try {
                point.location().getWorld().strikeLightning(point.location());
            } catch (RuntimeException exception) {
                plugin.getLogger().warning("Lightning storm '" + eventId
                        + "' stopped after a failed strike: " + exception.getMessage());
                plugin.getEventManager().finishEvent(eventId, false);
                return;
            }

            strikesAtCurrentPoint++;
            if (strikesAtCurrentPoint >= point.strikeCount()) {
                currentPointIndex++;
                strikesAtCurrentPoint = 0;
            }
            if (currentPointIndex >= strikePoints.size()) {
                plugin.getEventManager().finishEvent(eventId, true);
                return;
            }
            scheduleNextStrike();
        }
    }
}
