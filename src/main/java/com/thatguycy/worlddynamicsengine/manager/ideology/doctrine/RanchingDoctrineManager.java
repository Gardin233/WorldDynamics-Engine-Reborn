package com.thatguycy.worlddynamicsengine.manager.ideology.doctrine;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityBreedEvent;
import com.thatguycy.worlddynamicsengine.ideology.doctrine.calculator.RanchingDoctrineCalculator;

/** 玩家成功繁殖动物时应用畜牧戒律效果。 */
public final class RanchingDoctrineManager implements Listener {
    private static final String DOCTRINE_ID = "gardin233:wder/ranching";
    private static final String CONFIG_PATH = "mood.doctrineActions.ranching.enabled";

    private final WorldDynamicsEngine plugin;

    public RanchingDoctrineManager(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntityBreed(EntityBreedEvent event) {
        if (event.getBreeder() instanceof Player player) {
            apply(player);
        }
    }

    public void apply(Player player) {
        if (player == null || !plugin.religionEnabled || !player.isOnline() || player.isDead()
                || plugin.getMoodManager() == null
                || !plugin.getMoodManager().shouldProcessMoodAction(player)) {
            return;
        }
        var config = plugin.getIdeologyConfig();
        if (config != null && !config.getBoolean(CONFIG_PATH, true)) return;

        var resident = plugin.getResidentManager().getResident(player.getUniqueId());
        if (resident == null || plugin.getReligionManager().getDoctrine(DOCTRINE_ID) == null) return;

        String attitude = plugin.getReligionManager().getMoodDoctrineAttitude(resident, DOCTRINE_ID);
        Boolean compliant = RanchingDoctrineCalculator.assess(attitude);
        if (attitude == null || compliant == null) return;

        plugin.getMoodManager().applyDoctrineOutcome(player, DOCTRINE_ID, attitude, compliant);
        if (!compliant && plugin.getPlayerMenuManager() != null) {
            plugin.getPlayerMenuManager().sendDoctrineViolation(player, DOCTRINE_ID);
        }
    }
}
