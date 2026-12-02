package com.thatguycy.worlddynamicsengine.events;

import java.util.Random;
import org.bukkit.Material;

/** 根据事件强度预算调整僵尸数量和装备品质。 */
final class ZombieSiegeComposition {
    /**
     * 定义围城僵尸可使用的装备品阶。
     */
    enum EquipmentTier {
        WOODEN(Material.WOODEN_SWORD, Material.LEATHER_HELMET, Material.LEATHER_CHESTPLATE,
                Material.LEATHER_LEGGINGS, Material.LEATHER_BOOTS),
        STONE(Material.STONE_SWORD, Material.CHAINMAIL_HELMET, Material.CHAINMAIL_CHESTPLATE,
                Material.CHAINMAIL_LEGGINGS, Material.CHAINMAIL_BOOTS),
        IRON(Material.IRON_SWORD, Material.IRON_HELMET, Material.IRON_CHESTPLATE,
                Material.IRON_LEGGINGS, Material.IRON_BOOTS),
        GOLDEN(Material.GOLDEN_SWORD, Material.GOLDEN_HELMET, Material.GOLDEN_CHESTPLATE,
                Material.GOLDEN_LEGGINGS, Material.GOLDEN_BOOTS),
        DIAMOND(Material.DIAMOND_SWORD, Material.DIAMOND_HELMET, Material.DIAMOND_CHESTPLATE,
                Material.DIAMOND_LEGGINGS, Material.DIAMOND_BOOTS),
        NETHERITE(Material.NETHERITE_SWORD, Material.NETHERITE_HELMET, Material.NETHERITE_CHESTPLATE,
                Material.NETHERITE_LEGGINGS, Material.NETHERITE_BOOTS);

        private final Material weapon;
        private final Material helmet;
        private final Material chestplate;
        private final Material leggings;
        private final Material boots;

        EquipmentTier(Material weapon, Material helmet, Material chestplate,
                      Material leggings, Material boots) {
            this.weapon = weapon;
            this.helmet = helmet;
            this.chestplate = chestplate;
            this.leggings = leggings;
            this.boots = boots;
        }

        Material weapon() { return weapon; }
        Material helmet() { return helmet; }
        Material chestplate() { return chestplate; }
        Material leggings() { return leggings; }
        Material boots() { return boots; }
    }

    /**
     * 封装一次装备品阶抽取结果及其装备配置。
     */
    record EquipmentRoll(EquipmentTier weapon, EquipmentTier helmet, EquipmentTier chestplate,
                         EquipmentTier leggings, EquipmentTier boots) {
    }

    private ZombieSiegeComposition() {
    }

    static int zombieCount(int strengthPoints, double zombiesPerPoint, int maximumZombies) {
        if (strengthPoints <= 0 || maximumZombies <= 0
                || !Double.isFinite(zombiesPerPoint) || zombiesPerPoint <= 0.0D) {
            return 0;
        }
        double scaled = Math.ceil(strengthPoints * zombiesPerPoint);
        return (int) Math.min(maximumZombies, Math.max(1.0D, scaled));
    }

    static int maximumTierIndex(int strengthPoints, int pointsPerTier) {
        if (strengthPoints <= 0) return 0;
        int safePointsPerTier = Math.max(1, pointsPerTier);
        return Math.min(EquipmentTier.values().length - 1, strengthPoints / safePointsPerTier);
    }

    static EquipmentTier rollTier(int strengthPoints, int pointsPerTier, Random random) {
        int maximumTierIndex = maximumTierIndex(strengthPoints, pointsPerTier);
        return EquipmentTier.values()[random.nextInt(maximumTierIndex + 1)];
    }

    static EquipmentRoll rollEquipment(EquipmentTier tier, double weaponChance,
                                       double armorPieceChance, Random random) {
        return new EquipmentRoll(
                rollSlot(tier, weaponChance, random),
                rollSlot(tier, armorPieceChance, random),
                rollSlot(tier, armorPieceChance, random),
                rollSlot(tier, armorPieceChance, random),
                rollSlot(tier, armorPieceChance, random));
    }

    private static EquipmentTier rollSlot(EquipmentTier tier, double chance, Random random) {
        if (!Double.isFinite(chance) || random.nextDouble() >= Math.max(0.0D, Math.min(1.0D, chance))) {
            return null;
        }
        return tier;
    }
}
