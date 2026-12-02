package com.thatguycy.worlddynamicsengine.api.government;

import java.util.List;
import org.bukkit.plugin.Plugin;

/**
 * 国家政府职位注册与任免服务。可通过 Bukkit ServicesManager 获取。
 */
public interface GovernmentPositionRegistry {
    String CAPABILITY_DIPLOMATIC_LETTER = "diplomatic_letter";
    String CAPABILITY_PARLIAMENT_VOTE = "parliament_vote";
    String CAPABILITY_MARSHAL_TELEPORT = "marshal_teleport";
    String CAPABILITY_TREASURY_WITHDRAW = "treasury_withdraw";
    String CAPABILITY_STATE_RELIGION = "state_religion";
    String CAPABILITY_CUSTOM_HISTORY = "custom_history";
    /** 除更替国家领袖外的全部国家领袖权限；内置摄政职位使用此能力。 */
    String CAPABILITY_ALL_EXCEPT_LEADER_CHANGE = "all_except_leader_change";
    /** 更替国家领袖的专属能力；内置摄政职位不拥有此能力。 */
    String CAPABILITY_LEADER_CHANGE = "leader_change";

    /**
     * 注册由扩展插件提供的职位。
     *
     * @param owner 注册职位的插件
     * @param position 职位定义
     * @return 注册成功时返回 true
     */
    boolean register(Plugin owner, GovernmentPosition position);

    /**
     * 仅允许原注册插件注销职位；已任命成员的持久化名册不会被删除。
     *
     * @param owner 原注册插件
     * @param positionId 职位标识
     * @return 注销成功时返回 true
     */
    boolean unregister(Plugin owner, String positionId);

    /**
     * 查询职位定义。
     *
     * @param positionId 职位标识
     * @return 职位定义；不存在时为 null
     */
    GovernmentPosition getPosition(String positionId);

    /**
     * 返回已注册职位的不可变快照。
     *
     * @return 职位定义列表
     */
    List<GovernmentPosition> getPositions();

    /**
     * 查询职位成员。
     *
     * @param nationName 国家名称
     * @param positionId 职位标识
     * @return 成员名称的不可变快照
     */
    List<String> getMembers(String nationName, String positionId);

    /**
     * 查询当前政体下的职位席位上限。
     *
     * @param nationName 国家名称
     * @param positionId 职位标识
     * @return 席位上限；国家或职位不存在时为 0
     */
    int getMaximumMembers(String nationName, String positionId);

    /**
     * 判断玩家是否担任该职位。
     *
     * @param nationName 国家名称
     * @param playerName 玩家名称
     * @param positionId 职位标识
     * @return 担任时返回 true
     */
    boolean hasPosition(String nationName, String playerName, String positionId);

    /**
     * 判断玩家是否拥有指定能力；国家领袖始终拥有全部能力。
     *
     * @param nationName 国家名称
     * @param playerName 玩家名称
     * @param capability 能力标识
     * @return 拥有时返回 true
     */
    boolean hasCapability(String nationName, String playerName, String capability);

    /**
     * 为国家居民任命职位成员。
     *
     * @param nationName 国家名称
     * @param positionId 职位标识
     * @param playerName 玩家名称
     * @return 任命成功时返回 true
     */
    boolean appoint(String nationName, String positionId, String playerName);

    /**
     * 撤销指定国家居民的职位。
     *
     * @param nationName 国家名称
     * @param positionId 职位标识
     * @param playerName 玩家名称
     * @return 成功撤销时返回 true
     */
    boolean dismiss(String nationName, String positionId, String playerName);
}
