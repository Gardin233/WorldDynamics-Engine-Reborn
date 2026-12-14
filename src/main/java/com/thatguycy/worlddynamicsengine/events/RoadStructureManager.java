package com.thatguycy.worlddynamicsengine.events;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.structure.Mirror;
import org.bukkit.block.structure.StructureRotation;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.structure.Structure;
import org.bukkit.util.BlockVector;

/** Loads configured NBT structures, finds roadside clearings, and expires abandoned placements. */
final class RoadStructureManager {
    private static final String ROOT =
            "road-events.events.pillager-tent.structure-generation";
    private static final String LEGACY_ROOT = "road-events.events.structure-generation";
    private static final int MAX_STRUCTURE_DIMENSION = 64;
    private static final long MAX_STRUCTURE_VOLUME = 65_536L;
    private static final int MAX_ACTIVE_STRUCTURES = 128;

    private final WorldDynamicsEngine plugin;
    private final EventManager eventManager;
    private final File structuresDirectory;
    private final File activeStructuresFile;
    private final Map<UUID, ActiveStructure> activeStructures = new LinkedHashMap<>();
    private final List<StructureDefinition> definitions = new ArrayList<>();
    private org.bukkit.scheduler.BukkitTask cleanupTask;
    private boolean activeStructuresLoaded;
    private boolean started;

    private record StructureDefinition(String id, Structure structure, double weight,
                                        Set<String> biomes, int[] minimumSize, int[] maximumSize) {}

    private record StructureSite(Location origin, int sizeX, int sizeY, int sizeZ) {}

    record GeneratedStructure(UUID id, Location origin, int sizeX, int sizeZ) {}

    private static final class ActiveStructure {
        private final UUID id;
        private final UUID worldId;
        private final String definitionId;
        private final int x;
        private final int y;
        private final int z;
        private final int sizeX;
        private final int sizeY;
        private final int sizeZ;
        private long lastNearbyPlayerAt;

        private ActiveStructure(UUID id, UUID worldId, String definitionId,
                                int x, int y, int z, int sizeX, int sizeY, int sizeZ,
                                long lastNearbyPlayerAt) {
            this.id = id;
            this.worldId = worldId;
            this.definitionId = definitionId;
            this.x = x;
            this.y = y;
            this.z = z;
            this.sizeX = sizeX;
            this.sizeY = sizeY;
            this.sizeZ = sizeZ;
            this.lastNearbyPlayerAt = lastNearbyPlayerAt;
        }
    }

    RoadStructureManager(WorldDynamicsEngine plugin, EventManager eventManager) {
        this.plugin = plugin;
        this.eventManager = eventManager;
        File roadEventsFolder = new File(plugin.getDataFolder(), "config/events/road-events");
        structuresDirectory = new File(roadEventsFolder, "structures");
        activeStructuresFile = new File(plugin.getDataFolder(), "data/road-event-structures.yml");
    }

    synchronized void reload() {
        if (cleanupTask != null) {
            cleanupTask.cancel();
            cleanupTask = null;
        }
        if (!structuresDirectory.isDirectory() && !structuresDirectory.mkdirs()) {
            plugin.getLogger().warning("Could not create road structure folder: "
                    + structuresDirectory.getAbsolutePath());
        }
        loadActiveStructures();
        loadDefinitions();
        if (started) ensureCleanupTask();
    }

    synchronized void start() {
        started = true;
        ensureCleanupTask();
    }

    synchronized void stop() {
        started = false;
        if (cleanupTask != null) {
            cleanupTask.cancel();
            cleanupTask = null;
        }
        saveActiveStructures();
    }

    boolean isAvailable(ConfigurationSection eventConfig) {
        if (eventConfig == null || !eventConfig.getBoolean("enabled", true)
                || definitions.isEmpty()) return false;
        int maximumActive = Math.max(0, Math.min(MAX_ACTIVE_STRUCTURES,
                eventConfig.getInt("maximum-active-structures", 16)));
        synchronized (this) {
            return maximumActive > activeStructures.size();
        }
    }

