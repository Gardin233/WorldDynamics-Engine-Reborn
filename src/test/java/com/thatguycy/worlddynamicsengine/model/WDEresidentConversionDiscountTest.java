package com.thatguycy.worlddynamicsengine.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.UUID;
import org.junit.jupiter.api.Test;

class WDEresidentConversionDiscountTest {
    @Test
    void conversionDiscountPersistsAndOnlyAppliesToItsFaithBeforeExpiry() {
        WDEresident resident = new WDEresident(UUID.randomUUID(), "Convert");
        resident.grantConversionDiscount("New Faith", 0.5D, 20_000L);

        WDEresident restored = new WDEresident(resident.serialize());

        assertEquals(0.5D, restored.getConversionDiscountPercent("New Faith", 19_999L), 0D);
        assertEquals(0D, restored.getConversionDiscountPercent("Other Faith", 19_999L), 0D);
        assertEquals(0D, restored.getConversionDiscountPercent("New Faith", 20_000L), 0D);
    }

    @Test
    void conversionDiscountCanBeConsumed() {
        WDEresident resident = new WDEresident(UUID.randomUUID(), "Convert");
        resident.grantConversionDiscount("New Faith", 0.5D, 20_000L);

        resident.clearConversionDiscount();

        assertEquals(0D, resident.getConversionDiscountPercent("New Faith", 10_000L), 0D);
        assertEquals(0L, resident.getConversionDiscountExpiresAt());
    }
}
