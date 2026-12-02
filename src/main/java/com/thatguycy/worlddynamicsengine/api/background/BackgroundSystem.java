package com.thatguycy.worlddynamicsengine.api.background;

import com.thatguycy.worlddynamicsengine.model.WDEresident;
import com.thatguycy.worlddynamicsengine.model.background.RoleBackgroundDefinition;
import com.thatguycy.worlddynamicsengine.model.background.RoleBackgroundStage;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import org.bukkit.entity.Player;

/**
 * 背景系统服务。外部插件可替换定义来源、奖励集成与选择规则。
 */
public interface BackgroundSystem {
    /**
     * 一个背景技能及其显示名称。
     *
     * @param id 技能 ID
     * @param displayName 面向玩家显示的技能名称
     */
    record BackgroundSkill(String id, String displayName) {}

    /**
     * 背景选择结果及奖励发放状态。
     *
     * @param definition 已选择的背景定义
     * @param bonusesAppliedNow 本次是否成功发放奖励
     * @param bonusesPending 是否仍有奖励待补发
     * @param nextPendingStage 下一待选阶段
     * @param selected 是否已写入选择结果
     */
    record SelectionResult(RoleBackgroundDefinition definition, boolean bonusesAppliedNow,
                           boolean bonusesPending, RoleBackgroundStage nextPendingStage,
                           boolean selected) {}

    /**
     * 某居民在一个背景阶段的已保存选择。
     *
     * @param id 背景 ID
     * @param title 已保存标题
     * @param story 已保存故事
     * @param skillPoints 技能等级增量
     */
    record SelectionSnapshot(String id, String title, String story,
                             Map<String, Integer> skillPoints) {
        public SelectionSnapshot {
            id = id == null ? "" : id;
            title = title == null ? "" : title;
            story = story == null ? "" : story;
            skillPoints = skillPoints == null ? Map.of()
                    : Map.copyOf(new LinkedHashMap<>(skillPoints));
        }
    }

    /**
     * 重新读取本背景系统的配置或外部定义。
     */
    void reload();

    /**
     * 查询背景系统是否启用。
     *
     * @return 启用时为 true
     */
    boolean isEnabled();

    /**
     * 查询是否要求新玩家立即完成首次选择。
     *
     * @return 要求时为 true
     */
    boolean isForceSelectionOnFirstJoin();

    /**
     * 获取指定阶段的可选背景。
     *
     * @param stage 背景阶段
     * @return 背景定义列表
     */
    List<RoleBackgroundDefinition> getDefinitions(RoleBackgroundStage stage);

    /**
     * 获取所有用于职业或历史兼容查询的背景。
     *
     * @return 背景定义列表
     */
    List<RoleBackgroundDefinition> getRoleDefinitions();

    /**
     * 获取指定阶段的职业背景定义。
     *
     * @param stage 背景阶段
     * @return 背景定义列表
     */
    List<RoleBackgroundDefinition> getRoleDefinitions(RoleBackgroundStage stage);

    /**
     * 获取当前奖励后端可用技能。
     *
     * @return 技能 ID 和显示名称
     */
    List<BackgroundSkill> getAvailableSkills();

    /**
     * 获取玩家语言对应的技能名称。
     *
     * @param player 用于本地化的玩家
     * @param skillId 技能 ID
     * @return 技能显示名称
     */
    String getSkillDisplayName(Player player, String skillId);

    /**
     * 获取指定阶段的背景 ID。
     *
     * @param stage 背景阶段
     * @return 背景 ID 列表
     */
    List<String> getBackgroundIds(RoleBackgroundStage stage);

    /**
     * 解析背景故事中的占位符。
     *
     * @param player 用于占位符替换的玩家
     * @param definition 背景定义
     * @return 已解析的故事行
     */
    List<String> resolveLore(Player player, RoleBackgroundDefinition definition);

    /**
     * 解析背景展示文本中的占位符。
     *
     * @param player 用于占位符替换的玩家
     * @param rawText 原始文本
     * @return 已解析文本
     */
    String resolveText(Player player, String rawText);

    /**
     * 按阶段和 ID 查询背景定义。
     *
     * @param stage 背景阶段
     * @param backgroundId 背景 ID
     * @return 背景定义；不存在时为 null
     */
    RoleBackgroundDefinition getDefinition(RoleBackgroundStage stage, String backgroundId);

    /**
     * 查询职业背景定义。
     *
     * @param backgroundId 背景 ID
     * @return 背景定义；不存在时为 null
     */
    RoleBackgroundDefinition getRoleDefinition(String backgroundId);

    /**
     * 查询社区背景定义。
     *
     * @param backgroundId 社区背景 ID
     * @return 背景定义；不存在时为 null
     */
    RoleBackgroundDefinition getCommunityDefinition(String backgroundId);

