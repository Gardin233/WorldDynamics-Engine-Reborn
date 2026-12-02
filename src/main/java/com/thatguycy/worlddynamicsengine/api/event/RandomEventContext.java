package com.thatguycy.worlddynamicsengine.api.event;

import com.palmergames.bukkit.towny.object.Town;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.bukkit.entity.Player;

/**
 * 随机事件抽选和执行期间可用的不可变上下文信息。
 *
 * @param eventId 本次事件实例的 UUID
 * @param target 本轮抽选选中的目标玩家
 * @param town 事件所属城镇
 * @param townWealth 抽选时的城镇财富值
 * @param onlinePopulation 当前在线居民数
 * @param population 城镇居民总数
 * @param townPlayers 抽选时城镇内的在线玩家快照
 * @param strengthPoints 本事件可使用的强度点数
 */
public record RandomEventContext(
        UUID eventId,
        Player target,
        Town town,
        double townWealth,
        int onlinePopulation,
        int population,
        List<Player> townPlayers,
        int strengthPoints) {

    public RandomEventContext {
        Objects.requireNonNull(eventId, "eventId");
        Objects.requireNonNull(target, "target");
        Objects.requireNonNull(town, "town");
        townPlayers = List.copyOf(townPlayers);
    }

    /**
     * 获取事件所属城镇的名称。
     *
     * @return 城镇名称
     */
    public String townName() {
        return town.getName();
    }

    /**
     * 创建仅替换强度点数的上下文副本。
     *
     * @param updatedStrengthPoints 新的强度点数
     * @return 其余字段保持不变的新上下文
     */
    public RandomEventContext withStrengthPoints(int updatedStrengthPoints) {
        return new RandomEventContext(eventId, target, town, townWealth, onlinePopulation,
                population, townPlayers, updatedStrengthPoints);
    }
}
