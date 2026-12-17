package com.thatguycy.worlddynamicsengine.manager.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class GuildTreeGeometryTest {
    @Test
    void overviewHasOneEntryPerGroupedTree() {
        var trees = IntStream.range(0, GuildTreeGeometry.PER_PAGE)
                .mapToObj(i -> new GuildSkillTreeLayout.Tree("tree_" + i, "Tree " + i, "ROOT_" + i,
                        List.of(new GuildSkillTreeLayout.TreeNode("skill_" + i, 360, i, 1, "BOOK"),
                                new GuildSkillTreeLayout.TreeNode("child_" + i, 360, i + 1, 2, "BOOK"))))
                .toList();
        var view = GuildTreeGeometry.overview(200, trees);

        assertEquals(GuildTreeGeometry.Kind.CENTER, view.spots().getFirst().kind());
        assertEquals(1 + 2 * trees.size(), view.spots().size());
        for (int i = 0; i < trees.size(); i++) {
            var head = view.spots().get(1 + 2 * i);
            var preview = view.spots().get(2 + 2 * i);
            assertEquals(GuildTreeGeometry.Kind.TREE, head.kind());
            assertEquals(GuildTreeGeometry.Kind.TREE_PREVIEW, preview.kind());
            assertEquals(trees.get(i).id(), head.id());
            assertEquals(head.id(), preview.id());
            assertEquals(trees.get(i).icon(), head.icon());
            assertEquals(trees.get(i).icon(), preview.icon());
        }
        for (var spot : view.spots()) {
            assertEquals(0, spot.y() % 9);
            assertTrue(spot.x() >= 0 && spot.x() + GuildTreeGeometry.NODE < view.width());
            assertTrue(spot.y() >= 0 && spot.y() + GuildTreeGeometry.NODE <= view.height());
        }
    }

    @Test
    void branchRendersGroupedSkillsAndPrerequisiteConnectors() {
        var first = new GuildSkillTreeLayout.TreeNode("seed", 360, 40, 1, "WHEAT");
        var second = new GuildSkillTreeLayout.TreeNode("improved", 540, 100, 2, "HOE");
        var tree = new GuildSkillTreeLayout.Tree("cultivation", "Cultivation", "ROOT_HOE",
                List.of(first, second));
        var branch = GuildTreeGeometry.branch(360, 720, tree,
                id -> "improved".equals(id) ? "seed" : "");

        assertEquals(List.of(GuildTreeGeometry.Kind.TREE, GuildTreeGeometry.Kind.SKILL,
                        GuildTreeGeometry.Kind.SKILL),
                branch.spots().stream().map(GuildTreeGeometry.Spot::kind).toList());
        assertEquals(List.of("cultivation", "seed", "improved"),
                branch.spots().stream().map(GuildTreeGeometry.Spot::id).toList());
        assertEquals(6, branch.edges().size());
        var root = branch.spots().getFirst();
        assertEquals(180, root.cx());
        assertEquals("ROOT_HOE", root.icon());
        assertEquals(180, branch.spots().get(1).cx());
        assertEquals(270, branch.spots().get(2).cx());
        assertEquals(GuildTreeGeometry.LAYER,
                branch.spots().get(1).cy() - branch.spots().get(2).cy());
        assertEquals(0, branch.maxOffset());
        assertTrue(branch.spots().get(2).y() + GuildTreeGeometry.NODE
                <= GuildTreeGeometry.VIEW_HEIGHT);
    }

    @Test
    void tallTreeCanScrollByLayer() {
        var nodes = IntStream.rangeClosed(1, 5)
                .mapToObj(layer -> new GuildSkillTreeLayout.TreeNode(
                        "skill_" + layer, 360, layer * 60, layer, "BOOK"))
                .toList();
        var tree = new GuildSkillTreeLayout.Tree("tall", "Tall", "ROOT_BOOK", nodes);
        var view = GuildTreeGeometry.branch(360, 720, tree, ignored -> "");

        assertEquals(3 * GuildTreeGeometry.LAYER, view.maxOffset());
        assertTrue(view.spots().stream().filter(
                spot -> spot.kind() == GuildTreeGeometry.Kind.SKILL).count() == 5);
    }
}