    /**
     * 更新社区背景标题与故事。
     *
     * @param backgroundId 社区背景 ID
     * @param title 新标题
     * @param story 新故事
     * @return 保存成功时为 true
     */
    boolean updateCommunityBackground(String backgroundId, String title, String story);

    /**
     * 检查背景文本是否包含屏蔽词。
     *
     * @param title 标题
     * @param story 故事
     * @return 命中的屏蔽词；未命中时为 null
     */
    String findBlockedBackgroundWord(String title, String story);

    /**
     * 获取居民下一待选阶段。
     *
     * @param resident 居民
     * @return 下一待选阶段；已完成时为 null
     */
    RoleBackgroundStage getNextPendingStage(WDEresident resident);

    /**
     * 查询居民是否已完成全部背景选择。
     *
     * @param resident 居民
     * @return 已完成时为 true
     */
    boolean hasCompletedSelection(WDEresident resident);

    /**
     * 查询居民是否已选择指定阶段。
     *
     * @param resident 居民
     * @param stage 背景阶段
     * @return 已选择时为 true
     */
    boolean hasSelectedStage(WDEresident resident, RoleBackgroundStage stage);

    /**
     * 获取居民已选背景 ID。
     *
     * @param resident 居民
     * @param stage 背景阶段
     * @return 背景 ID；未选择时为空字符串
     */
    String getSelectedBackgroundId(WDEresident resident, RoleBackgroundStage stage);

    /**
     * 获取居民保存的背景阶段快照。
     *
     * @param resident 居民
     * @param stage 背景阶段
     * @return 当前选择快照；居民或阶段无效时返回空快照
     */
    SelectionSnapshot getSelection(WDEresident resident, RoleBackgroundStage stage);

    /**
     * 由管理工具直接指定背景，不发放技能奖励。
     *
     * @param resident 居民
     * @param stage 背景阶段
     * @param backgroundId 背景 ID
     * @return 指定成功时为 true
     */
    boolean assignBackground(WDEresident resident, RoleBackgroundStage stage, String backgroundId);

    /**
     * 由管理工具直接指定旧式职业背景，不发放技能奖励。
     *
     * @param resident 居民
     * @param backgroundId 背景 ID
     * @return 指定成功时为 true
     */
    boolean assignRoleBackground(WDEresident resident, String backgroundId);

    /**
     * 清除一个阶段的选择数据。
     *
     * @param resident 居民
     * @param stage 背景阶段
     */
    void clearBackground(WDEresident resident, RoleBackgroundStage stage);

    /**
     * 清除旧式职业背景数据。
     *
     * @param resident 居民
     */
    void clearRoleBackground(WDEresident resident);

    /**
     * 查询居民是否需要强制完成背景选择。
     *
     * @param resident 居民
     * @return 需要时为 true
     */
    boolean needsImmediateSelection(WDEresident resident);

    /**
     * 查询是否应锁定玩家移动。
     *
     * @param player 玩家
     * @return 应锁定时为 true
     */
    boolean shouldLockMovement(Player player);

    /**
     * 为需要强制选择的玩家显示引导。
     *
     * @param player 玩家
     */
    void promptSelectionIfNeeded(Player player);

    /**
     * 选择背景并应用其奖励。
     *
     * @param player 玩家
     * @param stage 阶段
     * @param definition 背景定义
     * @return 选择和奖励结果
     */
    SelectionResult applySelection(Player player, RoleBackgroundStage stage,
                                   RoleBackgroundDefinition definition);

    /**
     * 校验提交的背景内容并完成选择。
     *
     * @param player 玩家
     * @param stage 阶段
     * @param definition 背景定义
     * @param title 标题
     * @param story 故事
     * @param skillPoints 技能点
     * @return 校验并选择成功时为 true
     */
    boolean selectStageBackground(Player player, RoleBackgroundStage stage,
                                  RoleBackgroundDefinition definition, String title,
                                  String story, Map<String, Integer> skillPoints);

    /**
     * 创建可供社区使用的背景定义。
     *
     * @param player 作者
     * @param stage 阶段
     * @param title 标题
     * @param story 故事
     * @param skillPoints 技能点
     * @return 新定义；创建失败时为 null
     */
    RoleBackgroundDefinition createCommunityBackground(Player player, RoleBackgroundStage stage,
                                                       String title, String story,
                                                       Map<String, Integer> skillPoints);

    /**
     * 验证技能分配是否对应有效技能。
     *
     * @param skillPoints 技能点
     * @return 所有技能 ID 均可用时为 true
     */
    boolean hasRegisteredSkills(Map<String, Integer> skillPoints);

    /**
     * 为已选择背景补发尚未成功发放的奖励。
     *
     * @param player 玩家
     */
    void applyPendingBonuses(Player player);
}
