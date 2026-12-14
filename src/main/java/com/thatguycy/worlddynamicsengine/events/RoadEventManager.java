package com.thatguycy.worlddynamicsengine.events;

import com.palmergames.bukkit.towny.TownyAPI;
import com.palmergames.bukkit.towny.object.TownBlock;
import com.palmergames.bukkit.towny.object.WorldCoord;
import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.AbstractHorse;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.Vindicator;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;

/** Generates surprise encounters when players walk across configured wilderness roads. */
final class RoadEventManager {
    private static final String ROOT = "road-events";
    private static final String VINDICATOR_EVENT = "events.blocking-vindicator";
    private static final String PILLAGER_TENT_EVENT = "events.pillager-tent";
    private static final int TOWN_BLOCK_SIZE = 16;

    private final WorldDynamicsEngine plugin;
    private final EventManager eventManager;
    private final RoadStructureManager structureManager;
    private final PillagerTentRoadEvent pillagerTentEvent;
    private final File oncePerPlayerHistoryFile;
    private final Map<UUID, Set<String>> completedOncePerPlayerEvents = new LinkedHashMap<>();
    private final Random random = new Random();
    private BukkitTask roadSpeedTask;
    private boolean running;
    private boolean oncePerPlayerHistoryLoaded;
    private long nextAttemptAtMillis;

    RoadEventManager(WorldDynamicsEngine plugin, EventManager eventManager) {
        this.plugin = plugin;
        this.eventManager = eventManager;
        this.structureManager = new RoadStructureManager(plugin, eventManager);
        this.pillagerTentEvent = new PillagerTentRoadEvent(plugin, structureManager);
        this.oncePerPlayerHistoryFile = new File(plugin.getDataFolder(),
                "data/road-event-history.yml");
    }

    void reload() {
        loadOncePerPlayerHistory();
        structureManager.reload();
    }

    void start() {
        loadOncePerPlayerHistory();
        nextAttemptAtMillis = 0L;
        running = true;
        if (roadSpeedTask != null) roadSpeedTask.cancel();
        roadSpeedTask = plugin.getServer().getScheduler().runTaskTimer(
                plugin, () -> refreshRoadSpeed(), 1L, 10L);
        structureManager.start();
    }

