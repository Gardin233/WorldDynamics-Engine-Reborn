package com.thatguycy.worlddynamicsengine.manager.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GuildSkillTreeLayoutTest {
    @Test
    void bundledFarmerLayoutDefinesMultipleMultiSkillTrees(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("farmers.xml");
        try (var input = getClass().getClassLoader()
                .getResourceAsStream("config/guilds/ui/farmers.xml")) {
            Files.copy(input, file);
        }

        GuildSkillTreeLayout layout = GuildSkillTreeLayout.load(file.toFile(), List.of(
                "crop_rotation", "improved_tools", "seed_selection", "fertilizer_studies",
                "fertilizer_crops", "fertilizer_saplings", "fertilizer_bamboo"), ignored -> {});

        assertEquals(List.of("cultivation", "fertilizer"),
                layout.orderedTrees(List.of("crop_rotation", "improved_tools", "seed_selection",
                        "fertilizer_studies", "fertilizer_crops", "fertilizer_saplings",
                        "fertilizer_bamboo")).stream()
                        .map(GuildSkillTreeLayout.Tree::id).toList());
        var trees = layout.orderedTrees(List.of("crop_rotation", "improved_tools", "seed_selection",
                "fertilizer_studies", "fertilizer_crops", "fertilizer_saplings", "fertilizer_bamboo"));
        assertEquals("WHEAT", trees.getFirst().icon());
        assertEquals("BONE_MEAL", trees.getLast().icon());
        assertEquals(3, trees.getFirst().nodes().size());
        assertEquals(4, trees.getLast().nodes().size());
    }

    @Test
    void loadsGroupedTreesAndOrdersNodesByLayer(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("fishers.xml");
        Files.writeString(file, """
                <?xml version="1.0" encoding="UTF-8"?>
                <guild-skill-tree type="fishers" title="渔业科技" width="800" height="500">
                  <nodes>
                    <tree id="coastal" name="沿岸渔业" icon="ce:fishing:anchor">
                      <node id="net_mending" x="200" y="80" icon="STRING"/>
                      <node id="deep_water_fishing" x="600" y="180" icon="FISHING_ROD" layer="3"/>
                    </tree>
                    <tree id="processing" name="鱼获加工">
                      <node id="fish_preservation" x="400" y="300" icon="BARREL"/>
                    </tree>
                  </nodes>
                </guild-skill-tree>
                """);

        GuildSkillTreeLayout layout = GuildSkillTreeLayout.load(
                file.toFile(), List.of("fish_preservation", "net_mending", "deep_water_fishing"),
                ignored -> {});

        assertEquals("渔业科技", layout.title());
        assertEquals(800, layout.width());
        assertEquals(500, layout.height());
        List<GuildSkillTreeLayout.Tree> trees = layout.orderedTrees(List.of(
                "fish_preservation", "net_mending", "deep_water_fishing"));
        assertEquals(List.of("coastal", "processing"), trees.stream()
                .map(GuildSkillTreeLayout.Tree::id).toList());
        assertEquals("沿岸渔业", trees.getFirst().name());
        assertEquals("ce:fishing:anchor", trees.getFirst().icon());
        assertEquals("ENCHANTED_BOOK", trees.getLast().icon());
        assertEquals(List.of("net_mending", "deep_water_fishing"), trees.getFirst().nodes().stream()
                .map(GuildSkillTreeLayout.TreeNode::id).toList());
        assertEquals(3, trees.getFirst().nodes().getLast().layer());
        assertEquals(600, trees.getFirst().nodes().getLast().x());
    }

    @Test
    void treatsLegacyFlatNodesAsOneTreeAndAddsMissingSkills(@TempDir Path folder) throws Exception {
        Path file = folder.resolve("legacy.xml");
        Files.writeString(file, """
                <guild-skill-tree type="farmers" width="720" height="420">
                  <nodes>
                    <node id="root_skill" x="360" y="80" icon="WHEAT"/>
                    <node id="next_skill" x="360" y="190" icon="HOE"/>
                  </nodes>
                </guild-skill-tree>
                """);
        GuildSkillTreeLayout layout = GuildSkillTreeLayout.load(
                file.toFile(), List.of("root_skill", "next_skill", "new_skill"), ignored -> {});

        List<GuildSkillTreeLayout.Tree> trees = layout.orderedTrees(
                List.of("root_skill", "next_skill", "new_skill"));
        assertEquals(1, trees.size());
        assertEquals("main", trees.getFirst().id());
        assertEquals(List.of("root_skill", "next_skill", "new_skill"),
                trees.getFirst().nodes().stream().map(GuildSkillTreeLayout.TreeNode::id).toList());
        assertEquals(List.of(1, 2, 3),
                trees.getFirst().nodes().stream().map(GuildSkillTreeLayout.TreeNode::layer).toList());
    }

    @Test
    void createsSingleFallbackTreeWhenLayoutIsMissing(@TempDir Path folder) {
        GuildSkillTreeLayout layout = GuildSkillTreeLayout.load(
                folder.resolve("missing.xml").toFile(), List.of("first", "second"), ignored -> {});
        List<GuildSkillTreeLayout.Tree> trees = layout.orderedTrees(List.of("first", "second"));

        assertEquals(1, trees.size());
        assertEquals("main", trees.getFirst().id());
        assertEquals(List.of("first", "second"),
                trees.getFirst().nodes().stream().map(GuildSkillTreeLayout.TreeNode::id).toList());
    }
}
