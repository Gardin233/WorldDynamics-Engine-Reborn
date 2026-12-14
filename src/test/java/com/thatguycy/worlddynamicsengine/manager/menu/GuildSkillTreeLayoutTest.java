package com.thatguycy.worlddynamicsengine.manager.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GuildSkillTreeLayoutTest {
    @Test
    void loadsXmlCanvasAndOrdersNodesByVisualPosition(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("fishers.xml");
        Files.writeString(file, """
                <?xml version="1.0" encoding="UTF-8"?>
                <guild-skill-tree type="fishers" title="渔业科技" width="800" height="500">
                  <nodes>
                    <node id="deep_water_fishing" x="600" y="180" icon="FISHING_ROD" layer="4"/>
                    <node id="net_mending" x="200" y="80" icon="STRING"/>
                    <node id="fish_preservation" x="400" y="300" icon="BARREL"/>
                  </nodes>
                </guild-skill-tree>
                """);

        GuildSkillTreeLayout layout = GuildSkillTreeLayout.load(
                file.toFile(), List.of("fish_preservation", "net_mending", "deep_water_fishing"),
                ignored -> {});

        assertEquals("渔业科技", layout.title());
        assertEquals(800, layout.width());
        assertEquals(500, layout.height());
        assertEquals(List.of("net_mending", "deep_water_fishing", "fish_preservation"),
                layout.orderedNodes(List.of("fish_preservation", "net_mending",
                        "deep_water_fishing")).stream()
                        .map(GuildSkillTreeLayout.TreeNode::id).toList());
        assertEquals(600, layout.orderedNodes(List.of("deep_water_fishing")).getFirst().x());
        assertEquals(4, layout.layer("deep_water_fishing"));
        assertEquals(1, layout.layer("net_mending"));
    }

    @Test
    void createsCenteredFallbackNodesForSkillsMissingFromXml(@TempDir Path folder) {
        GuildSkillTreeLayout layout = GuildSkillTreeLayout.load(
                folder.resolve("missing.xml").toFile(), List.of("first", "second"), ignored -> {});

        List<GuildSkillTreeLayout.TreeNode> nodes =
                layout.orderedNodes(List.of("first", "second"));
        assertEquals(360, nodes.getFirst().x());
        assertEquals("first", nodes.getFirst().id());
        assertEquals("second", nodes.getLast().id());
    }
}
