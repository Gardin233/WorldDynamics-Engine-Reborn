package com.thatguycy.worlddynamicsengine.command.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.thatguycy.worlddynamicsengine.manager.ideology.mood.MentalCollapseManager.ManualCollapseResult;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AdminCommandCollapseResultTest {
    @Test
    void mapsManualCollapseFailuresToSpecificLocaleAndAuditKeys() {
        assertNull(AdminCommand.manualCollapseFailureKey(ManualCollapseResult.STARTED));
        assertEquals(Map.of(
                ManualCollapseResult.CULTURE_DISABLED, "admin_collapse_culture_disabled",
                ManualCollapseResult.PLAYER_OFFLINE, "admin_collapse_player_offline",
                ManualCollapseResult.RESIDENT_NOT_FOUND, "admin_collapse_resident_not_found",
                ManualCollapseResult.UNKNOWN_EFFECT, "admin_collapse_unknown_effect",
                ManualCollapseResult.EFFECT_DISABLED, "admin_collapse_effect_disabled",
                ManualCollapseResult.ALREADY_ACTIVE, "admin_collapse_already_active",
                ManualCollapseResult.NO_ELIGIBLE_FOOD, "admin_collapse_no_eligible_food",
                ManualCollapseResult.DEHUMANIZATION_REQUIRED,
                "admin_collapse_dehumanization_required",
                ManualCollapseResult.START_FAILED, "admin_collapse_start_failed"),
                failureKeys());
    }

    private static Map<ManualCollapseResult, String> failureKeys() {
        return Map.of(
                ManualCollapseResult.CULTURE_DISABLED,
                AdminCommand.manualCollapseFailureKey(ManualCollapseResult.CULTURE_DISABLED),
                ManualCollapseResult.PLAYER_OFFLINE,
                AdminCommand.manualCollapseFailureKey(ManualCollapseResult.PLAYER_OFFLINE),
                ManualCollapseResult.RESIDENT_NOT_FOUND,
                AdminCommand.manualCollapseFailureKey(ManualCollapseResult.RESIDENT_NOT_FOUND),
                ManualCollapseResult.UNKNOWN_EFFECT,
                AdminCommand.manualCollapseFailureKey(ManualCollapseResult.UNKNOWN_EFFECT),
                ManualCollapseResult.EFFECT_DISABLED,
                AdminCommand.manualCollapseFailureKey(ManualCollapseResult.EFFECT_DISABLED),
                ManualCollapseResult.ALREADY_ACTIVE,
                AdminCommand.manualCollapseFailureKey(ManualCollapseResult.ALREADY_ACTIVE),
                ManualCollapseResult.NO_ELIGIBLE_FOOD,
                AdminCommand.manualCollapseFailureKey(ManualCollapseResult.NO_ELIGIBLE_FOOD),
                ManualCollapseResult.DEHUMANIZATION_REQUIRED,
                AdminCommand.manualCollapseFailureKey(ManualCollapseResult.DEHUMANIZATION_REQUIRED),
                ManualCollapseResult.START_FAILED,
                AdminCommand.manualCollapseFailureKey(ManualCollapseResult.START_FAILED));
    }
}
