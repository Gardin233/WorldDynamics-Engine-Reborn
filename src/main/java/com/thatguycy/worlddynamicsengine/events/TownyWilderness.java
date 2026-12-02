package com.thatguycy.worlddynamicsengine.events;

import com.palmergames.bukkit.towny.TownyAPI;
import org.bukkit.Location;

/** 供其他模块共用的检查，用于判断位置是否位于所有 Towny 城镇和已认领地块之外。 */
final class TownyWilderness {
    private TownyWilderness() {
    }

    static boolean isUnclaimed(Location location) {
        if (location == null || location.getWorld() == null) {
            return false;
        }
        TownyAPI towny = TownyAPI.getInstance();
        return towny.getTown(location) == null && towny.getTownBlock(location) == null;
    }
}
