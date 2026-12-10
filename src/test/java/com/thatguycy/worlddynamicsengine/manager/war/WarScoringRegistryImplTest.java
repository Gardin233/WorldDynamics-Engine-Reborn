package com.thatguycy.worlddynamicsengine.manager.war;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thatguycy.worlddynamicsengine.api.war.WarScoringProvider;
import java.util.List;
import java.util.OptionalDouble;
import org.bukkit.event.server.PluginDisableEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

class WarScoringRegistryImplTest {
    @BeforeEach
    void startMockServer() {
        MockBukkit.mock();
    }

    @AfterEach
    void stopMockServer() {
        MockBukkit.unmock();
    }

    @Test
    void selectedProviderSuppliesDirectionalScoreDifference() {
        var host = MockBukkit.createMockPlugin("WDER");
        var owner = MockBukkit.createMockPlugin("ExternalWars");
        var registry = new WarScoringRegistryImpl(host, () -> "external_wars",
                (first, second) -> OptionalDouble.of(2D), ignored -> {});
        WarScoringProvider provider = new WarScoringProvider() {
            @Override
            public String id() {
                return "external_wars";
            }

            @Override
            public OptionalDouble scoreDifference(String firstSide, String secondSide) {
                return OptionalDouble.of(firstSide.equals("North") ? 15D : -15D);
            }
        };

        assertTrue(registry.register(owner, provider));
        assertEquals(15D, registry.scoreDifference("North", "South").orElseThrow());
        assertEquals(-15D, registry.scoreDifference("South", "North").orElseThrow());
        assertEquals(List.of("default", "external_wars"), registry.registeredFormatIds());
    }

    @Test
    void formatCanOnlyBeRemovedByItsOwnerAndIsRemovedWhenOwnerDisables() {
        var host = MockBukkit.createMockPlugin("WDER");
        var owner = MockBukkit.createMockPlugin("ExternalWars");
        var other = MockBukkit.createMockPlugin("OtherPlugin");
        var registry = new WarScoringRegistryImpl(host, () -> "default",
                (first, second) -> OptionalDouble.empty(), ignored -> {});
        WarScoringProvider provider = new WarScoringProvider() {
            @Override
            public String id() {
                return "external_wars";
            }

            @Override
            public OptionalDouble scoreDifference(String firstSide, String secondSide) {
                return OptionalDouble.empty();
            }
        };

        assertTrue(registry.register(owner, provider));
        assertFalse(registry.unregister(other, "external_wars"));
        assertTrue(registry.registeredFormatIds().contains("external_wars"));

        registry.onPluginDisable(new PluginDisableEvent(owner));

        assertFalse(registry.registeredFormatIds().contains("external_wars"));
    }

    @Test
    void builtInDefaultUsesTheNativeScoringFunction() {
        var host = MockBukkit.createMockPlugin("WDER");
        var registry = new WarScoringRegistryImpl(host, () -> "default",
                (first, second) -> OptionalDouble.of(first.equals("North") ? 8D : -8D), ignored -> {});

        assertEquals(8D, registry.scoreDifference("North", "South").orElseThrow());
        assertTrue(registry.scoreDifference("North", "North").isEmpty());
    }

    @Test
    void unavailableSelectedFormatReturnsEmptyForContextualFallback() {
        var host = MockBukkit.createMockPlugin("WDER");
        var registry = new WarScoringRegistryImpl(host, () -> "not_loaded",
                (first, second) -> OptionalDouble.of(8D), ignored -> {});

        assertTrue(registry.scoreDifference("North", "South").isEmpty());
    }
}
