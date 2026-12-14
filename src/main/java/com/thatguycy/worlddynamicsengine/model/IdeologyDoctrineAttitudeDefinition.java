package com.thatguycy.worlddynamicsengine.model;

import java.util.Objects;
import com.thatguycy.worlddynamicsengine.util.TextColors;

/**
 * 描述戒律态度、权重，以及可选的遵守或违反行为心情变化覆盖值。
 */
public class IdeologyDoctrineAttitudeDefinition {
    private final String id;
    private final String title;
    private final String lore;
    private final String color;
    private final int moodWeight;
    private final int compliantMoodChange;
    private final int violationMoodChange;
    private final String requiredMemeId;

    public IdeologyDoctrineAttitudeDefinition(String id, String title, String lore) {
        this(id, title, lore, "", 1, -1, -1);
    }

    public IdeologyDoctrineAttitudeDefinition(String id, String title, String lore, String color) {
        this(id, title, lore, color, 1, -1, -1);
    }

    public IdeologyDoctrineAttitudeDefinition(String id, String title, String lore, String color, int moodWeight) {
        this(id, title, lore, color, moodWeight, -1, -1);
    }

    public IdeologyDoctrineAttitudeDefinition(String id, String title, String lore, String color, int moodWeight,
                                              int compliantMoodChange, int violationMoodChange) {
        this(id, title, lore, color, moodWeight, compliantMoodChange, violationMoodChange, "");
    }

    public IdeologyDoctrineAttitudeDefinition(String id, String title, String lore, String color, int moodWeight,
                                              int compliantMoodChange, int violationMoodChange,
                                              String requiredMemeId) {
        this.id = id == null ? "" : id.trim();
        this.title = title == null ? "" : title.trim();
        this.lore = lore == null ? "" : lore.trim();
        this.color = color == null ? "" : color.trim();
        this.moodWeight = Math.max(0, Math.min(10, moodWeight));
        this.compliantMoodChange = clampMoodChange(compliantMoodChange);
        this.violationMoodChange = clampMoodChange(violationMoodChange);
        this.requiredMemeId = IdeologyMemeDefinition.normalizeId(requiredMemeId);
    }

    public String getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getLore() {
        return lore;
    }

    public String getColor() {
        return color;
    }

    public int getMoodWeight() {
        return moodWeight;
    }

    /** 该态度继承通用或配置的心情变化值时返回 -1。 */
    public int getCompliantMoodChange() {
        return compliantMoodChange;
    }

    /** 该态度继承通用或配置的心情变化值时返回 -1。 */
    public int getViolationMoodChange() {
        return violationMoodChange;
    }

    public String getRequiredMemeId() {
        return requiredMemeId;
    }

    private static int clampMoodChange(int value) {
        return value < 0 ? -1 : Math.min(100, value);
    }

    public String getDisplayTitle() {
        return TextColors.translateAlternateColorCodes('&', color + title);
    }

    public boolean isValid() {
        return !id.isBlank() && !title.isBlank();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof IdeologyDoctrineAttitudeDefinition that)) {
            return false;
        }
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
