package com.thatguycy.worlddynamicsengine.manager.event;

import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.object.TownBlock;
import com.palmergames.bukkit.towny.object.WorldCoord;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.util.BoundingBox;

/**
 * Finds unclaimed wilderness plots adjacent to a town's claimed-plot border, and picks safe
 * locations within them. Shared by wilderness events (raids, refugees, livestock, maddened
 * animals, nether invasion portals).
 */
final class WildernessPlots {
    private static final int[][] CARDINAL_DIRECTIONS = {
            {1, 0}, {-1, 0}, {0, 1}, {0, -1}
    };

    private WildernessPlots() {
    }

    /** Returns unclaimed plots directly adjacent (cardinal directions) to the town's claims. */
    static List<WorldCoord> findBordering(Town town) {
        if (town == null) {
            return List.of();
        }
        World townWorld = town.getWorld();
        if (townWorld == null) {
            return List.of();
        }
        Set<WorldCoord> wildernessPlots = new HashSet<>();
        for (TownBlock townBlock : town.getTownBlocks()) {
            WorldCoord townPlot = townBlock.getWorldCoord();
            if (townPlot == null) {
                continue;
            }
            for (int[] direction : CARDINAL_DIRECTIONS) {
                WorldCoord adjacentPlot = townPlot.add(direction[0], direction[1]);
                World world = adjacentPlot.getBukkitWorld();
                if (world == null || !world.equals(townWorld)) {
                    continue;
                }
                BoundingBox bounds = adjacentPlot.getBoundingBox();
                Location plotCenter = new Location(world, bounds.getCenterX(),
                        world.getMinHeight(), bounds.getCenterZ());
                if (TownyWilderness.isUnclaimed(plotCenter)) {
                    wildernessPlots.add(adjacentPlot);
                }
            }
        }
        return new ArrayList<>(wildernessPlots);
    }

    /** Picks a random safe location inside the given plot, or null if none is safe. */
    static Location randomSafeLocation(WorldCoord plot, Random random) {
        BoundingBox bounds = plot.getBoundingBox();
        int minX = (int) Math.floor(bounds.getMinX());
        int maxX = (int) Math.ceil(bounds.getMaxX()) - 1;
        int minZ = (int) Math.floor(bounds.getMinZ());
        int maxZ = (int) Math.ceil(bounds.getMaxZ()) - 1;
        int x = minX + random.nextInt(Math.max(1, maxX - minX + 1));
        int z = minZ + random.nextInt(Math.max(1, maxZ - minZ + 1));
        return safeLocation(plot.getBukkitWorld(), x, z);
    }

    /**
     * Returns the surface location at (x, z) if it is safe (passable feet/head, solid ground,
     * unclaimed wilderness), otherwise null.
     */
    static Location safeLocation(World world, int x, int z) {
        Location location = world.getHighestBlockAt(x, z).getLocation().add(0.5D, 1.0D, 0.5D);
        if (location.getBlockY() <= world.getMinHeight()
                || location.getBlockY() + 1 >= world.getMaxHeight()
                || !location.getBlock().isPassable()
                || !location.clone().add(0.0D, 1.0D, 0.0D).getBlock().isPassable()
                || !location.clone().subtract(0.0D, 1.0D, 0.0D).getBlock().getType().isSolid()
                || !TownyWilderness.isUnclaimed(location)) {
            return null;
        }
        return location;
    }
}
