package com.thatguycy.worlddynamicsengine.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import org.junit.jupiter.api.Test;

class WeightedSelectorTest {
    @Test
    void selectsAccordingToConfiguredWeightRanges() {
        List<String> candidates = List.of("common", "rare");

        assertEquals("common", WeightedSelector.select(candidates,
                candidate -> candidate.equals("common") ? 1D : 3D, 0D));
        assertEquals("common", WeightedSelector.select(candidates,
                candidate -> candidate.equals("common") ? 1D : 3D, 0.99D));
        assertEquals("rare", WeightedSelector.select(candidates,
                candidate -> candidate.equals("common") ? 1D : 3D, 1D));
        assertEquals("rare", WeightedSelector.select(candidates,
                candidate -> candidate.equals("common") ? 1D : 3D, 3.99D));
    }

    @Test
    void zeroAndInvalidWeightsAreNotSelected() {
        List<String> candidates = List.of("disabled", "invalid");

        assertNull(WeightedSelector.select(candidates,
                candidate -> candidate.equals("disabled") ? 0D : Double.NaN));
        assertNull(WeightedSelector.select(candidates,
                candidate -> candidate.equals("disabled") ? 0D : -1D, 0D));
    }
}
