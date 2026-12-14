package com.thatguycy.worlddynamicsengine.tools.listener;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;

/** Applies configured damage multipliers when an attacker wields a spear. */
public final class SpearDamageListener implements Listener {
    private static final String ENABLED_PATH = "spear-damage.enabled";
    private static final String MULTIPLIERS_PATH = "spear-damage.multipliers.";

    private final WorldDynamicsEngine plugin;

    public SpearDamageListener(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityDamage(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof LivingEntity attacker)) return;
        EntityEquipment equipment = attacker.getEquipment();
        if (equipment == null || !isSpear(equipment.getItemInMainHand())) return;

        FileConfiguration config = plugin.getToolsYamlConfig();
        if (config == null || !config.getBoolean(ENABLED_PATH, true)) return;

        double multiplier = getMultiplier(event.getEntityType(), config);
        if (!Double.isFinite(multiplier) || multiplier < 0.0D) return;
        event.setDamage(event.getDamage() * multiplier);
    }

    static boolean isSpear(ItemStack item) {
        return item != null && isSpear(item.getType());
    }

    static boolean isSpear(Material material) {
        return material != null && material.name().endsWith("_SPEAR");
    }

    static double getMultiplier(EntityType target, FileConfiguration config) {
        if (target == null || config == null) return 1.0D;
        return config.getDouble(MULTIPLIERS_PATH + target.name(), 1.0D);
    }
}
