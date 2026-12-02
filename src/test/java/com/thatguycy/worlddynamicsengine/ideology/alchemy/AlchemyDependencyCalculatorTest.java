package com.thatguycy.worlddynamicsengine.ideology.alchemy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.bukkit.potion.PotionEffectType;
import org.junit.jupiter.api.Test;

/**
 * 验证 {@code AlchemyDependencyCalculator} 的预期行为及关键边界条件。
 */
class AlchemyDependencyCalculatorTest {
    @Test
    void satisfactionMapsToFourConfiguredStages() {
        assertEquals(AlchemyDependencyCalculator.Stage.SATISFIED,
                AlchemyDependencyCalculator.stageAt(75, 75, 50, 25));
        assertEquals(AlchemyDependencyCalculator.Stage.DEFICIENT,
                AlchemyDependencyCalculator.stageAt(50, 75, 50, 25));
        assertEquals(AlchemyDependencyCalculator.Stage.CRAVING,
                AlchemyDependencyCalculator.stageAt(25, 75, 50, 25));
        assertEquals(AlchemyDependencyCalculator.Stage.MADNESS,
                AlchemyDependencyCalculator.stageAt(24.9, 75, 50, 25));
    }

    @Test
    void consecutiveDrinksRaiseDependencyChanceUntilConfiguredMaximum() {
        assertEquals(10, AlchemyDependencyCalculator.dependencyChancePercent(1, 10, 10, 100));
        assertEquals(20, AlchemyDependencyCalculator.dependencyChancePercent(2, 10, 10, 100));
        assertEquals(30, AlchemyDependencyCalculator.dependencyChancePercent(3, 10, 10, 100));
        assertEquals(100, AlchemyDependencyCalculator.dependencyChancePercent(20, 10, 10, 100));
        assertEquals(25, AlchemyDependencyCalculator.dependencyChancePercent(5, 80, 10, 25));
    }

    @Test
    void dependencyStagesMapToTheirPotionDebuffs() {
        assertNull(AlchemyDependencyCalculator.debuffFor(AlchemyDependencyCalculator.Stage.SATISFIED));
        assertEquals(PotionEffectType.WEAKNESS,
                AlchemyDependencyCalculator.debuffFor(AlchemyDependencyCalculator.Stage.DEFICIENT));
        assertEquals(PotionEffectType.SLOWNESS,
                AlchemyDependencyCalculator.debuffFor(AlchemyDependencyCalculator.Stage.CRAVING));
        assertEquals(PotionEffectType.MINING_FATIGUE,
                AlchemyDependencyCalculator.debuffFor(AlchemyDependencyCalculator.Stage.MADNESS));
    }

    @Test
    void madnessDecayPreservesFractionalProgressAndStopsAtZero() {
        var firstHalf = AlchemyDependencyCalculator.decayDependency(5, 0.0D, 0.5D, 1.0D);
        assertEquals(5, firstHalf.dependencyPercent());
        assertEquals(0.5D, firstHalf.fractionalRemainder(), 1.0E-9D);

        var secondHalf = AlchemyDependencyCalculator.decayDependency(
                firstHalf.dependencyPercent(), firstHalf.fractionalRemainder(), 0.5D, 1.0D);
        assertEquals(4, secondHalf.dependencyPercent());
        assertEquals(0.0D, secondHalf.fractionalRemainder(), 1.0E-9D);

        var exhausted = AlchemyDependencyCalculator.decayDependency(1, 0.75D, 1.0D, 1.0D);
        assertEquals(0, exhausted.dependencyPercent());
        assertEquals(0.0D, exhausted.fractionalRemainder(), 1.0E-9D);
    }

    @Test
    void madnessDecayIgnoresInvalidOrNegativeElapsedRates() {
        var unchanged = AlchemyDependencyCalculator.decayDependency(25, 0.0D, -1.0D, 10.0D);
        assertEquals(25, unchanged.dependencyPercent());
        assertEquals(0.0D, unchanged.fractionalRemainder(), 1.0E-9D);
    }

}
