package com.thatguycy.worlddynamicsengine.tools.listener;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.Test;

class SpearDamageListenerTest {
    @Test
    void recognizesAllSpearMaterialsButNotTridents() {
        assertTrue(SpearDamageListener.isSpear(Material.WOODEN_SPEAR));
        assertTrue(SpearDamageListener.isSpear(Material.STONE_SPEAR));
        assertTrue(SpearDamageListener.isSpear(Material.COPPER_SPEAR));
        assertTrue(SpearDamageListener.isSpear(Material.IRON_SPEAR));
        assertTrue(SpearDamageListener.isSpear(Material.GOLDEN_SPEAR));
        assertTrue(SpearDamageListener.isSpear(Material.DIAMOND_SPEAR));
        assertTrue(SpearDamageListener.isSpear(Material.NETHERITE_SPEAR));
        assertFalse(SpearDamageListener.isSpear(Material.TRIDENT));
        assertFalse(SpearDamageListener.isSpear(Material.DIAMOND_SWORD));
    }

    @Test
    void readsConfiguredMultiplierAndLeavesUnlistedTargetsUnchanged() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("spear-damage.multipliers.HORSE", 1.5D);
        config.set("spear-damage.multipliers.PLAYER", 0.8D);

        assertEquals(1.5D, SpearDamageListener.getMultiplier(EntityType.HORSE, config));
        assertEquals(0.8D, SpearDamageListener.getMultiplier(EntityType.PLAYER, config));
        assertEquals(1.0D, SpearDamageListener.getMultiplier(EntityType.ZOMBIE, config));
    }
}
