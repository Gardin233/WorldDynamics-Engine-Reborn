package com.thatguycy.worlddynamicsengine.api.health;

/**
 * 第三方疾病行为回调。在线患者每秒收到一次更新，可按阶段施加自定义行为。
 */
public interface DiseaseBehavior {
    /**
     * 在玩家在线且患有已注册疾病时每秒调用一次。
     *
     * @param context 当前疾病状态和玩家
     */
    void onUpdate(DiseaseContext context);

    /**
     * 疾病免疫后痊愈并从玩家档案移除时调用。
     * 玩家离线时仍会通知，但 {@link DiseaseContext#player()} 为 null。
     *
     * @param context 痊愈时的最终状态，严重度为 0
     */
    default void onCure(DiseaseContext context) {
    }
}
