package com.thatguycy.worlddynamicsengine.api.health;

import java.util.Objects;
import java.util.UUID;
import org.bukkit.entity.Player;

/**
 * 不可变的疾病行为上下文。
 *
 * @param playerId 玩家 UUID
 * @param player 在线玩家；玩家离线时的痊愈回调中为 null
 * @param diseaseId 疾病标识
 * @param severity 当前严重度百分比
 * @param immunity 当前免疫值百分比
 * @param treatmentEfficiency 当前治疗效率百分比，可超过 100
 * @param stageId 当前严重度阶段标识
 */
public record DiseaseContext(
        UUID playerId,
        Player player,
        String diseaseId,
        double severity,
        double immunity,
        double treatmentEfficiency,
        String stageId) {

    public DiseaseContext {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(diseaseId, "diseaseId");
        stageId = stageId == null ? "" : stageId;
    }

    public boolean hasImmunity() {
        return immunity >= 100.0D;
    }
}
