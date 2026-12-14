package com.thatguycy.worlddynamicsengine.ideology.core;

import com.thatguycy.worlddynamicsengine.model.IdeologyDoctrineDefinition;
import com.thatguycy.worlddynamicsengine.model.IdeologyMemeDefinition;
import java.util.Collection;
import java.util.Locale;

/** 评估已注册的戒律选项，不读取或更改文化及玩家状态。 */
public final class DoctrineAttitudePolicy {
    private static final String NONHUMANIZATION_DOCTRINE = "gardin233:wder/nonhumanization";
    private static final String NONHUMANIZATION_MEME = "nonhuman_alienation";
    private static final String DOCTRINE_ID_PATTERN = "^[a-z0-9_.-]+:(?:wde|wder)/[a-z0-9_.-]+$";
    private static final String ATTITUDE_ID_PATTERN = "^[a-z0-9_.-]+:(?:wde|wder)/[a-z0-9_.-]+/[a-z0-9_.-]+$";
    private static final String LOCAL_ATTITUDE_ID_PATTERN = "^[a-z0-9_.-]+$";

    private DoctrineAttitudePolicy() {}

    public static String normalizeAttitudeId(String doctrineId, String rawAttitudeId) {
        if (rawAttitudeId == null) return null;
        String normalized = rawAttitudeId.trim().toLowerCase();
        if (normalized.matches(ATTITUDE_ID_PATTERN)) return normalized;
        if (doctrineId == null || !doctrineId.matches(DOCTRINE_ID_PATTERN)
                || !normalized.matches(LOCAL_ATTITUDE_ID_PATTERN)) return null;
        return doctrineId + "/" + normalized;
    }

    /**
     * 模因标识必须已根据注册表解析。
     * null 表示没有文化上下文（仅查询定义）；空集合表示当前没有生效模因。
     */
    public static boolean canUse(IdeologyDoctrineDefinition doctrine, String attitudeId,
                                 Collection<String> configuredMemes) {
        String normalized = doctrine == null ? null : normalizeAttitudeId(doctrine.getId(), attitudeId);
        if (normalized == null || doctrine.getAttitude(normalized) == null) return false;
        String requiredMeme = doctrine.getAttitude(normalized).getRequiredMemeId();
        if (!requiredMeme.isBlank() && configuredMemes != null
                && configuredMemes.stream().map(IdeologyMemeDefinition::normalizeId)
                        .noneMatch(requiredMeme::equals)) {
            return false;
        }
        if (configuredMemes == null) return true;
        if (!canUseNonhumanizationAttitude(doctrine.getId(), normalized, configuredMemes)) return false;
        for (String memeId : configuredMemes) {
            var constraint = doctrine.getMemeConstraint(memeId);
            if (constraint != null && constraint.blocks(normalized)) return false;
        }
        return true;
    }

    /** 保留已保存模因的顺序及每项约束的默认候选顺序。 */
    public static String resolveDefault(IdeologyDoctrineDefinition doctrine, Collection<String> configuredMemes) {
        if (doctrine == null) return null;
        if (configuredMemes != null) {
            for (String memeId : configuredMemes) {
                var constraint = doctrine.getMemeConstraint(memeId);
                if (constraint == null) continue;
                for (String candidate : constraint.getDefaultAttitudeIds()) {
                    if (doctrine.getAttitude(candidate) != null) return candidate;
                }
            }
        }
        // 默认态度选择与合法性校验保持分离，与现有管理器的处理方式一致。
        return doctrine.getDefaultAttitudeId();
    }

    public static boolean canUseNonhumanizationAttitude(String doctrineId, String attitudeId,
                                                        Collection<String> configuredMemes) {
        String normalized = attitudeId == null ? "" : attitudeId.trim().toLowerCase(Locale.ROOT);
        if (!NONHUMANIZATION_DOCTRINE.equals(IdeologyDoctrineDefinition.normalizeId(doctrineId))
                || normalized.isEmpty()
                || (NONHUMANIZATION_DOCTRINE + "/neutral").equals(normalized)
                || "neutral".equals(normalized)) return true;
        return configuredMemes != null && configuredMemes.stream()
                .anyMatch(memeId -> NONHUMANIZATION_MEME.equals(IdeologyMemeDefinition.normalizeId(memeId)));
    }
}