    Optional<GeneratedStructure> tryGenerate(Player player, ConfigurationSection roadConfig,
                                              ConfigurationSection eventConfig) {
        if (player == null || roadConfig == null || !isAvailable(eventConfig)) {
            return Optional.empty();
        }
        int maximumActive = Math.max(0, Math.min(MAX_ACTIVE_STRUCTURES,
                eventConfig.getInt("maximum-active-structures", 16)));
        synchronized (this) {
            if (maximumActive == 0 || activeStructures.size() >= maximumActive) {
                return Optional.empty();
            }
        }

        for (StructureDefinition definition : weightedDefinitionOrder()) {
            StructureSite site = findSite(player, roadConfig, eventConfig, definition);
            if (site == null) continue;
            GeneratedStructure generated = place(definition, site);
            if (generated != null) return Optional.of(generated);
        }
        return Optional.empty();
    }

    synchronized void removeGeneratedStructure(GeneratedStructure generated) {
        if (generated == null) return;
        ActiveStructure active = activeStructures.remove(generated.id());
        if (active == null) return;
        World world = Bukkit.getWorld(active.worldId);
        if (world != null) clearArea(active, world);
        saveActiveStructures();
        if (activeStructures.isEmpty() && cleanupTask != null) {
            cleanupTask.cancel();
            cleanupTask = null;
        }
    }

    static boolean isSizeCompatible(int x, int y, int z, int[] minimum, int[] maximum) {
        return minimum != null && maximum != null && minimum.length >= 3 && maximum.length >= 3
                && x >= minimum[0] && y >= minimum[1] && z >= minimum[2]
                && x <= maximum[0] && y <= maximum[1] && z <= maximum[2]
                && x > 0 && y > 0 && z > 0;
    }

    static boolean isBiomeAllowed(String biomeKey, Set<String> allowedBiomes) {
        if (allowedBiomes == null || allowedBiomes.isEmpty()) return true;
        if (biomeKey == null) return false;
        return allowedBiomes.contains(normalizeBiomeKey(biomeKey));
    }

    static boolean shouldExpire(long now, long lastNearbyPlayerAt, long timeoutMillis) {
        return timeoutMillis > 0L && now >= lastNearbyPlayerAt
                && now - lastNearbyPlayerAt >= timeoutMillis;
    }

    private synchronized void loadDefinitions() {
        definitions.clear();
        ConfigurationSection eventConfig = structureGenerationConfig();
        ConfigurationSection entries = eventConfig == null
                ? null : eventConfig.getConfigurationSection("structures");
        if (eventConfig == null || !eventConfig.getBoolean("enabled", true) || entries == null) return;

        for (String id : entries.getKeys(false).stream().sorted().toList()) {
            ConfigurationSection entry = entries.getConfigurationSection(id);
            if (entry == null || !entry.getBoolean("enabled", true)) continue;
            double configuredWeight = entry.getDouble("weight", 1.0D);
            double weight = Double.isFinite(configuredWeight)
                    ? Math.max(0.0D, Math.min(1000.0D, configuredWeight)) : 0.0D;
            if (weight <= 0.0D) continue;

            try {
                Structure structure = loadStructure(entry);
                if (structure == null) {
                    plugin.getLogger().warning("Road structure '" + id
                            + "' could not be loaded from its configured key or NBT file.");
                    continue;
                }
                BlockVector size = structure.getSize();
                int[] minimum = readSize(entry, "minimum-size", new int[] {1, 1, 1});
                int[] maximum = readSize(entry, "maximum-size", new int[] {32, 24, 32});
                if (!isSizeCompatible(size.getBlockX(), size.getBlockY(), size.getBlockZ(),
                        minimum, maximum)
                        || size.getBlockX() > MAX_STRUCTURE_DIMENSION
                        || size.getBlockY() > MAX_STRUCTURE_DIMENSION
                        || size.getBlockZ() > MAX_STRUCTURE_DIMENSION
                        || (long) size.getBlockX() * size.getBlockY() * size.getBlockZ()
                        > MAX_STRUCTURE_VOLUME) {
                    plugin.getLogger().warning("Road structure '" + id
                            + "' has dimensions outside its configured size limits.");
                    continue;
                }
                definitions.add(new StructureDefinition(id, structure, weight,
                        biomeKeys(entry.getStringList("biomes")), minimum, maximum));
            } catch (IOException | RuntimeException exception) {
                plugin.getLogger().warning("Could not load road structure '" + id + "': "
                        + exception.getMessage());
            }
        }
    }

