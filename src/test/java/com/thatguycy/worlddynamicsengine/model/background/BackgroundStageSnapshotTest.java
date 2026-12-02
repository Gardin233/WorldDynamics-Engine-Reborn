package com.thatguycy.worlddynamicsengine.model.background;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thatguycy.worlddynamicsengine.model.WDEresident;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/**
 * 验证 {@code BackgroundStageSnapshot} 的预期行为及关键边界条件。
 */
class BackgroundStageSnapshotTest {
    @Test
    void roundTripsBothStagesAndAppliedRewardMarkers() {
        UUID id = UUID.randomUUID();
        WDEresident source = new WDEresident(id, "Ada");
        source.setChildhoodBackgroundId("farm_child");
        source.setBackgroundTitle(RoleBackgroundStage.CHILDHOOD, "Farm child");
        source.setBackgroundStory(RoleBackgroundStage.CHILDHOOD, "Raised near the fields.");
        source.setBackgroundSkillPoints(RoleBackgroundStage.CHILDHOOD,
                Map.of("auraskills/farming", 5));
        source.setAdulthoodBackgroundId("frontier_farmer");
        source.setBackgroundTitle(RoleBackgroundStage.ADULTHOOD, "Frontier farmer");
        source.setBackgroundStory(RoleBackgroundStage.ADULTHOOD, "Settled the border.");
        source.setBackgroundSkillPoints(RoleBackgroundStage.ADULTHOOD,
                Map.of("auraskills/farming", 3, "auraskills/foraging", 2));
        source.setRoleBackgroundId("legacy_role");
        source.setRoleBackgroundTitle("Legacy title");
        source.setRoleBackgroundStory("Legacy story");
        source.setRoleBackgroundSkillPoints(Map.of("auraskills/mining", 5));
        source.markBackgroundBonusApplied("role-background:legacy_role");
        source.markBackgroundBonusApplied("background-stage:childhood:farm_child");
        source.markBackgroundBonusApplied("background-stage:adulthood:frontier_farmer");

        BackgroundStageSnapshot serialized =
                new BackgroundStageSnapshot(BackgroundStageSnapshot.capture(source).serialize());
        WDEresident restored = new WDEresident(id, "Ada");
        serialized.applyTo(restored);

        assertEquals("farm_child", restored.getChildhoodBackgroundId());
        assertEquals("frontier_farmer", restored.getAdulthoodBackgroundId());
        assertEquals("Raised near the fields.",
                restored.getBackgroundStory(RoleBackgroundStage.CHILDHOOD));
        assertEquals(Map.of("auraskills/farming", 3, "auraskills/foraging", 2),
                restored.getBackgroundSkillPoints(RoleBackgroundStage.ADULTHOOD));
        assertEquals("legacy_role", restored.getRoleBackgroundId());
        assertEquals("Legacy story", restored.getRoleBackgroundStory());
        assertEquals(Set.of("role-background:legacy_role",
                        "background-stage:childhood:farm_child",
                        "background-stage:adulthood:frontier_farmer"),
                restored.getAppliedBackgroundBonusIds());
        assertTrue(serialized.hasSelectedData());
    }
}
