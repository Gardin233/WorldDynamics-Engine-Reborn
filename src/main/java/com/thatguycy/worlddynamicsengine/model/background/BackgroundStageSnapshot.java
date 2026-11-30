package com.thatguycy.worlddynamicsengine.model.background;

import com.thatguycy.worlddynamicsengine.model.WDEresident;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.serialization.ConfigurationSerializable;
import org.bukkit.configuration.serialization.SerializableAs;

/** Persistent portion of a resident profile owned by the background-stage store. */
@SerializableAs("BackgroundStageSnapshot")
public final class BackgroundStageSnapshot implements ConfigurationSerializable {
    private final UUID userUUID;
    private final String username;
    private final Map<String, Object> values;

    public BackgroundStageSnapshot(Map<String, Object> values) {
        this.values = copy(values);
        this.userUUID = UUID.fromString(String.valueOf(this.values.get("userUUID")));
        this.username = stringValue(this.values.get("username"), "Unknown");
    }

    private BackgroundStageSnapshot(WDEresident resident) {
        Map<String, Object> state = new LinkedHashMap<>();
        state.put("userUUID", resident.getUserUUID().toString());
        state.put("username", resident.getUsername());
        state.put("childhoodBackgroundId", resident.getChildhoodBackgroundId());
        state.put("adulthoodBackgroundId", resident.getAdulthoodBackgroundId());
        state.put("childhoodBackgroundTitle", resident.getBackgroundTitle(RoleBackgroundStage.CHILDHOOD));
        state.put("adulthoodBackgroundTitle", resident.getBackgroundTitle(RoleBackgroundStage.ADULTHOOD));
        state.put("childhoodBackgroundStory", resident.getBackgroundStory(RoleBackgroundStage.CHILDHOOD));
        state.put("adulthoodBackgroundStory", resident.getBackgroundStory(RoleBackgroundStage.ADULTHOOD));
        state.put("childhoodBackgroundSkillPoints",
                resident.getBackgroundSkillPoints(RoleBackgroundStage.CHILDHOOD));
        state.put("adulthoodBackgroundSkillPoints",
                resident.getBackgroundSkillPoints(RoleBackgroundStage.ADULTHOOD));
        state.put("roleBackgroundId", resident.getRoleBackgroundId());
        state.put("roleBackgroundTitle", resident.getRoleBackgroundTitle());
        state.put("roleBackgroundStory", resident.getRoleBackgroundStory());
        state.put("roleBackgroundSkillPoints", resident.getRoleBackgroundSkillPoints());
        state.put("appliedBackgroundBonusIds",
                new LinkedHashSet<>(resident.getAppliedBackgroundBonusIds()));
        this.values = state;
        this.userUUID = resident.getUserUUID();
        this.username = resident.getUsername();
    }

    public static BackgroundStageSnapshot capture(WDEresident resident) {
        return new BackgroundStageSnapshot(resident);
    }

    public UUID userUUID() {
        return userUUID;
    }

    public String username() {
        return username;
    }

    public boolean hasSelectedData() {
        return !stringValue(values.get("childhoodBackgroundId"), "").isBlank()
                || !stringValue(values.get("adulthoodBackgroundId"), "").isBlank()
                || !stringValue(values.get("roleBackgroundId"), "").isBlank()
                || !mapValue(values.get("childhoodBackgroundSkillPoints")).isEmpty()
                || !mapValue(values.get("adulthoodBackgroundSkillPoints")).isEmpty()
                || !mapValue(values.get("roleBackgroundSkillPoints")).isEmpty()
                || !setValue(values.get("appliedBackgroundBonusIds")).isEmpty();
    }

    public void applyTo(WDEresident resident) {
        resident.setChildhoodBackgroundId(stringValue(values.get("childhoodBackgroundId"), ""));
        resident.setAdulthoodBackgroundId(stringValue(values.get("adulthoodBackgroundId"), ""));
        resident.setBackgroundTitle(RoleBackgroundStage.CHILDHOOD,
                stringValue(values.get("childhoodBackgroundTitle"), ""));
        resident.setBackgroundTitle(RoleBackgroundStage.ADULTHOOD,
                stringValue(values.get("adulthoodBackgroundTitle"), ""));
        resident.setBackgroundStory(RoleBackgroundStage.CHILDHOOD,
                stringValue(values.get("childhoodBackgroundStory"), ""));
        resident.setBackgroundStory(RoleBackgroundStage.ADULTHOOD,
                stringValue(values.get("adulthoodBackgroundStory"), ""));
        resident.setBackgroundSkillPoints(RoleBackgroundStage.CHILDHOOD,
                mapValue(values.get("childhoodBackgroundSkillPoints")));
        resident.setBackgroundSkillPoints(RoleBackgroundStage.ADULTHOOD,
                mapValue(values.get("adulthoodBackgroundSkillPoints")));
        resident.setRoleBackgroundId(stringValue(values.get("roleBackgroundId"), ""));
        resident.setRoleBackgroundTitle(stringValue(values.get("roleBackgroundTitle"), ""));
        resident.setRoleBackgroundStory(stringValue(values.get("roleBackgroundStory"), ""));
        resident.setRoleBackgroundSkillPoints(mapValue(values.get("roleBackgroundSkillPoints")));
        resident.setAppliedBackgroundBonusIds(setValue(values.get("appliedBackgroundBonusIds")));
    }

    @Override
    public Map<String, Object> serialize() {
        return copy(values);
    }

    private static Map<String, Object> copy(Map<String, Object> source) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (source != null) {
            source.forEach((key, value) -> result.put(key, copyValue(value)));
        }
        return result;
    }

    private static Object copyValue(Object value) {
        if (value instanceof ConfigurationSection section) {
            Map<String, Object> result = new LinkedHashMap<>();
            section.getValues(false).forEach((key, nested) -> result.put(key, copyValue(nested)));
            return result;
        }
        if (value instanceof Map<?, ?> source) {
            Map<String, Object> result = new LinkedHashMap<>();
            source.forEach((key, nested) -> result.put(String.valueOf(key), copyValue(nested)));
            return result;
        }
        if (value instanceof Set<?> source) {
            return new LinkedHashSet<>(source.stream().map(String::valueOf).toList());
        }
        return value;
    }

    private static String stringValue(Object value, String fallback) {
        return value == null ? fallback : String.valueOf(value);
    }

    private static Map<String, Integer> mapValue(Object value) {
        Map<String, Integer> result = new LinkedHashMap<>();
        if (value instanceof Map<?, ?> source) {
            source.forEach((key, points) -> {
                if (key != null && points instanceof Number number) {
                    result.put(String.valueOf(key), number.intValue());
                }
            });
        }
        return result;
    }

    private static Set<String> setValue(Object value) {
        Set<String> result = new LinkedHashSet<>();
        if (value instanceof Iterable<?> items) {
            items.forEach(item -> {
                if (item != null && !String.valueOf(item).isBlank()) {
                    result.add(String.valueOf(item));
                }
            });
        }
        return result;
    }
}
