package com.thatguycy.worlddynamicsengine.manager.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class GuildTreeGeometryTest {
    @Test
    void overviewHasExactlyOneBranchHeadAndPreviewPerSkill() {
        var skills = IntStream.range(0, GuildTreeGeometry.PER_PAGE)
                .mapToObj(i -> new GuildSkillTreeLayout.TreeNode("skill_" + i, 360, i, "BOOK"))
                .toList();
        var view = GuildTreeGeometry.overview(200, skills);

        assertEquals(GuildTreeGeometry.Kind.CENTER, view.spots().getFirst().kind());
        assertEquals(1 + 2 * skills.size(), view.spots().size());
        for (int i = 0; i < skills.size(); i++) {
            var head = view.spots().get(1 + 2 * i);
            var preview = view.spots().get(2 + 2 * i);
            assertEquals(GuildTreeGeometry.Kind.HEAD, head.kind());
            assertEquals(GuildTreeGeometry.Kind.SKILL, preview.kind());
            assertEquals(skills.get(i).id(), head.id());
            assertEquals(head.id(), preview.id());
        }
        for (var spot : view.spots()) {
            assertEquals(0, spot.y() % 9);
            assertTrue(spot.x() >= 0 && spot.x() + GuildTreeGeometry.NODE < view.width());
            assertTrue(spot.y() >= 0 && spot.y() + GuildTreeGeometry.NODE <= view.height());
        }
    }

    @Test
    void branchContainsOnlyItsOwnSkillAndScrollsInWholeLayers() {
        var skill = new GuildSkillTreeLayout.TreeNode("seed", 540, 40, "WHEAT");
        var branch = GuildTreeGeometry.branch(360, 720, skill, 4);
        assertEquals(List.of(GuildTreeGeometry.Kind.HEAD, GuildTreeGeometry.Kind.SKILL),
                branch.spots().stream().map(GuildTreeGeometry.Spot::kind).toList());
        assertTrue(branch.spots().stream().allMatch(spot -> spot.id().equals("seed")));
        var root = branch.spots().getFirst();
        var node = branch.spots().getLast();
        assertEquals(180, root.cx());
        assertEquals(270, node.cx());
        assertEquals(4 * GuildTreeGeometry.LAYER, root.y() - node.y());
        assertEquals(2 * GuildTreeGeometry.LAYER, branch.maxOffset());
        assertTrue(node.y() < branch.maxOffset());
        assertTrue(node.y() + GuildTreeGeometry.NODE <= GuildTreeGeometry.VIEW_HEIGHT);
    }
}
