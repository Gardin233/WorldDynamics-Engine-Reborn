package com.thatguycy.worlddynamicsengine.api.ideology;

import com.thatguycy.worlddynamicsengine.model.IdeologyMemeDefinition;
import java.util.List;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/**
 * 定期心情检查、灵感触发或精神崩溃结果确定时发布的 Bukkit 事件。
 *
 * <p>事件携带玩家当前心情、判定结果、结果概率，以及本次生效的模因和效果标识。</p>
 */
public final class PlayerMoodEvent extends Event {
    /**
     * 标识玩家心情事件所代表的检查或触发结果。
     */
    public enum Outcome {
        MOOD_CHECK,
        INSPIRATION,
        COLLAPSE
    }

    private static final HandlerList HANDLERS = new HandlerList();

    private final Player player;
    private final int mood;
    private final Outcome outcome;
    private final double outcomeChancePercent;
    private final List<IdeologyMemeDefinition> memes;
    private final List<String> effectIds;

    /**
     * 创建玩家心情事件，并将心情值和触发概率限制在有效范围内。
     *
     * @param player 事件对应的玩家
     * @param mood 玩家当前心情值
     * @param outcome 本次判定结果
     * @param outcomeChancePercent 结果触发概率百分比
     * @param memes 本次判定相关的模因定义
     * @param effectIds 本次触发的效果标识
     */
    public PlayerMoodEvent(Player player, int mood, Outcome outcome, double outcomeChancePercent,
                           List<IdeologyMemeDefinition> memes, List<String> effectIds) {
        this.player = player;
        this.mood = Math.max(0, Math.min(100, mood));
        this.outcome = outcome;
        this.outcomeChancePercent = Math.max(0.0, Math.min(100.0, outcomeChancePercent));
        this.memes = memes == null ? List.of() : List.copyOf(memes);
        this.effectIds = effectIds == null ? List.of() : List.copyOf(effectIds);
    }

    public Player getPlayer() {
        return player;
    }

    public int getMood() {
        return mood;
    }

    public Outcome getOutcome() {
        return outcome;
    }

    public double getOutcomeChancePercent() {
        return outcomeChancePercent;
    }

    public List<IdeologyMemeDefinition> getMemes() {
        return memes;
    }

    public List<String> getEffectIds() {
        return effectIds;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
