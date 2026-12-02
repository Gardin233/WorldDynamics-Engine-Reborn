package com.thatguycy.worlddynamicsengine.events;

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
 * 查找与城镇已认领地块边界相邻的未认领荒野地块，并选择安全的
 * 生成位置。多个荒野事件（袭击、难民、家畜、狂躁动物及
 * 下界入侵传送门）共用此工具。
 */
final class WildernessPlots {
    private static final int[][] CARDINAL_DIRECTIONS = {
            {1, 0}, {-1, 0}, {0, 1}, {0, -1}
    };

    private WildernessPlots() {
    }

    /** 返回与城镇认领地块四向相邻的未认领地块。 */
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

    /** 在指定地块内随机选择安全位置；没有安全位置时返回 null。 */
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
     * 若 (x, z) 处地面安全（脚部和头部空间可通行、脚下为固体方块，
     * 未认领荒野），否则返回 null。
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