    private ConfigurationSection structureGenerationConfig() {
        ConfigurationSection config = eventManager.getConfig().getConfigurationSection(ROOT);
        return config != null ? config
                : eventManager.getConfig().getConfigurationSection(LEGACY_ROOT);
    }

    private Structure loadStructure(ConfigurationSection entry) throws IOException {
        String configuredKey = entry.getString("key", "").trim();
        if (!configuredKey.isEmpty()) {
            NamespacedKey key = NamespacedKey.fromString(configuredKey);
            return key == null ? null : Bukkit.getStructureManager().loadStructure(key);
        }
        File structureFile = resolveStructureFile(entry.getString("file", ""));
        return structureFile == null || !structureFile.isFile()
                ? null : Bukkit.getStructureManager().loadStructure(structureFile);
    }

    private File resolveStructureFile(String configuredPath) {
        if (configuredPath == null || configuredPath.isBlank()
                || !configuredPath.toLowerCase(Locale.ROOT).endsWith(".nbt")) return null;
        Path root = structuresDirectory.toPath().toAbsolutePath().normalize();
        Path candidate = root.resolve(configuredPath).normalize();
        return candidate.startsWith(root) ? candidate.toFile() : null;
    }

    private List<StructureDefinition> weightedDefinitionOrder() {
        List<StructureDefinition> remaining;
        synchronized (this) {
            remaining = new ArrayList<>(definitions);
        }
        List<StructureDefinition> ordered = new ArrayList<>(remaining.size());
        while (!remaining.isEmpty()) {
            double totalWeight = remaining.stream().mapToDouble(StructureDefinition::weight).sum();
            double roll = ThreadLocalRandom.current().nextDouble(totalWeight);
            int selected = remaining.size() - 1;
            for (int index = 0; index < remaining.size(); index++) {
                roll -= remaining.get(index).weight();
                if (roll < 0.0D) {
                    selected = index;
                    break;
                }
            }
            ordered.add(remaining.remove(selected));
        }
        return ordered;
    }

    private StructureSite findSite(Player player, ConfigurationSection roadConfig,
                                   ConfigurationSection eventConfig,
                                   StructureDefinition definition) {
        World world = player.getWorld();
        Location playerLocation = player.getLocation();
        double minimumDistance = clampDistance(
                roadConfig.getDouble("search.minimum-player-distance-blocks", 48.0D));
        double maximumDistance = clampDistance(
                roadConfig.getDouble("search.maximum-player-distance-blocks", 128.0D));
        if (maximumDistance < minimumDistance) return null;

        double minimumClaimDistance = clampDistance(
                roadConfig.getDouble("search.minimum-owned-plot-distance-blocks", 32.0D));
        int attempts = Math.max(1, Math.min(256,
                eventConfig.getInt("placement.attempts", 48)));
        int maximumGroundDifference = Math.max(0, Math.min(8,
                eventConfig.getInt("placement.maximum-ground-height-difference", 1)));
        Set<Material> roadMaterials = readMaterials(roadConfig, "detection-blocks",
                Set.of(Material.DIRT_PATH));
        BlockVector dimensions = definition.structure().getSize();
        int width = dimensions.getBlockX();
        int depth = dimensions.getBlockZ();
        int height = dimensions.getBlockY();
        List<RoadSide> sides = new ArrayList<>(List.of(RoadSide.values()));
        List<Location> locations = new ArrayList<>(4);

        for (int attempt = 0; attempt < attempts; attempt++) {
            double distance = randomRadius(minimumDistance, maximumDistance);
            double angle = ThreadLocalRandom.current().nextDouble() * Math.PI * 2.0D;
            int roadX = (int) Math.floor(playerLocation.getX() + Math.cos(angle) * distance);
            int roadZ = (int) Math.floor(playerLocation.getZ() + Math.sin(angle) * distance);
            if (!world.isChunkLoaded(roadX >> 4, roadZ >> 4)) continue;
            Block road = world.getHighestBlockAt(roadX, roadZ);
            if (!roadMaterials.contains(road.getType())
                    || !TownyWilderness.isUnclaimed(road.getLocation())
                    || !biomeMatches(world, roadX, roadZ, definition.biomes())) {
                continue;
            }

            Collections.shuffle(sides);
            for (RoadSide side : sides) {
                int[] start = siteStart(roadX, roadZ, width, depth, side);
                int x = start[0];
                int z = start[1];
                int baseY = road.getY() + 1;
                Location center = new Location(world, x + width / 2.0D, baseY,
                        z + depth / 2.0D);
                double clearance = Math.hypot(width, depth) / 2.0D;
                if (!RoadEventManager.isDistanceWithinRange(
                        horizontalDistance(center, playerLocation),
                        minimumDistance, maximumDistance)
                        || !TownyWilderness.isUnclaimed(center)
                        || !RoadEventManager.isFarFromClaimedPlots(
                                center, minimumClaimDistance + clearance)) {
                    continue;
                }
                if (isValidFootprint(world, x, baseY, z, width, height, depth,
                        road.getY(), maximumGroundDifference, definition.biomes())) {
                    locations.clear();
                    locations.add(new Location(world, x, baseY, z));
                    return new StructureSite(locations.getFirst(), width, height, depth);
                }
            }
        }
        return null;
    }

