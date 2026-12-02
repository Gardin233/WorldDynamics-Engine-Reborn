package com.thatguycy.worlddynamicsengine.ideology.doctrine.calculator;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * 验证 {@code ProselytizingDoctrineCalculator} 的预期行为及关键边界条件。
 */
class ProselytizingDoctrineCalculatorTest {
    @Test
    void computesSharedBonusFromCompliantAttitudeValue() {
        assertEquals(3, ProselytizingDoctrineCalculator.calculateJoinBonus(3, 1, 2));
        assertEquals(12, ProselytizingDoctrineCalculator.calculateJoinBonus(3, 4, 5));
    }

    @Test
    void doesNotRewardFirstFollowerOrNonPositiveAttitude() {
        assertEquals(0, ProselytizingDoctrineCalculator.calculateJoinBonus(1, 1, 1));
        assertEquals(0, ProselytizingDoctrineCalculator.calculateJoinBonus(0, 1, 2));
        assertEquals(0, ProselytizingDoctrineCalculator.calculateJoinBonus(1, 0, 2));
    }

    @Test
    void capsBonusToMoodRange() {
        assertEquals(100, ProselytizingDoctrineCalculator.calculateJoinBonus(10, 100, 2));
    }
}
