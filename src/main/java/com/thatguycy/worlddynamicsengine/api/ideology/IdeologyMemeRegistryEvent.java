package com.thatguycy.worlddynamicsengine.api.ideology;

import com.thatguycy.worlddynamicsengine.model.IdeologyMemeDefinition;
import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/**
 * 向外部扩展开放模因定义注册，注册结果由意识形态管理器统一校验和使用。
 */
public class IdeologyMemeRegistryEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();

    private final WorldDynamicsEngine plugin;
    private final Map<String, IdeologyMemeDefinition> registeredMemes;

    /**
     * 创建模因注册事件，并以当前注册表作为初始内容。
     *
     * @param plugin 当前插件实例
     * @param baseMemes 已加载的基础模因定义
     */
    public IdeologyMemeRegistryEvent(WorldDynamicsEngine plugin, Map<String, IdeologyMemeDefinition> baseMemes) {
        this.plugin = plugin;
        this.registeredMemes = new LinkedHashMap<>(baseMemes);
    }

    public WorldDynamicsEngine getPlugin() {
        return plugin;
    }

    public Collection<IdeologyMemeDefinition> getRegisteredMemes() {
        return Collections.unmodifiableCollection(registeredMemes.values());
    }

    /**
     * 注册不附带互斥关系的模因定义。
     *
     * @param id 模因标识
     * @param title 显示标题
     * @param description 模因描述
     * @return 定义有效且标识未占用时为 {@code true}
     */
    public boolean registerMeme(String id, String title, String description) {
        return registerMeme(new IdeologyMemeDefinition(id, title, description, "external-listener"));
    }

    /**
     * 注册包含互斥关系的模因定义。
     *
     * @param id 模因标识
     * @param title 显示标题
     * @param description 模因描述
     * @param exclusiveWith 与该模因互斥的其他模因标识
     * @return 定义有效且标识未占用时为 {@code true}
     */
    public boolean registerMeme(String id, String title, String description, Collection<String> exclusiveWith) {
        Set<String> normalizedExclusiveWith = new LinkedHashSet<>();
        if (exclusiveWith != null) {
            normalizedExclusiveWith.addAll(exclusiveWith);
        }
        return registerMeme(new IdeologyMemeDefinition(id, title, description, "external-listener", normalizedExclusiveWith));
    }

    /**
     * 注册完整模因定义。
     *
     * @param definition 待注册的模因定义
     * @return 定义有效且标识未占用时为 {@code true}
     */
    public boolean registerMeme(IdeologyMemeDefinition definition) {
        if (definition == null || !definition.isValid()) {
            return false;
        }
        String normalizedId = definition.getId();
        if (registeredMemes.containsKey(normalizedId)) {
            return false;
        }
        registeredMemes.put(normalizedId, definition);
        return true;
    }

    /**
     * 按标识获取本次注册事件中的模因定义。
     *
     * @param id 模因标识
     * @return 对应定义；未注册时返回 {@code null}
     */
    public IdeologyMemeDefinition getMeme(String id) {
        return registeredMemes.get(IdeologyMemeDefinition.normalizeId(id));
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