    private boolean isValidFootprint(World world, int x, int y, int z,
                                     int width, int height, int depth,
                                     int roadY, int maximumGroundDifference,
                                     Set<String> allowedBiomes) {
        if (y < world.getMinHeight() || y + height > world.getMaxHeight()) return false;
        for (int dx = 0; dx < width; dx++) {
            for (int dz = 0; dz < depth; dz++) {
                int blockX = x + dx;
                int blockZ = z + dz;
                if (!world.isChunkLoaded(blockX >> 4, blockZ >> 4)
                        || !TownyWilderness.isUnclaimed(new Location(
                                world, blockX + 0.5D, y, blockZ + 0.5D))
                        || !biomeMatches(world, blockX, blockZ, allowedBiomes)) {
                    return false;
                }
                Block ground = world.getHighestBlockAt(blockX, blockZ);
                if (!ground.getType().isSolid()
                        || Math.abs(ground.getY() - roadY) > maximumGroundDifference) {
                    return false;
                }
                for (int dy = 0; dy < height; dy++) {
                    if (!world.getBlockAt(blockX, y + dy, blockZ).getType().isAir()) return false;
                }
            }
        }
        return true;
    }

    private GeneratedStructure place(StructureDefinition definition, StructureSite site) {
        ActiveStructure active = new ActiveStructure(UUID.randomUUID(),
                site.origin().getWorld().getUID(), definition.id(),
                site.origin().getBlockX(), site.origin().getBlockY(), site.origin().getBlockZ(),
                site.sizeX(), site.sizeY(), site.sizeZ(), System.currentTimeMillis());
        try {
            definition.structure().place(site.origin(), false, StructureRotation.NONE,
                    Mirror.NONE, 0, 1.0F, new Random());
            synchronized (this) {
                activeStructures.put(active.id, active);
                if (!saveActiveStructures()) {
                    activeStructures.remove(active.id);
                    clearArea(active, site.origin().getWorld());
                    return null;
                }
                ensureCleanupTask();
            }
            return new GeneratedStructure(active.id, site.origin(), site.sizeX, site.sizeZ);
        } catch (RuntimeException exception) {
            clearArea(active, site.origin().getWorld());
            plugin.getLogger().warning("Could not place road structure '" + definition.id()
                    + "': " + exception.getMessage());
            return null;
        }
    }

    private void ensureCleanupTask() {
        if (!started || cleanupTask != null || activeStructures.isEmpty()) return;
        ConfigurationSection config = structureGenerationConfig();
        int seconds = config == null ? 30 : Math.max(5, Math.min(300,
                config.getInt("cleanup.check-interval-seconds", 30)));
        cleanupTask = plugin.getServer().getScheduler().runTaskTimer(plugin,
                this::cleanupAbandonedStructures, seconds * 20L, seconds * 20L);
    }

