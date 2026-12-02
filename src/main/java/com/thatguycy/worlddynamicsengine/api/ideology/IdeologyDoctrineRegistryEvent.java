package com.thatguycy.worlddynamicsengine.api.ideology;

import com.thatguycy.worlddynamicsengine.model.IdeologyDoctrineDefinition;
import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/**
 * 向外部扩展开放戒律定义注册，由文化注册表统一校验并使用。
 */
public class IdeologyDoctrineRegistryEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();

    private final WorldDynamicsEngine plugin;
    private final Map<String, IdeologyDoctrineDefinition> registeredDoctrines;

    /**
     * 创建戒律注册事件，并以当前注册表作为初始内容。
     *
     * @param plugin 当前插件实例
     * @param baseDoctrines 已加载的基础戒律定义
     */
    public IdeologyDoctrineRegistryEvent(WorldDynamicsEngine plugin, Map<String, IdeologyDoctrineDefinition> baseDoctrines) {
        this.plugin = plugin;
        this.registeredDoctrines = new LinkedHashMap<>(baseDoctrines);
    }

    public WorldDynamicsEngine getPlugin() {
        return plugin;
    }

    public Collection<IdeologyDoctrineDefinition> getRegisteredDoctrines() {
        return Collections.unmodifiableCollection(registeredDoctrines.values());
    }

    /**
     * 注册完整戒律定义。
     *
     * @param definition 待注册的戒律定义
     * @return 定义有效且标识未占用时为 {@code true}
     */
    public boolean registerDoctrine(IdeologyDoctrineDefinition definition) {
        if (definition == null || !definition.isValid()) {
            return false;
        }

        String normalizedId = IdeologyDoctrineDefinition.normalizeId(definition.getId());
        if (registeredDoctrines.containsKey(normalizedId)) {
            return false;
        }
        registeredDoctrines.put(normalizedId, definition);
        return true;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
