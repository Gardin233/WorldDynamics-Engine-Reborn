package com.thatguycy.worlddynamicsengine.events;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * 验证 {@code PortalLocationStatus} 的预期行为及关键边界条件。
 */
class PortalLocationStatusTest {
    @Test
    void showsGateCoordinatesAndRelativeDirectionAndDistance() {
        String status = PortalLocationStatus.format(
                "world", 100, 64, 200,
                "world", 99.5D, 64.5D, 200.5D);

        assertEquals("门 world 100 64 200 | 东 1格", status);
    }

    @Test
    void reportsWhenViewerIsInAnotherWorld() {
        String status = PortalLocationStatus.format(
                "world", 100, 64, 200,
                "world_nether", 50.0D, 70.0D, 50.0D);

        assertEquals("门 world 100 64 200 | 距离: 不同世界", status);
    }
}
