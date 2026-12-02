package com.thatguycy.worlddynamicsengine.events;

import org.bukkit.entity.LivingEntity;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/**
 *
 * 为事件生成的生物集中应用统一的效果和持续时间。
 */
final class EventMobEffects {
    private static final int HIGHLIGHT_DURATION_TICKS = 60 * 60 * 20;

    private EventMobEffects() {
    }

    static void applyHighlight(LivingEntity entity) {
        entity.addPotionEffect(new PotionEffect(
                PotionEffectType.GLOWING,
                HIGHLIGHT_DURATION_TICKS,
                0,
                true,
                false,
                false), true);
    }
}
