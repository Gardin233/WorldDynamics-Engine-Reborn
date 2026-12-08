package com.thatguycy.worlddynamicsengine.api.health;

import java.util.List;
import org.bukkit.plugin.Plugin;

/**
 * 疾病行为注册服务，可通过 Bukkit {@code ServicesManager} 获取。
 * 注册和注销操作需在服务器主线程执行。
 */
public interface DiseaseBehaviorRegistry {
    /**
     * 为疾病添加一个行为。每个插件对同一疾病最多注册一个行为。
     *
     * @param owner 行为所属插件
     * @param diseaseId 疾病配置文件名对应的标识，仅允许小写字母、数字、下划线和连字符
     * @param behavior 行为实现
     * @return 注册成功时返回 true；标识无效或该插件已注册时返回 false
     */
    boolean registerBehavior(Plugin owner, String diseaseId, DiseaseBehavior behavior);

    /**
     * 注销当前插件为该疾病注册的行为。
     *
     * @param owner 原注册插件
     * @param diseaseId 疾病标识
     * @return 成功注销时返回 true
     */
    boolean unregisterBehavior(Plugin owner, String diseaseId);

    /**
     * 返回当前有第三方行为注册的疾病标识快照。
     *
     * @return 不可变的疾病标识列表
     */
    List<String> registeredDiseaseIds();
}
