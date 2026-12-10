package com.thatguycy.worlddynamicsengine.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class RandomTextWeaponClassifierTest {
    @Test
    void classifiesConfiguredMaterialPatternsAsTynanWeaponCarriers() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("melee.materials", List.of("*_SWORD", "*_AXE", "MACE"));
        config.set("ranged.materials", List.of("BOW", "CROSSBOW", "TRIDENT"));

        assertEquals(RandomTextWeaponClassifier.MELEE_CARRIER_ID,
                RandomTextWeaponClassifier.carrierId(Material.DIAMOND_SWORD, null, config));
        assertEquals(RandomTextWeaponClassifier.RANGED_CARRIER_ID,
                RandomTextWeaponClassifier.carrierId(Material.CROSSBOW, null, config));
        assertNull(RandomTextWeaponClassifier.carrierId(Material.DIAMOND, null, config));
    }

    @Test
    void classifiesNamespacedCraftEngineIdsWithWildcards() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("melee.craft-engine-items", List.of("my_pack:*_blade"));
        config.set("ranged.craft-engine-items", List.of("my_pack:rifle_*"));

        assertEquals(RandomTextWeaponClassifier.MELEE_CARRIER_ID,
                RandomTextWeaponClassifier.carrierId(Material.PAPER, "my_pack:steel_blade", config));
        assertEquals(RandomTextWeaponClassifier.RANGED_CARRIER_ID,
                RandomTextWeaponClassifier.carrierId(Material.PAPER, "my_pack:rifle_02", config));
        assertNull(RandomTextWeaponClassifier.carrierId(Material.PAPER, "other_pack:rifle_02", config));
    }

    @Test
    void classificationCanBeDisabledAndMeleeWinsOverOverlappingRules() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("enabled", false);
        config.set("melee.materials", List.of("TRIDENT"));
        config.set("ranged.materials", List.of("TRIDENT"));

        assertNull(RandomTextWeaponClassifier.carrierId(Material.TRIDENT, null, config));

        config.set("enabled", true);
        assertEquals(RandomTextWeaponClassifier.MELEE_CARRIER_ID,
                RandomTextWeaponClassifier.carrierId(Material.TRIDENT, null, config));
    }
}
