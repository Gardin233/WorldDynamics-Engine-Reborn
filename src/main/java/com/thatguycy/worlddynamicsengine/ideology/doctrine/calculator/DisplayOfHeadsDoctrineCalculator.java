package com.thatguycy.worlddynamicsengine.ideology.doctrine.calculator;

import java.util.Locale;
import java.util.Set;
import org.bukkit.Material;

/** 根据陈列头颅戒律对附近的头颅方块进行分类。 */
public final class DisplayOfHeadsDoctrineCalculator {
    private static final Set<Material> HEAD_BLOCKS = Set.of(
            Material.CREEPER_HEAD,
            Material.CREEPER_WALL_HEAD,
            Material.DRAGON_HEAD,
            Material.DRAGON_WALL_HEAD,
            Material.PIGLIN_HEAD,
            Material.PIGLIN_WALL_HEAD,
            Material.PLAYER_HEAD,
            Material.PLAYER_WALL_HEAD,
            Material.SKELETON_SKULL,
            Material.SKELETON_WALL_SKULL,
            Material.WITHER_SKELETON_SKULL,
            Material.WITHER_SKELETON_WALL_SKULL,
            Material.ZOMBIE_HEAD,
            Material.ZOMBIE_WALL_HEAD);

    private DisplayOfHeadsDoctrineCalculator() {}

    public static boolean isHeadBlock(Material material) {
        return material != null && HEAD_BLOCKS.contains(material);
    }

    public static Boolean assess(String attitude, boolean hasNearbyHead) {
        String localId = localId(attitude);
        return switch (localId) {
            case "disgust" -> !hasNearbyHead;
            case "crave" -> hasNearbyHead;
            default -> null;
        };
    }

    private static String localId(String attitude) {
        if (attitude == null || attitude.isBlank()) return "";
        int separator = attitude.lastIndexOf('/');
        return (separator < 0 ? attitude : attitude.substring(separator + 1))
                .trim().toLowerCase(Locale.ROOT);
    }
}
