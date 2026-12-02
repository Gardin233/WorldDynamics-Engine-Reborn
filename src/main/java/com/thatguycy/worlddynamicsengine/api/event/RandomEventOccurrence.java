package com.thatguycy.worlddynamicsengine.api.event;

import java.util.List;
import java.util.UUID;
import org.bukkit.entity.Player;

/**
 * 事件启动后的实例结果。一次性事件可使用默认实现；持续性事件可以
 * 接收玩家生命周期回调，并在所属城镇无人在线时清理。
 */
public interface RandomEventOccurrence {
    /**
     * {@link RandomEvent#execute(RandomEventContext)} 返回后事件是否仍保持活动状态。
     *
     * @return 持续运行时为 {@code true}
     */
    default boolean isOngoing() {
        return false;
    }

    /**
     * 所属城镇没有在线玩家时，持续性事件是否应结束。
     *
     * @return 应在城镇无人在线时结束时为 {@code true}
     */
    default boolean endsWhenTownEmpty() {
        return true;
    }

    /**
     * 事件所属城镇的玩家死亡时调用。
     *
     * @param playerId 死亡玩家的 UUID
     */
    default void onPlayerDeath(UUID playerId) {
    }

    /**
     * 事件所属城镇的在线玩家集合发生变化时调用。
     *
     * @param onlinePlayers 最新在线玩家列表
     */
    default void updateTownPlayers(List<Player> onlinePlayers) {
    }

    /**
     * 检查实例自身的成功条件是否满足。
     *
     * @return 成功条件满足时为 {@code true}
     */
    default boolean wasSuccessful() {
        return false;
    }

    /**
     * 判断实例成功后管理器是否应立即结束该实例。
     *
     * @return 成功时应立即结束实例时为 {@code true}
     */
    default boolean finishesWhenSuccessful() {
        return false;
    }

    /**
     * 城镇没有在线玩家或实例因其他原因停止时调用。
     *
     * @param successful 实例是否以成功状态结束
     */
    default void finish(boolean successful) {
    }
}
