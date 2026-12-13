package com.thatguycy.worlddynamicsengine.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class WDEGuildOrderTest {
    @Test
    void orderPersistsItsEscrowAndCompletionState() {
        UUID guildUuid = UUID.randomUUID();
        UUID publisherUuid = UUID.randomUUID();
        UUID fulfillerUuid = UUID.randomUUID();
        WDEGuildOrder order = new WDEGuildOrder(UUID.randomUUID(), guildUuid,
                WDEGuildOrder.Kind.PLAYER, "WHEAT", 32, new BigDecimal("75.00"),
                new BigDecimal("3.5"), publisherUuid, "Requester", 100L);

        order.complete(fulfillerUuid);
        WDEGuildOrder restored = new WDEGuildOrder(new LinkedHashMap<>(order.serialize()));

        assertEquals(WDEGuildOrder.State.COMPLETED, restored.getState());
        assertEquals(publisherUuid, restored.getPublisherUuid());
        assertEquals(fulfillerUuid, restored.getCompletedBy());
        assertEquals(new BigDecimal("75.00"), restored.getReward());
        assertEquals(BigDecimal.ZERO, restored.getExperienceReward());
        assertThrows(IllegalStateException.class, () -> restored.complete(UUID.randomUUID()));
    }

    @Test
    void cancelledOrdersCanOnlyBeReopenedForCompensation() {
        WDEGuildOrder order = new WDEGuildOrder(UUID.randomUUID(), UUID.randomUUID(),
                WDEGuildOrder.Kind.PLAYER, "COD", 4, BigDecimal.TEN, new BigDecimal("2.0"),
                UUID.randomUUID(), "Requester", 100L);

        order.cancel();
        assertEquals(WDEGuildOrder.State.CANCELLED, order.getState());
        assertThrows(IllegalStateException.class, () -> order.complete(UUID.randomUUID()));
        order.reopen();
        assertEquals(WDEGuildOrder.State.OPEN, order.getState());
        order.complete(UUID.randomUUID());
        assertThrows(IllegalStateException.class, order::cancel);
    }

    @Test
    void migratesLegacyOrderTechnologyPointsToExperienceReward() {
        WDEGuildOrder original = new WDEGuildOrder(UUID.randomUUID(), UUID.randomUUID(),
                WDEGuildOrder.Kind.AI, "COAL", 8, BigDecimal.TEN,
                new BigDecimal("5.0"), null, "AI", 100L);
        var legacy = new LinkedHashMap<>(original.serialize());
        legacy.remove("experienceReward");
        legacy.put("technologyPoints", 5);

        WDEGuildOrder restored = new WDEGuildOrder(legacy);

        assertEquals(new BigDecimal("5"), restored.getExperienceReward());
        assertFalse(restored.serialize().containsKey("technologyPoints"));
    }

    @Test
    void playerOrderExperienceIsAlwaysZeroIncludingLegacyOrders() {
        WDEGuildOrder current = new WDEGuildOrder(UUID.randomUUID(), UUID.randomUUID(),
                WDEGuildOrder.Kind.PLAYER, "BREAD", 4, BigDecimal.TEN,
                new BigDecimal("9.0"), UUID.randomUUID(), "Requester", "world_nether", "coins", 100L);
        var legacy = new LinkedHashMap<>(current.serialize());
        legacy.put("experienceReward", "12.5");

        WDEGuildOrder restored = new WDEGuildOrder(legacy);

        assertEquals(BigDecimal.ZERO, current.getExperienceReward());
        assertEquals(BigDecimal.ZERO, restored.getExperienceReward());
        assertEquals("world_nether", restored.getPublisherWorldName());
        assertEquals("coins", restored.getEscrowCurrencyName());
    }
}
