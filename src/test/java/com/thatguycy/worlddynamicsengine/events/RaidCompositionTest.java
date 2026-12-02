package com.thatguycy.worlddynamicsengine.events;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.EnumMap;
import java.util.Map;
import java.util.Random;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.Test;

/**
 * 验证 {@code RaidComposition} 的预期行为及关键边界条件。
 */
class RaidCompositionTest {
    @Test
    void lineupNeverSpendsMorePointsThanAvailable() {
        Map<EntityType, Integer> costs = new EnumMap<>(EntityType.class);
        costs.put(EntityType.PILLAGER, 1);
        costs.put(EntityType.VINDICATOR, 2);
        costs.put(EntityType.WITCH, 4);
        costs.put(EntityType.EVOKER, 8);
        costs.put(EntityType.RAVAGER, 10);

        var lineup = RaidComposition.create(11, costs, 40, new Random(7));
        int spent = lineup.stream().mapToInt(costs::get).sum();

        assertTrue(!lineup.isEmpty());
        assertTrue(spent <= 11);
        assertTrue(lineup.stream().allMatch(RaidComposition::isRaidType));
    }

    @Test
    void respectsMaximumMobCountAndUnavailableBudget() {
        Map<EntityType, Integer> costs = Map.of(EntityType.PILLAGER, 1);

        assertEquals(2, RaidComposition.create(4, costs, 2, new Random(1)).size());
        assertTrue(RaidComposition.create(0, costs, 2, new Random(1)).isEmpty());
    }

    @Test
    void pendingPoolIsFilledBeforeApplyingSpawnLimit() {
        List<RaidComposition.PendingMob> pending = RaidComposition.createPending(
                8, Map.of(EntityType.PILLAGER, 1), new Random(1));

        assertEquals(8, pending.size());
        assertEquals(3, RaidComposition.selectForSpawn(pending, 3, new Random(1)).size());
    }

    @Test
    void foldsOnlyMobsOfEqualQualityAndTracksMergedValues() {
        List<RaidComposition.PendingMob> pending = List.of(
                new RaidComposition.PendingMob(EntityType.VINDICATOR, 2, 0, 1),
                new RaidComposition.PendingMob(EntityType.WITCH, 2, 0, 1),
                new RaidComposition.PendingMob(EntityType.PILLAGER, 1, 0, 1));

        List<RaidComposition.PendingMob> folded = RaidComposition.fold(pending, 1, new Random(1));

        assertEquals(2, folded.size());
        RaidComposition.PendingMob merged = folded.stream()
                .filter(mob -> mob.quality() == 2)
                .findFirst()
                .orElseThrow();
        assertEquals(1, merged.mergeCount());
        assertEquals(2, merged.memberCount());
    }

    @Test
    void strengthThresholdControlsAvailableFoldCount() {
        assertEquals(0, RaidComposition.foldsForStrength(19, 20, 2));
        assertEquals(1, RaidComposition.foldsForStrength(20, 20, 2));
        assertEquals(2, RaidComposition.foldsForStrength(60, 20, 2));
        assertEquals(0, RaidComposition.foldsForStrength(100, 0, 2));
    }
}
