package com.thatguycy.worlddynamicsengine.ideology.mood;

/**
 * 根据戒律态度和行为结果解析单位权重心情变化值。
 */
@FunctionalInterface
public interface MoodChangeResolver {
    int getPerWeightChange(String doctrineId, String attitudeId, boolean compliant);
}
