package com.thatguycy.worlddynamicsengine.ideology.mood;



/** 归属于特定戒律态度的一项加权心情变化。 */
public record DoctrineMoodEntry(String doctrineId, String attitudeId, boolean compliant, int moodChange) {
    public String source() {
        return "doctrine|" + doctrineId + "|" + attitudeId + "|"
                + (compliant ? "compliant" : "violation");
    }
}
