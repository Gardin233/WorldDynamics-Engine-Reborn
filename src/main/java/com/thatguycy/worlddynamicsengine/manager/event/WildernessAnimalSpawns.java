package com.thatguycy.worlddynamicsengine.manager.event;

import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.object.WorldCoord;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import org.bukkit.Location;

/** Picks spawn locations for wilderness animal groups along a town's claimed-plot border. */
final class WildernessAnimalSpawns {

    private WildernessAnimalSpawns() {
    }

    static Location findGroupCenter(Town town, int attempts, Random random) {
        List<WorldCoord> wildernessPlots = WildernessPlots.findBordering(town);
        if (wildernessPlots.isEmpty()) {
            return null;
        }

        Collections.shuffle(wildernessPlots, random);
        for (int attempt = 0; attempt < Math.max(1, attempts); attempt++) {
            WorldCoord plot = wildernessPlots.get(attempt % wildernessPlots.size());
            Location candidate = WildernessPlots.randomSafeLocation(plot, random);
            if (candidate != null) {
                return candidate;
            }
        }
        return null;
    }

    static List<Location> findBorderLocations(Town town, int count, int attemptsPerLocation,
                                              Random random) {
        if (count <= 0) {
            return List.of();
        }
        List<WorldCoord> wildernessPlots = WildernessPlots.findBordering(town);
        if (wildernessPlots.isEmpty()) {
            return List.of();
        }
        int attempts = Math.max(1, Math.min(200, attemptsPerLocation));
        List<Location> locations = new ArrayList<>();
        for (int mob = 0; mob < count; mob++) {
            for (int attempt = 0; attempt < attempts; attempt++) {
                WorldCoord plot = wildernessPlots.get(random.nextInt(wildernessPlots.size()));
                Location candidate = WildernessPlots.randomSafeLocation(plot, random);
                if (candidate != null && isSeparated(candidate, locations)) {
                    locations.add(candidate);
                    break;
                }
            }
        }
        return List.copyOf(locations);
    }

    static List<Location> findGroupLocations(Location center, int count, int groupRadius,
                                             int attemptsPerAnimal, Random random) {
        if (center == null || center.getWorld() == null || count <= 0) {
            return List.of();
        }
        List<Location> locations = new ArrayList<>();
        locations.add(center);
        int radiusLimit = Math.max(1, groupRadius);
        int attempts = Math.max(1, attemptsPerAnimal);
        for (int animal = 1; animal < count; animal++) {
            for (int attempt = 0; attempt < attempts; attempt++) {
                double angle = random.nextDouble() * Math.PI * 2.0D;
                double radius = 1.0D + random.nextDouble() * Math.max(0, radiusLimit - 1);
                int x = center.getBlockX() + (int) Math.round(Math.cos(angle) * radius);
                int z = center.getBlockZ() + (int) Math.round(Math.sin(angle) * radius);
                Location candidate = WildernessPlots.safeLocation(center.getWorld(), x, z);
                if (candidate != null && isSeparated(candidate, locations)) {
                    locations.add(candidate);
                    break;
                }
            }
        }
        return List.copyOf(locations);
    }

    private static boolean isSeparated(Location candidate, List<Location> locations) {
        for (Location location : locations) {
            if (!candidate.getWorld().equals(location.getWorld())) {
                continue;
            }
            double dx = candidate.getX() - location.getX();
            double dz = candidate.getZ() - location.getZ();
            if (dx * dx + dz * dz < 0.81D) {
                return false;
            }
        }
        return true;
    }
}
