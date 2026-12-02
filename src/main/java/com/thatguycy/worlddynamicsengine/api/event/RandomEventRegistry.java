package com.thatguycy.worlddynamicsengine.api.event;

import java.util.List;
import org.bukkit.plugin.Plugin;

/** 用于注册内置及第三方随机事件定义的服务。 */
public interface RandomEventRegistry {
    /**
     * 注册由 {@code owner} 所属扩展提供的事件。注册操作仅限主线程执行。
     *
     * @param owner 提供该事件的插件
     * @param event 待注册的事件实现
     * @return 标识有效且尚未注册时返回 true
     */
    boolean register(Plugin owner, RandomEvent event);

    /**
     * 仅当 {@code owner} 是事件的原注册者时才注销该事件。
     * 该事件拥有的所有进行中实例都会停止，并按未成功处理。
     *
     * @param owner 原注册插件
     * @param eventId 待注销的事件标识
     * @return 成功注销时为 {@code true}
     */
    boolean unregister(Plugin owner, String eventId);

    /**
     * 返回当前所有内置及外部事件标识的不可变快照。
     *
     * @return 当前已注册事件标识列表
     */
    List<String> registeredEventIds();
}