    private void cleanupAbandonedStructures() {
        long now = System.currentTimeMillis();
        ConfigurationSection config = structureGenerationConfig();
        int timeoutMinutes = config == null ? 10 : Math.max(1, Math.min(10_080,
                config.getInt("cleanup.idle-timeout-minutes", 10)));
        int nearbyChunks = config == null ? 1 : Math.max(0, Math.min(16,
                config.getInt("cleanup.player-radius-chunks", 1)));
        long timeoutMillis = timeoutMinutes * 60_000L;
        boolean changed = false;
        synchronized (this) {
            for (ActiveStructure active : List.copyOf(activeStructures.values())) {
                World world = Bukkit.getWorld(active.worldId);
                if (world == null) {
                    continue;
                }
                if (hasNearbyPlayer(world, active, nearbyChunks)) {
                    active.lastNearbyPlayerAt = now;
                    changed = true;
                    continue;
                }
                if (!shouldExpire(now, active.lastNearbyPlayerAt, timeoutMillis)) continue;
                clearArea(active, world);
                activeStructures.remove(active.id);
                changed = true;
                plugin.getLogger().info("Removed abandoned road structure '" + active.definitionId + "'.");
            }
            if (changed) saveActiveStructures();
            if (activeStructures.isEmpty() && cleanupTask != null) {
                cleanupTask.cancel();
                cleanupTask = null;
            }
        }
    }

    private boolean hasNearbyPlayer(World world, ActiveStructure active, int radiusChunks) {
        int minimumChunkX = (active.x >> 4) - radiusChunks;
        int maximumChunkX = ((active.x + active.sizeX - 1) >> 4) + radiusChunks;
        int minimumChunkZ = (active.z >> 4) - radiusChunks;
        int maximumChunkZ = ((active.z + active.sizeZ - 1) >> 4) + radiusChunks;
        for (Player player : world.getPlayers()) {
            int playerChunkX = player.getLocation().getBlockX() >> 4;
            int playerChunkZ = player.getLocation().getBlockZ() >> 4;
            if (playerChunkX >= minimumChunkX && playerChunkX <= maximumChunkX
                    && playerChunkZ >= minimumChunkZ && playerChunkZ <= maximumChunkZ) {
                return true;
            }
        }
        return false;
    }

    private void clearArea(ActiveStructure active, World world) {
        int minimumChunkX = active.x >> 4;
        int maximumChunkX = (active.x + active.sizeX - 1) >> 4;
        int minimumChunkZ = active.z >> 4;
        int maximumChunkZ = (active.z + active.sizeZ - 1) >> 4;
        for (int chunkX = minimumChunkX; chunkX <= maximumChunkX; chunkX++) {
            for (int chunkZ = minimumChunkZ; chunkZ <= maximumChunkZ; chunkZ++) {
                world.getChunkAt(chunkX, chunkZ, true).load();
            }
        }
        for (int dx = 0; dx < active.sizeX; dx++) {
            for (int dy = 0; dy < active.sizeY; dy++) {
                for (int dz = 0; dz < active.sizeZ; dz++) {
                    world.getBlockAt(active.x + dx, active.y + dy, active.z + dz)
                            .setType(Material.AIR, false);
                }
            }
        }
    }

    private synchronized void loadActiveStructures() {
        if (activeStructuresLoaded) return;
        activeStructuresLoaded = true;
        if (!activeStructuresFile.isFile()) return;
        YamlConfiguration data = YamlConfiguration.loadConfiguration(activeStructuresFile);
        ConfigurationSection records = data.getConfigurationSection("structures");
        if (records == null) return;
        for (String id : records.getKeys(false)) {
            if (activeStructures.size() >= MAX_ACTIVE_STRUCTURES) break;
            ConfigurationSection record = records.getConfigurationSection(id);
            if (record == null) continue;
            try {
                UUID uuid = UUID.fromString(id);
                UUID worldUuid = UUID.fromString(record.getString("world", ""));
                int x = record.getInt("x");
                int y = record.getInt("y");
                int z = record.getInt("z");
                int sizeX = record.getInt("size-x");
                int sizeY = record.getInt("size-y");
                int sizeZ = record.getInt("size-z");
                if (sizeX < 1 || sizeY < 1 || sizeZ < 1
                        || sizeX > MAX_STRUCTURE_DIMENSION
                        || sizeY > MAX_STRUCTURE_DIMENSION
                        || sizeZ > MAX_STRUCTURE_DIMENSION) continue;
                activeStructures.put(uuid, new ActiveStructure(uuid, worldUuid,
                        record.getString("definition", "unknown"), x, y, z,
                        sizeX, sizeY, sizeZ, record.getLong("last-nearby-player-at",
                        System.currentTimeMillis())));
            } catch (IllegalArgumentException exception) {
                plugin.getLogger().warning("Ignoring invalid active road structure record '"
                        + id + "'.");
            }
        }
    }

