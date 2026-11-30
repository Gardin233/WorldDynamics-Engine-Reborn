package com.thatguycy.worlddynamicsengine.manager.event;

import org.bukkit.entity.LivingEntity;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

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
