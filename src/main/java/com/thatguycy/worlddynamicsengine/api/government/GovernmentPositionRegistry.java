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
    /** 旧版国家执行权标识，映射为 `wde.nation.executive` 权限节点。 */
    String CAPABILITY_ALL_EXCEPT_LEADER_CHANGE = "all_except_leader_change";
    /** 旧版领袖更替标识，映射为 `wde.nation.leader.change` 权限节点。 */
    String CAPABILITY_LEADER_CHANGE = "leader_change";
    String PERMISSION_DIPLOMATIC_LETTER = "wde.nation.diplomacy.letter";
    String PERMISSION_PARLIAMENT_VOTE = "wde.nation.parliament.vote";
    String PERMISSION_MARSHAL_TELEPORT = "wde.nation.marshal.teleport";
    String PERMISSION_TREASURY_WITHDRAW = "wde.nation.treasury.withdraw";
    String PERMISSION_STATE_RELIGION = "wde.nation.religion.manage";
    String PERMISSION_CUSTOM_HISTORY = "wde.nation.history.custom";
    /** 分配此节点会授予其他职位权限节点，但不会隐式授予领袖更替或政体更换节点。 */
    String PERMISSION_NATION_EXECUTIVE = "wde.nation.executive";
    String PERMISSION_LEADER_CHANGE = "wde.nation.leader.change";
    String PERMISSION_GOVERNMENT_CHANGE = "wde.nation.government.change";

    /**
     * 将旧能力标识转换为对应的 Bukkit 权限节点；自定义节点保持原样。
     *
     * @param capability 能力标识或权限节点
     * @return 规范化后的权限节点
     */
    static String permissionNodeFor(String capability) {
        if (capability == null || capability.isBlank()) {
            return "";
        }
        return switch (capability.trim().toLowerCase(java.util.Locale.ROOT)) {
            case CAPABILITY_DIPLOMATIC_LETTER -> PERMISSION_DIPLOMATIC_LETTER;
            case CAPABILITY_PARLIAMENT_VOTE -> PERMISSION_PARLIAMENT_VOTE;
            case CAPABILITY_MARSHAL_TELEPORT -> PERMISSION_MARSHAL_TELEPORT;
            case CAPABILITY_TREASURY_WITHDRAW -> PERMISSION_TREASURY_WITHDRAW;
            case CAPABILITY_STATE_RELIGION -> PERMISSION_STATE_RELIGION;
            case CAPABILITY_CUSTOM_HISTORY -> PERMISSION_CUSTOM_HISTORY;
            case CAPABILITY_ALL_EXCEPT_LEADER_CHANGE -> PERMISSION_NATION_EXECUTIVE;
            case CAPABILITY_LEADER_CHANGE -> PERMISSION_LEADER_CHANGE;
            default -> capability.trim().toLowerCase(java.util.Locale.ROOT);
        };
    }

    /**
     * 将内置权限节点反向转换为旧能力标识，供兼容旧 API 调用方使用。
     *
     * @param permissionNode 权限节点
     * @return 旧能力标识；自定义节点保持原样
     */
    static String capabilityForPermissionNode(String permissionNode) {
        if (permissionNode == null || permissionNode.isBlank()) {
            return "";
        }
        return switch (permissionNode.trim().toLowerCase(java.util.Locale.ROOT)) {
            case PERMISSION_DIPLOMATIC_LETTER -> CAPABILITY_DIPLOMATIC_LETTER;
            case PERMISSION_PARLIAMENT_VOTE -> CAPABILITY_PARLIAMENT_VOTE;
            case PERMISSION_MARSHAL_TELEPORT -> CAPABILITY_MARSHAL_TELEPORT;
            case PERMISSION_TREASURY_WITHDRAW -> CAPABILITY_TREASURY_WITHDRAW;
            case PERMISSION_STATE_RELIGION -> CAPABILITY_STATE_RELIGION;
            case PERMISSION_CUSTOM_HISTORY -> CAPABILITY_CUSTOM_HISTORY;
            case PERMISSION_NATION_EXECUTIVE -> CAPABILITY_ALL_EXCEPT_LEADER_CHANGE;
            case PERMISSION_LEADER_CHANGE -> CAPABILITY_LEADER_CHANGE;
            default -> permissionNode.trim().toLowerCase(java.util.Locale.ROOT);
        };
    }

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
     * 判断玩家是否拥有指定权限节点；传入旧能力标识时会转换为对应权限节点。
     * 国家领袖始终拥有全部职位权限节点。
     *
     * @param nationName 国家名称
     * @param playerName 玩家名称
     * @param capability 能力标识或 Bukkit 权限节点
     * @return 拥有时返回 true
     */
    boolean hasCapability(String nationName, String playerName, String capability);

    /**
     * 为国家居民任命职位成员。
     *
     * @param nationName 国家名称
     * @param positionId 职位标识
     * @param playerName 玩家名称
     * @return 任命成功时返回 true；当前政体要求选举时返回 false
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