    private synchronized boolean saveActiveStructures() {
        YamlConfiguration data = new YamlConfiguration();
        for (ActiveStructure active : activeStructures.values()) {
            String path = "structures." + active.id;
            data.set(path + ".world", active.worldId.toString());
            data.set(path + ".definition", active.definitionId);
            data.set(path + ".x", active.x);
            data.set(path + ".y", active.y);
            data.set(path + ".z", active.z);
            data.set(path + ".size-x", active.sizeX);
            data.set(path + ".size-y", active.sizeY);
            data.set(path + ".size-z", active.sizeZ);
            data.set(path + ".last-nearby-player-at", active.lastNearbyPlayerAt);
        }
        File parent = activeStructuresFile.getParentFile();
        if (parent != null && !parent.isDirectory() && !parent.mkdirs()) {
            plugin.getLogger().warning("Could not create road event data folder.");
            return false;
        }
        try {
            data.save(activeStructuresFile);
            return true;
        } catch (IOException exception) {
            plugin.getLogger().warning("Could not save active road structures: "
                    + exception.getMessage());
            return false;
        }
    }

    private static int[] siteStart(int roadX, int roadZ, int width, int depth, RoadSide side) {
        return switch (side) {
            case NORTH -> new int[] {roadX - width / 2, roadZ - depth};
            case SOUTH -> new int[] {roadX - width / 2, roadZ + 1};
            case WEST -> new int[] {roadX - width, roadZ - depth / 2};
            case EAST -> new int[] {roadX + 1, roadZ - depth / 2};
        };
    }

    private static int[] readSize(ConfigurationSection config, String path, int[] fallback) {
        List<Integer> values = config.getIntegerList(path);
        if (values.size() < 3) return fallback;
        return new int[] {
                Math.max(1, Math.min(MAX_STRUCTURE_DIMENSION, values.get(0))),
                Math.max(1, Math.min(MAX_STRUCTURE_DIMENSION, values.get(1))),
                Math.max(1, Math.min(MAX_STRUCTURE_DIMENSION, values.get(2)))
        };
    }

    private static Set<String> biomeKeys(List<String> values) {
        Set<String> normalized = new LinkedHashSet<>();
        if (values != null) {
            for (String value : values) {
                if (value == null || value.isBlank()) continue;
                normalized.add(normalizeBiomeKey(value));
            }
        }
        return Set.copyOf(normalized);
    }

    private static boolean biomeMatches(World world, int x, int z, Set<String> allowedBiomes) {
        return allowedBiomes.isEmpty()
                || isBiomeAllowed(world.getBiome(x, z).getKey().toString(), allowedBiomes);
    }

    private static String normalizeBiomeKey(String key) {
        String normalized = key.trim().toLowerCase(Locale.ROOT);
        return normalized.contains(":") ? normalized : NamespacedKey.MINECRAFT + ":" + normalized;
    }

    private static Set<Material> readMaterials(ConfigurationSection config, String path,
                                               Set<Material> fallback) {
        if (config == null || !config.contains(path)) return fallback;
        Set<Material> result = new LinkedHashSet<>();
        for (String value : config.getStringList(path)) {
            Material material = Material.matchMaterial(value == null ? "" : value.trim());
            if (material != null) result.add(material);
        }
        return Set.copyOf(result);
    }

    private static double clampDistance(double value) {
        return Double.isFinite(value) ? Math.max(0.0D, Math.min(2048.0D, value)) : 0.0D;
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

    private enum RoadSide {
        NORTH,
        SOUTH,
        EAST,
        WEST
    }
}
