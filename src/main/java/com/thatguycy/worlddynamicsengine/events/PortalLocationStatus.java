package com.thatguycy.worlddynamicsengine.events;

/**
 *
 * 计算传送门相对于玩家的位置、方向及距离信息。
 */
final class PortalLocationStatus {
    private static final String[] DIRECTIONS = {"南", "东南", "东", "东北", "北", "西北", "西", "西南"};

    private PortalLocationStatus() {
    }

    static String format(String targetWorld, int targetX, int targetY, int targetZ,
                         String viewerWorld, double viewerX, double viewerY, double viewerZ) {
        String coordinates = targetWorld + " " + targetX + " " + targetY + " " + targetZ;
        if (!targetWorld.equals(viewerWorld)) {
            return "门 " + coordinates + " | 距离: 不同世界";
        }

        double deltaX = targetX + 0.5D - viewerX;
        double deltaZ = targetZ + 0.5D - viewerZ;
        String direction = Math.abs(deltaX) < 1.0D && Math.abs(deltaZ) < 1.0D
                ? "门口" : compassDirection(deltaX, deltaZ);
        double deltaY = targetY + 0.5D - viewerY;
        long distance = Math.round(Math.sqrt(
                deltaX * deltaX + deltaY * deltaY + deltaZ * deltaZ));
        return "门 " + coordinates + " | " + direction + " " + distance + "格";
    }

    private static String compassDirection(double deltaX, double deltaZ) {
        double angle = Math.toDegrees(Math.atan2(deltaX, deltaZ));
        int index = Math.floorMod((int) Math.round(angle / 45.0D), DIRECTIONS.length);
        return DIRECTIONS[index];
    }
}
