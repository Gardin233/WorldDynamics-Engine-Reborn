package com.thatguycy.worlddynamicsengine.api.background;

import com.thatguycy.worlddynamicsengine.model.background.RoleBackgroundStage;
import org.bukkit.entity.Player;

/**
 * 背景图形界面服务。外部插件可提供自定义界面并接入其他技能或职业系统。
 */
public interface BackgroundEditor {
    /**
     * 打开背景阶段选择界面。
     *
     * @param player 目标玩家
     */
    void open(Player player);

    /**
     * 打开指定阶段的背景列表。
     *
     * @param player 目标玩家
     * @param stage 背景阶段
     */
    default void openStage(Player player, RoleBackgroundStage stage) {
        open(player);
    }

    /**
     * 打开指定背景的确认界面。
     *
     * @param player 目标玩家
     * @param stage 背景阶段
     * @param backgroundId 背景 ID
     */
    default void openConfirmation(Player player, RoleBackgroundStage stage, String backgroundId) {
        openStage(player, stage);
    }

    /**
     * 打开社区背景管理编辑器。
     *
     * @param player 管理员
     * @param backgroundId 社区背景 ID
     * @return 已处理请求时返回 true
     */
    default boolean openCommunityBackgroundAdminEditor(Player player, String backgroundId) {
        return false;
    }
}
