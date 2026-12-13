package com.thatguycy.worlddynamicsengine.manager.war;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.model.WDEtown;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 记录连续的所有权区间，不虚构升级前的历史。
 */
public final class TownOwnershipHistory {
    private TownOwnershipHistory() {}

    /**
     * Marks whether the plugin has enough lineage data to prove a town has never joined a nation.
     */
    public static void initializeHonorLineage(WDEtown town, boolean createdDuringRuntime) {
        if (town == null) return;
        var history = town.getOwnershipHistory();
        boolean knownNationOwner = isNationOwner(town.getNationName())
                || isNationOwner(String.valueOf(history.get("owner")));
        if (history.get("intervals") instanceof List<?> savedIntervals) {
            knownNationOwner |= savedIntervals.stream()
                    .filter(Map.class::isInstance)
                    .map(Map.class::cast)
                    .anyMatch(interval -> isNationOwner(String.valueOf(interval.get("owner"))));
        }
        if (knownNationOwner) {
            history.put("honorsEverNationMember", true);
            history.put("honorsLineageKnown", true);
        } else if (createdDuringRuntime) {
            history.putIfAbsent("honorsEverNationMember", false);
            history.put("honorsLineageKnown", true);
        } else if (!history.containsKey("honorsLineageKnown")) {
            history.put("honorsLineageKnown", false);
        }
    }

    public static boolean isHonorFreeCity(WDEtown town) {
        if (town == null) return false;
        Map<String, Object> history = town.getOwnershipHistory();
        if (!Boolean.TRUE.equals(history.get("honorsLineageKnown"))
                || Boolean.TRUE.equals(history.get("honorsEverNationMember"))) {
            return false;
        }
        if (isNationOwner(town.getNationName()) || isNationOwner(String.valueOf(history.get("owner")))) {
            return false;
        }
        if (history.get("intervals") instanceof List<?> intervals) {
            return intervals.stream().filter(Map.class::isInstance).map(Map.class::cast)
                    .noneMatch(interval -> isNationOwner(String.valueOf(interval.get("owner"))));
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    private static List<Map<String, Object>> intervals(WDEtown town) {
        Object raw = town.getOwnershipHistory().get("intervals");
        if (raw instanceof List<?> list) return (List<Map<String, Object>>) list;
        var list = new ArrayList<Map<String, Object>>();
        town.getOwnershipHistory().put("intervals", list);
        return list;
    }

    public static void change(WorldDynamicsEngine plugin, WDEtown town, String owner) {
        owner = owner == null ? "None" : owner;
        var history = town.getOwnershipHistory();
        if (isNationOwner(owner)) {
            history.put("honorsEverNationMember", true);
            history.put("honorsLineageKnown", true);
        }
        if (owner.equalsIgnoreCase(String.valueOf(history.get("owner")))) return;
        long now = System.currentTimeMillis();
        String world = plugin.getWarConfig().getString("reasons.reconquest.world", "world");
        var date = plugin.getWarTruceClock().currentDate(world);
        if (history.get("since") instanceof Number since && history.get("owner") instanceof String previous
                && !"None".equalsIgnoreCase(previous)) {
            Map<String, Object> interval = new LinkedHashMap<>();
            interval.put("owner", previous);
            interval.put("realDays", Math.max(0D, (now - since.longValue()) / 86_400_000D));
            if (date != null && world.equals(history.get("world"))
                    && date.calendarSignature().equals(history.get("signature"))
                    && history.get("sinceDay") instanceof Number day) {
                interval.put("seasonDays", Math.max(0L, date.dayNumber() - day.longValue()));
            }
            intervals(town).add(interval);
        }
        history.put("owner", owner);
        history.put("since", now);
        history.remove("sinceDay");
        history.remove("signature");
        history.put("world", world);
        if (date != null) {
            history.put("sinceDay", date.dayNumber());
            history.put("signature", date.calendarSignature());
        }
    }

    public static boolean qualifies(WorldDynamicsEngine plugin, WDEtown town, String formerOwner) {
        double minimum = Math.max(0D, plugin.getWarConfig().getDouble("reasons.reconquest.minimumDays", 7D));
        boolean seasonal = "REALISTIC_SEASONS".equalsIgnoreCase(
                plugin.getWarConfig().getString("reasons.reconquest.clock", "REAL_TIME"));
        return qualifies(town, formerOwner, minimum, seasonal);
    }

    public static boolean qualifies(WDEtown town, String formerOwner, double minimum, boolean seasonal) {
        for (var interval : intervals(town)) {
            if (!formerOwner.equalsIgnoreCase(String.valueOf(interval.get("owner")))) continue;
            Object days = seasonal && interval.get("seasonDays") instanceof Number
                    ? interval.get("seasonDays") : interval.get("realDays");
            if (days instanceof Number number && number.doubleValue() > minimum) return true;
        }
        return false;
    }

    public static void renameNation(WDEtown town, String oldName, String newName) {
        var history = town.getOwnershipHistory();
        if (oldName.equalsIgnoreCase(String.valueOf(history.get("owner")))) history.put("owner", newName);
        for (var interval : intervals(town)) {
            if (oldName.equalsIgnoreCase(String.valueOf(interval.get("owner")))) interval.put("owner", newName);
        }
    }

    private static boolean isNationOwner(String owner) {
        return owner != null && !owner.isBlank() && !"none".equalsIgnoreCase(owner)
                && !"null".equalsIgnoreCase(owner);
    }
}
