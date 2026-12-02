package com.thatguycy.worlddynamicsengine.model;

import java.util.List;

/** 模因在包含上下限的心情范围内提供的一项效果标识。 */
public record IdeologyMemeMoodEffect(int minimumMood, int maximumMood, List<String> effectIds) {
    public IdeologyMemeMoodEffect {
        minimumMood = Math.max(0, Math.min(100, minimumMood));
        maximumMood = Math.max(minimumMood, Math.min(100, maximumMood));
        effectIds = effectIds == null ? List.of() : List.copyOf(effectIds);
    }

    public boolean matches(int mood) {
        return mood >= minimumMood && mood <= maximumMood;
    }
}
