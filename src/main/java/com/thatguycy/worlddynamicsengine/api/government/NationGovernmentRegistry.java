package com.thatguycy.worlddynamicsengine.api.government;

import java.util.List;
import org.bukkit.plugin.Plugin;

/**
 * 国家政体注册服务，由 Bukkit ServicesManager 提供给外部插件。
 */
public interface NationGovernmentRegistry {
    /**
     * 注册由外部插件提供的国家政体。
     * 注册仅允许在服务端主线程执行。
     *
     * @param owner 注册政体的插件
     * @param government 政体定义
     *
     * @return 注册成功时返回 true
     */
    boolean register(Plugin owner, NationGovernment government);

    /**
     * 注销由指定插件注册、且当前没有国家使用的政体。
     * 注销仅允许在服务端主线程执行。
     *
     * @param owner 原注册插件
     * @param governmentId 政体 ID
     *
     * @return 注销成功时返回 true
     */
    boolean unregister(Plugin owner, String governmentId);

    /**
     * 查询已注册政体。
     *
     * @param governmentId 政体 ID
     * @return 政体定义；不存在时为 null
     */
    NationGovernment getGovernment(String governmentId);

    /**
     * 返回已注册政体的不可变快照。
     *
     * @return 政体定义列表
     */
    List<NationGovernment> getGovernments();

    /**
     * 查询政体文件中配置的职位席位上限。
     *
     * @param governmentId 政体 ID
     * @param positionId 职位 ID
     * @return 已配置上限；未配置时返回 -1
     */
    default int getConfiguredPositionMaximumMembers(String governmentId, String positionId) {
        return -1;
    }
}
