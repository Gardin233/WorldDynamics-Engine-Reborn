package com.thatguycy.worlddynamicsengine.model;

import java.util.LinkedHashMap;
import java.util.Map;
import org.bukkit.configuration.serialization.ConfigurationSerializable;
import org.bukkit.configuration.serialization.SerializableAs;

/** 保存尚未提交的外交信件或契约草稿。 */
@SerializableAs("DiplomacyDraft")
public final class DiplomacyDraft implements ConfigurationSerializable {
    private final Map<String, Object> data;

    public DiplomacyDraft(Map<String, Object> data) {
        this.data = new LinkedHashMap<>(data);
    }

    public String value(String key) {
        return String.valueOf(data.getOrDefault(key, ""));
    }

    @Override
    public Map<String, Object> serialize() {
        return new LinkedHashMap<>(data);
    }

    public static DiplomacyDraft deserialize(Map<String, Object> data) {
        return new DiplomacyDraft(data);
    }
}