    void stop() {
        running = false;
        nextAttemptAtMillis = 0L;
        if (roadSpeedTask != null) {
            roadSpeedTask.cancel();
            roadSpeedTask = null;
        }
        structureManager.stop();
        saveOncePerPlayerHistory();
        if (plugin.getPersistentEffectManager() != null) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                plugin.getPersistentEffectManager().removeSource(player, ROAD_SPEED_SOURCE);
            }
        }
    }

    void onPlayerMove(PlayerMoveEvent event) {
        if (!running || event.isCancelled() || event.getTo() == null
                || event instanceof PlayerTeleportEvent) {
            return;
        }

        Player player = event.getPlayer();
        if (player.isInsideVehicle() || player.isFlying()
                || player.getWorld().getEnvironment() != World.Environment.NORMAL
                || event.getFrom().getWorld() != event.getTo().getWorld()) {
            return;
        }

        ConfigurationSection roadConfig = section(ROOT);
        ConfigurationSection vindicatorConfig = section(ROOT + "." + VINDICATOR_EVENT);
        ConfigurationSection pillagerTentConfig = section(ROOT + "." + PILLAGER_TENT_EVENT);
        ConfigurationSection structureConfig = structureGenerationConfig(pillagerTentConfig);
        if (roadConfig == null || !roadConfig.getBoolean("enabled", true)
                || !hasAvailableRoadEvent(player, vindicatorConfig, pillagerTentConfig,
                        structureConfig)) {
            return;
        }

        Set<Material> detectionRoads = materials(roadConfig, "detection-blocks",
                Set.of(Material.DIRT_PATH));
        Block destinationRoad = roadSurface(event.getTo());
        if (destinationRoad == null || !detectionRoads.contains(destinationRoad.getType())
                || !TownyWilderness.isUnclaimed(destinationRoad.getLocation())) {
            return;
        }

        Block previousRoad = roadSurface(event.getFrom());
        if (previousRoad != null && sameBlock(previousRoad, destinationRoad)) {
            return;
        }

        long now = System.currentTimeMillis();
        if (now < nextAttemptAtMillis) {
            return;
        }
        long intervalMinutes = Math.max(1L, Math.min(1440L,
                roadConfig.getLong("attempt-cooldown-minutes", 10L)));
        nextAttemptAtMillis = now + intervalMinutes * 60_000L;

        double configuredChance = roadConfig.getDouble("chance-per-attempt", 0.1D);
        if (!shouldAttempt(random.nextDouble(), configuredChance)) {
            return;
        }

        double vindicatorWeight = eventWeightForPlayer(
                player, "blocking-vindicator", vindicatorConfig);
        double pillagerTentWeight = structureManager.isAvailable(structureConfig)
                ? eventWeightForPlayer(player, "pillager-tent", pillagerTentConfig) : 0.0D;
        String eventType = selectEventType(
                random.nextDouble(), vindicatorWeight, pillagerTentWeight);
        if ("pillager-tent".equals(eventType)) {
            if (pillagerTentEvent.tryStart(player, roadConfig,
                    pillagerTentConfig, structureConfig)) {
                recordOncePerPlayerEvent(player, "pillager-tent", pillagerTentConfig);
            }
            return;
        }
        if (eventType == null || vindicatorConfig == null) return;
        List<Location> spawnLocations = findSpawnGroup(player, roadConfig, vindicatorConfig);
        if (spawnLocations.size() != Math.max(1, Math.min(10,
                vindicatorConfig.getInt("spawn-count", 3)))) {
            return;
        }
        if (spawnVindicators(player, spawnLocations)) {
            recordOncePerPlayerEvent(player, "blocking-vindicator", vindicatorConfig);
        }
    }

    static String selectEventType(double roll, double vindicatorWeight, double pillagerTentWeight) {
        if (!Double.isFinite(roll) || roll < 0.0D || roll >= 1.0D) return null;
        double first = validEventWeight(vindicatorWeight);
        double second = validEventWeight(pillagerTentWeight);
        double total = first + second;
        if (total <= 0.0D) return null;
        double selected = roll * total;
        return selected < first ? "blocking-vindicator" : second > 0.0D
                ? "pillager-tent" : "blocking-vindicator";
    }

    private boolean hasAvailableRoadEvent(Player player, ConfigurationSection vindicator,
                                          ConfigurationSection pillagerTent,
                                          ConfigurationSection structure) {
        double vindicatorWeight = eventWeightForPlayer(
                player, "blocking-vindicator", vindicator);
        double pillagerTentWeight = structureManager.isAvailable(structure)
                ? eventWeightForPlayer(player, "pillager-tent", pillagerTent) : 0.0D;
        return vindicatorWeight > 0.0D || pillagerTentWeight > 0.0D;
    }

    private ConfigurationSection structureGenerationConfig(ConfigurationSection eventConfig) {
        ConfigurationSection nested = eventConfig == null
                ? null : eventConfig.getConfigurationSection("structure-generation");
        return nested != null ? nested : section(ROOT + ".events.structure-generation");
    }

    private double eventWeightForPlayer(Player player, String eventId,
                                        ConfigurationSection config) {
        if (config == null || !config.getBoolean("enabled", true)) return 0.0D;
        return effectiveEventWeight(config.getDouble("event-weight", 1.0D),
                config.getBoolean("once-per-player", false),
                hasCompletedOncePerPlayerEvent(player.getUniqueId(), eventId));
    }

    static double effectiveEventWeight(double weight, boolean oncePerPlayer,
                                       boolean alreadyTriggered) {
        return oncePerPlayer && alreadyTriggered ? 0.0D : validEventWeight(weight);
    }

    private synchronized boolean hasCompletedOncePerPlayerEvent(UUID playerId, String eventId) {
        return completedOncePerPlayerEvents.getOrDefault(playerId, Set.of()).contains(eventId);
    }

    private void recordOncePerPlayerEvent(Player player, String eventId,
                                          ConfigurationSection config) {
        if (config == null || !config.getBoolean("once-per-player", false)) return;
        synchronized (this) {
            if (!completedOncePerPlayerEvents
                    .computeIfAbsent(player.getUniqueId(), ignored -> new LinkedHashSet<>())
                    .add(eventId)) {
                return;
            }
            saveOncePerPlayerHistory();
        }
    }

    private synchronized void loadOncePerPlayerHistory() {
        if (oncePerPlayerHistoryLoaded) return;
        oncePerPlayerHistoryLoaded = true;
        if (!oncePerPlayerHistoryFile.isFile()) return;

        YamlConfiguration data = YamlConfiguration.loadConfiguration(oncePerPlayerHistoryFile);
        ConfigurationSection players = data.getConfigurationSection("players");
        if (players == null) return;
        for (String key : players.getKeys(false)) {
            try {
                UUID playerId = UUID.fromString(key);
                List<String> events = data.getStringList("players." + key + ".completed");
                if (!events.isEmpty()) {
                    completedOncePerPlayerEvents.put(playerId, new LinkedHashSet<>(events));
                }
            } catch (IllegalArgumentException exception) {
                plugin.getLogger().warning("Ignoring invalid player UUID in road-event history: "
                        + key);
            }
        }
    }

    private synchronized void saveOncePerPlayerHistory() {
        if (!oncePerPlayerHistoryLoaded) return;
        YamlConfiguration data = new YamlConfiguration();
        for (Map.Entry<UUID, Set<String>> entry : completedOncePerPlayerEvents.entrySet()) {
            data.set("players." + entry.getKey() + ".completed",
                    List.copyOf(entry.getValue()));
        }
        File parent = oncePerPlayerHistoryFile.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            plugin.getLogger().warning("Could not create road event history folder.");
            return;
        }
        try {
            data.save(oncePerPlayerHistoryFile);
        } catch (IOException exception) {
            plugin.getLogger().warning("Could not save road event history: "
                    + exception.getMessage());
        }
    }

    private static double validEventWeight(double weight) {
        return Double.isFinite(weight) ? Math.max(0.0D, Math.min(1000.0D, weight)) : 0.0D;
    }

    static boolean shouldAttempt(double roll, double chance) {
        if (!Double.isFinite(roll) || !Double.isFinite(chance) || roll < 0.0D) {
            return false;
        }
        return roll < Math.max(0.0D, Math.min(1.0D, chance));
    }

    static int normalizePotionLevel(int configuredLevel) {
        return Math.max(1, Math.min(255, configuredLevel));
    }

    static int potionAmplifierForLevel(int configuredLevel) {
        return normalizePotionLevel(configuredLevel) - 1;
    }

    private static final String ROAD_SPEED_SOURCE = "road-speed-boost";

    private void refreshRoadSpeed() {
        if (plugin.getPersistentEffectManager() == null) return;
        ConfigurationSection roadConfig = section(ROOT);
        ConfigurationSection speedConfig = roadConfig == null
                ? null : roadConfig.getConfigurationSection("speed-boost");
        boolean enabled = speedConfig != null && speedConfig.getBoolean("enabled", true);
        Set<Material> roads = materials(roadConfig, "detection-blocks", Set.of(Material.DIRT_PATH));
        int level = enabled ? normalizePotionLevel(speedConfig.getInt("level", 2)) : 0;
        int horseDuration = enabled
                ? Math.max(20, Math.min(1200, speedConfig.getInt("duration-ticks", 40))) : 0;

        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.isDead()) {
                plugin.getPersistentEffectManager().removeSource(player, ROAD_SPEED_SOURCE);
                continue;
            }
            boolean ridingRoadHorse = player.getVehicle() instanceof AbstractHorse horse
                    && horse.isOnGround() && isOnConfiguredRoad(horse.getLocation(), roads);
            boolean onRoad = enabled && !player.isFlying()
                    && (ridingRoadHorse || !player.isInsideVehicle() && player.isOnGround()
                    && isOnConfiguredRoad(player.getLocation(), roads));
            plugin.getPersistentEffectManager().replaceSystemPersistent(player, ROAD_SPEED_SOURCE,
                    onRoad ? Map.of(PotionEffectType.SPEED, level) : Map.of());
        }

        for (World world : Bukkit.getWorlds()) {
            for (AbstractHorse horse : world.getEntitiesByClass(AbstractHorse.class)) {
                if (enabled && !horse.isDead() && horse.isOnGround()
                        && isOnConfiguredRoad(horse.getLocation(), roads)) {
                    applyHorseSpeed(horse, level, horseDuration);
                }
            }
        }
    }

    private void applyHorseSpeed(AbstractHorse horse, int level, int durationTicks) {
        int amplifier = potionAmplifierForLevel(level);
        PotionEffect current = horse.getPotionEffect(PotionEffectType.SPEED);
        if (current != null && (current.getAmplifier() > amplifier
                || current.getAmplifier() == amplifier && current.getDuration() > durationTicks / 2)) {
            return;
        }
        horse.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, durationTicks,
                amplifier, true, false, true), true);
    }

    private boolean isOnConfiguredRoad(Location location, Set<Material> roads) {
        return location.getWorld() != null && roads.contains(roadSurface(location).getType());
    }

    static boolean isDistanceWithinRange(double distance, double minimum, double maximum) {
        return Double.isFinite(distance) && Double.isFinite(minimum) && Double.isFinite(maximum)
                && minimum >= 0.0D && maximum >= minimum
                && distance >= minimum && distance <= maximum;
    }

    static double distanceToBounds(double x, double z, BoundingBox bounds) {
        double dx = distanceToInterval(x, bounds.getMinX(), bounds.getMaxX());
        double dz = distanceToInterval(z, bounds.getMinZ(), bounds.getMaxZ());
        return Math.hypot(dx, dz);
    }

    private List<Location> findSpawnGroup(Player player, ConfigurationSection roadConfig,
                                          ConfigurationSection eventConfig) {
        Location origin = player.getLocation();
        double minimumPlayerDistance = boundedDistance(
                roadConfig.getDouble("search.minimum-player-distance-blocks", 48.0D), 48.0D);
        double maximumPlayerDistance = boundedDistance(
                roadConfig.getDouble("search.maximum-player-distance-blocks", 128.0D), 128.0D);
        if (maximumPlayerDistance < minimumPlayerDistance) {
            return List.of();
        }

        double minimumClaimDistance = boundedDistance(
                roadConfig.getDouble("search.minimum-owned-plot-distance-blocks", 32.0D), 32.0D);
        int attempts = Math.max(1, Math.min(2000,
                roadConfig.getInt("search.attempts", 256)));
        int groupRadius = Math.max(0, Math.min(16,
                eventConfig.getInt("group-radius-blocks", 4)));
        int spawnCount = Math.max(1, Math.min(10, eventConfig.getInt("spawn-count", 3)));
        Set<Material> spawnRoads = materials(eventConfig, "spawn-blocks",
                materials(roadConfig, "detection-blocks", Set.of(Material.DIRT_PATH)));

        for (int attempt = 0; attempt < attempts; attempt++) {
            double distance = randomRadius(minimumPlayerDistance, maximumPlayerDistance);
            double angle = random.nextDouble() * Math.PI * 2.0D;
            int x = (int) Math.floor(origin.getX() + Math.cos(angle) * distance);
            int z = (int) Math.floor(origin.getZ() + Math.sin(angle) * distance);
            if (!origin.getWorld().isChunkLoaded(x >> 4, z >> 4)) {
                continue;
            }

            Block centerRoad = origin.getWorld().getHighestBlockAt(x, z);
            Location center = spawnLocation(centerRoad);
            if (center == null || !spawnRoads.contains(centerRoad.getType())
                    || !isValidSpawnLocation(center, origin, minimumPlayerDistance,
                            maximumPlayerDistance, minimumClaimDistance + groupRadius)) {
                continue;
            }

            List<Location> group = collectNearbyRoadLocations(
                    center, spawnRoads, groupRadius, spawnCount,
                    origin, minimumPlayerDistance, maximumPlayerDistance, 0.0D);
            if (group.size() >= spawnCount) {
                Collections.shuffle(group, random);
                return List.copyOf(group.subList(0, spawnCount));
            }
        }
        return List.of();
    }

    private List<Location> collectNearbyRoadLocations(Location center, Set<Material> spawnRoads,
                                                       int radius, int requiredCount,
                                                       Location playerLocation, double minimumDistance,
                                                       double maximumDistance, double minimumClaimDistance) {
        List<Location> candidates = new ArrayList<>();
        World world = center.getWorld();
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                if (dx * dx + dz * dz > radius * radius) {
                    continue;
                }
                int x = center.getBlockX() + dx;
                int z = center.getBlockZ() + dz;
                if (!world.isChunkLoaded(x >> 4, z >> 4)) {
                    continue;
                }
                Block road = world.getHighestBlockAt(x, z);
                if (!spawnRoads.contains(road.getType())) {
                    continue;
                }
                Location spawn = spawnLocation(road);
                if (spawn == null || !isValidSpawnLocation(
                        spawn, playerLocation, minimumDistance, maximumDistance, minimumClaimDistance)) {
                    continue;
                }
                candidates.add(spawn);
            }
        }
        return candidates.size() < requiredCount ? List.of() : candidates;
    }

    private boolean isValidSpawnLocation(Location candidate, Location playerLocation,
                                         double minimumDistance, double maximumDistance,
                                         double minimumClaimDistance) {
        double distance = horizontalDistance(candidate, playerLocation);
        if (!isDistanceWithinRange(distance, minimumDistance, maximumDistance)
                || !TownyWilderness.isUnclaimed(candidate)) {
            return false;
        }
        return isFarFromClaimedPlots(candidate, minimumClaimDistance);
    }

    static boolean isFarFromClaimedPlots(Location location, double minimumDistance) {
        if (minimumDistance <= 0.0D) {
            return true;
        }

        int centerPlotX = Math.floorDiv(location.getBlockX(), TOWN_BLOCK_SIZE);
        int centerPlotZ = Math.floorDiv(location.getBlockZ(), TOWN_BLOCK_SIZE);
        int plotRadius = (int) Math.ceil(minimumDistance / TOWN_BLOCK_SIZE) + 2;
        TownyAPI towny = TownyAPI.getInstance();
        for (int plotX = centerPlotX - plotRadius; plotX <= centerPlotX + plotRadius; plotX++) {
            for (int plotZ = centerPlotZ - plotRadius; plotZ <= centerPlotZ + plotRadius; plotZ++) {
                int sampleX = plotX * TOWN_BLOCK_SIZE + TOWN_BLOCK_SIZE / 2;
                int sampleZ = plotZ * TOWN_BLOCK_SIZE + TOWN_BLOCK_SIZE / 2;
                Location sample = new Location(location.getWorld(), sampleX,
                        location.getBlockY(), sampleZ);
                TownBlock townBlock = towny.getTownBlock(sample);
                if (townBlock == null) {
                    continue;
                }
                WorldCoord worldCoord = townBlock.getWorldCoord();
                if (worldCoord == null) {
                    continue;
                }
                double distance = distanceToBounds(
                        location.getX(), location.getZ(), worldCoord.getBoundingBox());
                if (distance < minimumDistance) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean spawnVindicators(Player target, List<Location> locations) {
        List<Entity> spawned = new ArrayList<>(locations.size());
        for (Location location : locations) {
            if (!TownyWilderness.isUnclaimed(location)) {
                spawned.forEach(Entity::remove);
                return false;
            }
            try {
                Entity entity = location.getWorld().spawnEntity(location, EntityType.VINDICATOR);
                if (!(entity instanceof Vindicator vindicator)) {
                    if (entity != null) {
                        entity.remove();
                    }
                    spawned.forEach(Entity::remove);
                    return false;
                }
                vindicator.setTarget(target);
                spawned.add(vindicator);
            } catch (RuntimeException exception) {
                spawned.forEach(Entity::remove);
                plugin.getLogger().fine("Could not spawn road-event vindicator: "
                        + exception.getMessage());
                return false;
            }
        }
        return !spawned.isEmpty();
    }

    private static Block roadSurface(Location feetLocation) {
        return feetLocation.clone().subtract(0.0D, 0.01D, 0.0D).getBlock();
    }

    private static boolean sameBlock(Block first, Block second) {
        return first.getWorld().equals(second.getWorld())
                && first.getX() == second.getX()
                && first.getY() == second.getY()
                && first.getZ() == second.getZ();
    }

    private static Location spawnLocation(Block road) {
        if (!road.getRelative(0, 1, 0).isPassable()
                || !road.getRelative(0, 2, 0).isPassable()) {
            return null;
        }
        return road.getLocation().add(0.5D, 1.0D, 0.5D);
    }

    private static Set<Material> materials(ConfigurationSection config, String path,
                                           Set<Material> fallback) {
        if (config == null || !config.contains(path)) {
            return fallback;
        }
        Set<Material> materials = EnumSet.noneOf(Material.class);
        for (String name : config.getStringList(path)) {
            Material material = Material.matchMaterial(name == null ? "" : name.trim());
            if (material != null) {
                materials.add(material);
            }
        }
        return Set.copyOf(materials);
    }

    private ConfigurationSection section(String path) {
        return eventManager.getConfig().getConfigurationSection(path);
    }

    private static double boundedDistance(double value, double fallback) {
        return Double.isFinite(value) ? Math.max(0.0D, Math.min(2048.0D, value)) : fallback;
    }

    private static double randomRadius(double minimum, double maximum) {
        double minimumSquared = minimum * minimum;
        double maximumSquared = maximum * maximum;
        return Math.sqrt(minimumSquared + ThreadLocalRandom.current().nextDouble()
                * (maximumSquared - minimumSquared));
    }

    private static double horizontalDistance(Location first, Location second) {
        double dx = first.getX() - second.getX();
        double dz = first.getZ() - second.getZ();
        return Math.hypot(dx, dz);
    }

    private static double distanceToInterval(double value, double minimum, double maximum) {
        if (value < minimum) {
            return minimum - value;
        }
        return value > maximum ? value - maximum : 0.0D;
    }
}
