package com.thatguycy.worlddynamicsengine.manager.organization;

import com.palmergames.bukkit.towny.TownyAPI;

final class IndependenceWarRule {
    private IndependenceWarRule() {}

    static boolean isValid(String declarer, String target, String overlord) {
        if (declarer != null && declarer.startsWith("town:")) {
            var town = TownyAPI.getInstance().getTown(declarer.substring(5));
            var nation = town == null ? null : town.getNationOrNull();
            return nation != null && nation.getName().equalsIgnoreCase(target);
        }
        return overlord != null && overlord.equalsIgnoreCase(target);
    }
}
