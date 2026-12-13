package com.thatguycy.worlddynamicsengine.manager.menu;

import com.thatguycy.worlddynamicsengine.model.WDEnation;
import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import java.util.ArrayList;
import java.util.List;
import org.bukkit.entity.Player;

final class GovernanceMenuSupport {
    private final WorldDynamicsEngine plugin;

    GovernanceMenuSupport(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
    }

    static com.palmergames.bukkit.towny.object.Town playerTown(Player player) {
        return com.palmergames.bukkit.towny.TownyAPI.getInstance().getTown(player);
    }

    private String kingNation(Player player) {
        var town = playerTown(player);
        var nation = town == null ? null : town.getNationOrNull();
        return nation != null && nation.getKing() != null
                && player.getUniqueId().equals(nation.getKing().getUUID()) ? nation.getName() : null;
    }

    boolean memberOfNation(Player player, String name) {
        var town = playerTown(player);
        return town != null && town.getNationOrNull() != null && town.getNationOrNull().getName().equalsIgnoreCase(name);
    }

    boolean nationRole(Player player, String name, String role) {
        WDEnation nation = plugin.getNationManager().getNation(name);
        if (nation == null || !memberOfNation(player, name)) return false;
        return switch (role) {
            case "king" -> name.equalsIgnoreCase(kingNation(player));
            case "government" -> player.getName().equalsIgnoreCase(nation.getGovernmentLeader());
            case "army" -> player.getName().equalsIgnoreCase(nation.getArmyCommander());
            case "executive" -> plugin.getNationManager().hasNationExecutiveAuthority(name, player.getName());
            case "leader_change" -> plugin.getNationManager()
                    .hasNationLeaderChangeAuthority(name, player.getName());
            case "regime_change" -> plugin.getNationManager()
                    .hasNationGovernmentChangeAuthority(name, player.getName());
            case "authority" -> nationRole(player, name, "executive") || nationRole(player, name, "government")
                    || nationRole(player, name, "army");
            default -> false;
        };
    }

    List<String> nationResidents(String name) {
        var nation = plugin.getNationManager().getTownyNation(name);
        return nation == null ? List.of() : nation.getTowns().stream().flatMap(t -> t.getResidents().stream())
                .map(r -> r.getName()).distinct().sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }

    List<String> faithChoices() {
        List<String> choices = new ArrayList<>(List.of("none"));
        choices.addAll(plugin.getReligionManager().getAllReligionNames());
        return choices;
    }
}
