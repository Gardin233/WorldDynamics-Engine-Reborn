package com.thatguycy.worlddynamicsengine.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.List;
import java.util.Map;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

/**
 * 验证 {@code CraftEngineBloodLootConfig} 的预期行为及关键边界条件。
 */
class CraftEngineBloodLootConfigTest {
    private static final String CRAFTENGINE_BLOOD_CONFIG =
            "craftengine/resources/万邦演进引擎/configuration/blood.yml";

    @Test
    void entityDropsMatchPlayerDropPoolAndPreserveVanillaDrops() {
        FileConfiguration ceConfig = YamlConfiguration.loadConfiguration(new File(CRAFTENGINE_BLOOD_CONFIG));
        FileConfiguration playerConfig = YamlConfiguration.loadConfiguration(
                new File("src/main/resources/config/gameplay/drops.yml"));
        String sourcePath = "vanilla_loot.world_dynamics_engine:human_blood_drops";

        assertEquals("entity_death", ceConfig.getString(sourcePath + ".type"));
        assertEquals("none", ceConfig.getString(sourcePath + ".overwrite"));
        assertTrue(ceConfig.getStringList(sourcePath + ".target").containsAll(List.of(
                "minecraft:villager",
                "minecraft:wandering_trader",
                "minecraft:pillager",
                "minecraft:vindicator",
                "minecraft:evoker",
                "minecraft:illusioner")));

        List<Map<?, ?>> pools = ceConfig.getMapList(sourcePath + ".loot.pools");
        assertEquals(1, pools.size());
        Map<?, ?> pool = pools.getFirst();
        assertEquals(3, ((Number) pool.get("rolls")).intValue());
        @SuppressWarnings("unchecked")
        List<Map<?, ?>> entityEntries = (List<Map<?, ?>>) pool.get("entries");
        List<Map<?, ?>> playerEntries = playerConfig.getMapList("playerDrops.pool");
        assertEquals(2, entityEntries.size());
        assertEquals(2, playerEntries.size());
        for (Map<?, ?> playerEntry : playerEntries) {
            assertEquals(1, playerEntry.get("amount"));
            assertEquals(1, ((Number) playerEntry.get("dropChance")).intValue());
            assertTrue(entityEntries.stream().anyMatch(entityEntry ->
                    playerEntry.get("id").equals(entityEntry.get("item"))
                            && "1".equals(String.valueOf(entityEntry.get("weight")))));
        }
        assertFalse(ceConfig.getBoolean(sourcePath + ".overwrite"));
    }
}
