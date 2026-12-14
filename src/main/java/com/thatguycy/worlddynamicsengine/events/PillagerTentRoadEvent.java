package com.thatguycy.worlddynamicsengine.events;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Pillager;
import org.bukkit.entity.Player;

/** Places a configured tent and its pillager group as one road event. */
final class PillagerTentRoadEvent {
    private final WorldDynamicsEngine plugin;
    private final RoadStructureManager structureManager;

    PillagerTentRoadEvent(WorldDynamicsEngine plugin, RoadStructureManager structureManager) {
        this.plugin = plugin;
        this.structureManager = structureManager;
    }

    boolean tryStart(Player target, ConfigurationSection roadConfig,
                     ConfigurationSection eventConfig, ConfigurationSection structureConfig) {
        if (target == null || eventConfig == null
                || !eventConfig.getBoolean("enabled", true)) {
            return false;
        }

        RoadStructureManager.GeneratedStructure structure = structureManager
                .tryGenerate(target, roadConfig, structureConfig).orElse(null);
        if (structure == null) return false;

        int count = Math.max(1, Math.min(12, eventConfig.getInt("pillager-count", 4)));
        List<Location> spawnLocations = findSpawnLocations(structure, count);
        if (spawnLocations.size() != count) {
            structureManager.removeGeneratedStructure(structure);
            return false;
        }

        List<Entity> spawned = new ArrayList<>(count);
        for (Location location : spawnLocations) {
            try {
                Entity entity = location.getWorld().spawnEntity(location, EntityType.PILLAGER);
                if (!(entity instanceof Pillager pillager)) {
                    if (entity != null) entity.remove();
                    removeSpawned(spawned);
                    structureManager.removeGeneratedStructure(structure);
                    return false;
                }
                spawned.add(pillager);
                pillager.setTarget(target);
            } catch (RuntimeException exception) {
                removeSpawned(spawned);
                structureManager.removeGeneratedStructure(structure);
                plugin.getLogger().fine("Could not spawn pillager tent road event: "
                        + exception.getMessage());
                return false;
            }
        }
        return true;
    }

    private List<Location> findSpawnLocations(
            RoadStructureManager.GeneratedStructure structure, int count) {
        Location origin = structure.origin();
        World world = origin.getWorld();
        if (world == null) return List.of();

        double centerX = origin.getBlockX() + structure.sizeX() / 2.0D;
        double centerZ = origin.getBlockZ() + structure.sizeZ() / 2.0D;
        double radiusX = structure.sizeX() / 2.0D + 1.0D;
        double radiusZ = structure.sizeZ() / 2.0D + 1.0D;
        List<Location> locations = new ArrayList<>(count);
        Set<Long> occupiedColumns = new HashSet<>();
        for (int index = 0; index < count; index++) {
            double angle = 2.0D * Math.PI * index / count;
            int desiredX = (int) Math.round(centerX + Math.cos(angle) * radiusX);
            int desiredZ = (int) Math.round(centerZ + Math.sin(angle) * radiusZ);
            Location candidate = findNearbySpawnLocation(
                    world, desiredX, desiredZ, occupiedColumns);
            if (candidate == null) return List.of();
            locations.add(candidate);
            occupiedColumns.add(columnKey(candidate.getBlockX(), candidate.getBlockZ()));
        }
        return locations;
    }

    private Location findNearbySpawnLocation(World world, int desiredX, int desiredZ,
                                             Set<Long> occupiedColumns) {
        for (int radius = 0; radius <= 3; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                    int x = desiredX + dx;
                    int z = desiredZ + dz;
                    if (!world.isChunkLoaded(x >> 4, z >> 4)
                            || occupiedColumns.contains(columnKey(x, z))) {
                        continue;
                    }
                    Block ground = world.getHighestBlockAt(x, z);
                    if (!ground.getType().isSolid()) continue;
                    Block feet = ground.getRelative(0, 1, 0);
                    Block head = ground.getRelative(0, 2, 0);
                    if (!feet.isPassable() || !head.isPassable()) continue;
                    Location spawn = new Location(world, x + 0.5D, ground.getY() + 1.0D,
                            z + 0.5D);
                    if (TownyWilderness.isUnclaimed(spawn)) return spawn;
                }
            }
        }
        return null;
    }

    private static void removeSpawned(List<Entity> entities) {
        entities.forEach(Entity::remove);
    }

    private static long columnKey(int x, int z) {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }
}
