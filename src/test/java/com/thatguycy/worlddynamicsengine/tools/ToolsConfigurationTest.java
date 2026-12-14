package com.thatguycy.worlddynamicsengine.tools;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ToolsConfigurationTest {
    @Test
    void defaultsVisitGateOnAndEnchantmentFilterOffWithMendingBlocked() {
        ToolsConfiguration config = ToolsConfiguration.load(null);

        assertTrue(config.townSpawnRequiresPriorVisit());
        assertFalse(config.enchantmentBookFilterEnabled());
        assertEquals(Set.of("minecraft:mending"), config.blockedEnchantments());
    }

    @Test
    void loadsYamlFilterAndNormalizesEnchantmentIds() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("town-spawn.require-prior-visit", false);
        yaml.set("enchantment-book-filter.enabled", true);
        yaml.set("enchantment-book-filter.blocked-enchantments",
                java.util.List.of("MENDING", "custom:forbidden"));

        ToolsConfiguration config = ToolsConfiguration.load(yaml);

        assertFalse(config.townSpawnRequiresPriorVisit());
        assertTrue(config.enchantmentBookFilterEnabled());
        assertEquals(Set.of("minecraft:mending", "custom:forbidden"),
                config.blockedEnchantments());
    }

    @Test
    void migratesLegacyXmlSettingsIntoYamlWithoutReplacingExistingValues(@TempDir Path folder)
            throws Exception {
        Path file = folder.resolve("tools.xml");
        Files.writeString(file, """
                <?xml version="1.0" encoding="UTF-8"?>
                <tools>
                  <townSpawn><requirePriorVisit>true</requirePriorVisit></townSpawn>
                  <enchantmentBookFilter>
                    <enabled>false</enabled>
                    <blockedEnchantments>
                      <enchantment>MENDING</enchantment>
                      <enchantment>custom:forbidden</enchantment>
                    </blockedEnchantments>
                  </enchantmentBookFilter>
                </tools>
                """);

        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("town-spawn.require-prior-visit", false);
        assertTrue(ToolsLegacyXmlMigrator.migrate(file.toFile(), yaml, false, null));

        ToolsConfiguration config = ToolsConfiguration.load(yaml);
        assertFalse(config.townSpawnRequiresPriorVisit());
        assertFalse(config.enchantmentBookFilterEnabled());
        assertEquals(Set.of("minecraft:mending", "custom:forbidden"),
                config.blockedEnchantments());
    }

    @Test
    void importsLegacyXmlDefaultsWhenYamlWasJustCreated(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("tools.xml");
        Files.writeString(file, """
                <?xml version="1.0" encoding="UTF-8"?>
                <tools>
                  <townSpawn><requirePriorVisit>false</requirePriorVisit></townSpawn>
                  <enchantmentBookFilter>
                    <enabled>true</enabled>
                    <blockedEnchantments>
                      <enchantment>minecraft:mending</enchantment>
                    </blockedEnchantments>
                  </enchantmentBookFilter>
                </tools>
                """);
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("town-spawn.require-prior-visit", true);
        yaml.set("enchantment-book-filter.enabled", false);
        yaml.set("enchantment-book-filter.blocked-enchantments",
                java.util.List.of("minecraft:mending"));

        assertTrue(ToolsLegacyXmlMigrator.migrate(file.toFile(), yaml, true, null));

        ToolsConfiguration config = ToolsConfiguration.load(yaml);
        assertFalse(config.townSpawnRequiresPriorVisit());
        assertTrue(config.enchantmentBookFilterEnabled());
        assertEquals(Set.of("minecraft:mending"), config.blockedEnchantments());
    }
}
