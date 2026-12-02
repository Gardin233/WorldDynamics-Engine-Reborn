package com.thatguycy.worlddynamicsengine.events;

import com.thatguycy.worlddynamicsengine.api.event.RandomEvent;
import com.thatguycy.worlddynamicsengine.api.event.RandomEventContext;
import com.thatguycy.worlddynamicsengine.api.event.RandomEventOccurrence;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.world.PortalCreateEvent;

/** 事件实现仅会在 EventManager 选中该事件后执行。 */
interface GameEvent extends RandomEvent {
    @Override
    EventOccurrence execute(RandomEventContext context);
}

/** 只有攻击类事件会设置最低城镇财富准入门槛。 */
interface AttackGameEvent extends GameEvent {
    @Override
    default boolean requiresStrengthPoints() {
        return true;
    }
}

/**
 * 定义游戏事件实例的生命周期回调和结算状态接口。
 */
interface EventOccurrence extends RandomEventOccurrence {
    String eventTypeId();

    UUID ownerId();

    UUID eventId();

    String townName();

    default void onForcedClose() {
    }

    default boolean endsWhenTownEmpty() {
        return true;
    }

    default void onEntityDeath(EntityDeathEvent event) {
    }

    default void onPlayerQuit(UUID playerId) {
    }

    default boolean onBlockBreak(BlockBreakEvent event) {
        return false;
    }

    default boolean shouldCancelBlockPlace(BlockPlaceEvent event) {
        return false;
    }

    default boolean shouldCancelPortal(EntityPortalEvent event) {
        return false;
    }

    default Location ejectPlayerFromPortal(PlayerMoveEvent event) {
        return null;
    }

    default boolean shouldBlockPortalActivation(PortalCreateEvent event) {
        return false;
    }
}
