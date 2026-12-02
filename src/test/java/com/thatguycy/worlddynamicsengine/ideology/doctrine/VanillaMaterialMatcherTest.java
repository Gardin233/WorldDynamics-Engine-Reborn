package com.thatguycy.worlddynamicsengine.ideology.doctrine;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.bukkit.Material;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

/**
 * 验证 {@code VanillaMaterialMatcher} 的预期行为及关键边界条件。
 */
class VanillaMaterialMatcherTest {
    @BeforeAll
    static void startMockServer() {
        MockBukkit.mock();
    }

    @AfterAll
    static void stopMockServer() {
        MockBukkit.unmock();
    }

    @Test
    void expandsOreLogAndSaplingWildcards() {
        var ores = VanillaMaterialMatcher.expand("*_ORE",
                material -> material.name().endsWith("_ORE"));
        var logs = VanillaMaterialMatcher.expand("*_LOG",
                material -> material.name().endsWith("_LOG"));
        var crimsonStems = VanillaMaterialMatcher.expand("*CRIMSON_STEM",
                material -> material.name().endsWith("CRIMSON_STEM"));
        var saplings = VanillaMaterialMatcher.expand("*_SAPLING", material -> true);

        assertTrue(ores.contains(Material.NETHER_GOLD_ORE));
        assertTrue(ores.contains(Material.DEEPSLATE_DIAMOND_ORE));
        assertFalse(ores.contains(Material.ANCIENT_DEBRIS));
        assertTrue(logs.contains(Material.STRIPPED_OAK_LOG));
        assertFalse(logs.contains(Material.OAK_PLANKS));
        assertTrue(crimsonStems.contains(Material.CRIMSON_STEM));
        assertTrue(crimsonStems.contains(Material.STRIPPED_CRIMSON_STEM));
        assertFalse(crimsonStems.contains(Material.MUSHROOM_STEM));
        assertTrue(saplings.contains(Material.OAK_SAPLING));
        assertTrue(saplings.contains(Material.PALE_OAK_SAPLING));
    }

    @Test
    void matchingIsCaseInsensitiveAndSupportsSingleCharacterWildcard() {
        assertTrue(VanillaMaterialMatcher.expand("*_sapling", material -> true)
                .contains(Material.CHERRY_SAPLING));
        assertTrue(VanillaMaterialMatcher.expand("OAK_SAPLIN?", material -> true)
                .contains(Material.OAK_SAPLING));
        assertTrue(VanillaMaterialMatcher.expand("ANCIENT_DEBRIS", material -> true)
                .contains(Material.ANCIENT_DEBRIS));
    }
}
