package com.thatguycy.worlddynamicsengine.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Random;
import org.junit.jupiter.api.Test;

/**
 * 验证 {@code ZombieSiegeComposition} 的预期行为及关键边界条件。
 */
class ZombieSiegeCompositionTest {
    @Test
    void zombieCountScalesWithStrengthAndRespectsTheConfiguredLimit() {
        assertEquals(1, ZombieSiegeComposition.zombieCount(1, 1.0D, 60));
        assertEquals(15, ZombieSiegeComposition.zombieCount(10, 1.5D, 60));
        assertEquals(100, ZombieSiegeComposition.zombieCount(100, 1.0D, 200));
        assertEquals(0, ZombieSiegeComposition.zombieCount(0, 1.0D, 60));
    }

    @Test
    void equipmentQualityCeilingRisesWithStrength() {
        assertEquals(0, ZombieSiegeComposition.maximumTierIndex(9, 10));
        assertEquals(1, ZombieSiegeComposition.maximumTierIndex(10, 10));
        assertEquals(5, ZombieSiegeComposition.maximumTierIndex(100, 10));
    }

    @Test
    void equipmentTierIsWithinStrengthCeilingForEverySlot() {
        ZombieSiegeComposition.EquipmentTier tier = ZombieSiegeComposition.rollTier(
                20, 10, new Random(1L));
        ZombieSiegeComposition.EquipmentRoll roll = ZombieSiegeComposition.rollEquipment(
                tier, 1.0D, 1.0D, new Random(2L));

        assertNotNull(roll.weapon());
        assertNotNull(roll.helmet());
        assertNotNull(roll.chestplate());
        assertNotNull(roll.leggings());
        assertNotNull(roll.boots());
        int maximumTier = ZombieSiegeComposition.maximumTierIndex(20, 10);
        assertTrue(roll.weapon().ordinal() <= maximumTier);
        assertTrue(roll.helmet().ordinal() <= maximumTier);
        assertTrue(roll.chestplate().ordinal() <= maximumTier);
        assertTrue(roll.leggings().ordinal() <= maximumTier);
        assertTrue(roll.boots().ordinal() <= maximumTier);
        assertEquals(roll.weapon(), roll.helmet());
        assertEquals(roll.weapon(), roll.chestplate());
        assertEquals(roll.weapon(), roll.leggings());
        assertEquals(roll.weapon(), roll.boots());
    }

    @Test
    void foldingMergesOnlyZombiesWithTheSameEquipmentTier() {
        var pending = java.util.List.of(
                new RaidComposition.PendingMob(
                        org.bukkit.entity.EntityType.ZOMBIE, 1, 0, 1),
                new RaidComposition.PendingMob(
                        org.bukkit.entity.EntityType.ZOMBIE, 1, 0, 1),
                new RaidComposition.PendingMob(
                        org.bukkit.entity.EntityType.ZOMBIE, 2, 0, 1));

        var folded = RaidComposition.fold(pending, 1, new Random(3L));

        assertEquals(2, folded.size());
        assertEquals(3, folded.stream().mapToInt(RaidComposition.PendingMob::memberCount).sum());
        assertEquals(1, folded.stream().filter(mob -> mob.mergeCount() == 1).count());
    }

    @Test
    void zeroEquipmentChancesLeaveAllSlotsEmpty() {
        ZombieSiegeComposition.EquipmentTier tier = ZombieSiegeComposition.rollTier(
                100, 10, new Random(2L));
        ZombieSiegeComposition.EquipmentRoll roll = ZombieSiegeComposition.rollEquipment(
                tier, 0.0D, 0.0D, new Random(3L));

        assertNull(roll.weapon());
        assertNull(roll.helmet());
        assertNull(roll.chestplate());
        assertNull(roll.leggings());
        assertNull(roll.boots());
    }
}
