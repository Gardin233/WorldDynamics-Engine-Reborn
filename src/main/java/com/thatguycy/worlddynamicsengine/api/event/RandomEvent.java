package com.thatguycy.worlddynamicsengine.api.event;

/**
 * 可参与 WDE 城镇事件加权抽选的内置或第三方事件。
 *
 * <p>实现负责资格判定和启动逻辑；强度、财富门槛及默认权重通过以下契约提供。</p>
 */
public interface RandomEvent {
    /**
     * 用于 {@code generation.event-weights.<id>} 的小写标识。
     * 仅允许使用小写字母、数字、下划线和连字符。
     *
     * @return 用于配置和注册的唯一事件标识
     */
    String id();

    /**
     * 未在 config/events/town-events/generation.yml 中显式设置权重时使用的默认值。
     *
     * @return 抽选权重；数值越高，被选中的相对概率越大
     */
    default double defaultWeight() {
        return 1.0D;
    }

    /**
     * 该事件参与抽选所需的最低城镇财富值。
     *
     * @return 最低财富值；默认负无穷表示不设门槛
     */
    default double minimumTownWealth() {
        return Double.NEGATIVE_INFINITY;
    }

    /**
     * 该事件是否消耗根据城镇财富值计算的强度点数。
     *
     * @return 需要强度点数时为 {@code true}
     */
    default boolean requiresStrengthPoints() {
        return false;
    }

    /**
     * 在执行事件前乘到共享强度点数上的倍率。
     *
     * @return 强度点数倍率
     */
    default double strengthMultiplier() {
        return 1.0D;
    }

    /**
     * 事件被选中后执行的额外资格检查。
     * 返回 false 时本轮抽选结束，不再尝试其他事件。
     *
     * @param context 本轮事件抽选上下文
     * @return 事件当前可执行时为 {@code true}
     */
    default boolean isEligible(RandomEventContext context) {
        return true;
    }

    /**
     * 启动事件。启动失败时返回 null，否则返回事件结果。
     * 此方法在服务器主线程同步执行，因此应保持快速。
     *
     * @param context 本轮事件抽选上下文
     * @return 启动后的事件实例；启动失败时返回 {@code null}
     */
    RandomEventOccurrence execute(RandomEventContext context);
}
