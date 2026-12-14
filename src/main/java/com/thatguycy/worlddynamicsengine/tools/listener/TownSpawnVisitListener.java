package com.thatguycy.worlddynamicsengine.tools.listener;

import com.palmergames.bukkit.towny.TownyAPI;
import com.palmergames.bukkit.towny.object.Town;
import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.model.WDEresident;
import com.thatguycy.worlddynamicsengine.tools.ToolsConfiguration;
import com.thatguycy.worlddynamicsengine.util.TextColors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

/** Records town visits and optionally gates Towny's town-spawn command on prior visits. */
public final class TownSpawnVisitListener implements Listener {
    private static final Pattern TOWN_SPAWN_COMMAND = Pattern.compile(
            "^\\s*/?(?:[a-z0-9_.-]+:)?(?:town|t)\\s+spawn"
                    + "(?:\\s+(?:\"([^\"]+)\"|'([^']+)'|(\\S+)))?(?:\\s+.*)?\\s*$",
            Pattern.CASE_INSENSITIVE);

    private final WorldDynamicsEngine plugin;

    public TownSpawnVisitListener(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        if (event.getTo() == null
                || (!event.hasChangedBlock()
                && event.getFrom().getWorld() == event.getTo().getWorld())) {
            return;
        }
        recordTownVisit(event.getPlayer(), event.getTo());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        recordTownVisit(event.getPlayer(), event.getPlayer().getLocation());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        plugin.getServer().getScheduler().runTask(plugin,
                () -> recordTownVisit(event.getPlayer(), event.getPlayer().getLocation()));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        plugin.getServer().getScheduler().runTask(plugin,
                () -> recordTownVisit(event.getPlayer(), event.getPlayer().getLocation()));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCommandPreprocess(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        String targetName = parseTownSpawnTarget(event.getMessage());
        if (targetName == null) return;
        recordTownVisit(player, player.getLocation());
        if (!requiresPriorVisit(plugin.getToolsConfiguration())) return;

        Town target = targetName.isBlank()
                ? TownyAPI.getInstance().getTown(player)
                : TownyAPI.getInstance().getTown(targetName);
        if (target == null) return;

        WDEresident resident = plugin.getResidentManager()
                .getOrCreateResident(player.getUniqueId(), player.getName());
        if (resident.hasVisitedTown(target.getUUID())) return;

        event.setCancelled(true);
        String message = plugin.formatLocaleMessage(
                "town_spawn_requires_prior_visit", target.getName());
        player.sendMessage(TextColors.translateAlternateColorCodes('&', message));
    }

    static boolean requiresPriorVisit(ToolsConfiguration config) {
        return config == null || config.townSpawnRequiresPriorVisit();
    }

    static String parseTownSpawnTarget(String command) {
        if (command == null) return null;
        Matcher matcher = TOWN_SPAWN_COMMAND.matcher(command);
        if (!matcher.matches()) return null;
        for (int group = 1; group <= 3; group++) {
            String target = matcher.group(group);
            if (target != null) return target.trim();
        }
        return "";
    }

    private void recordTownVisit(Player player, Location location) {
        if (player == null || location == null) return;
        Town town = TownyAPI.getInstance().getTown(location);
        if (town == null) return;

        WDEresident resident = plugin.getResidentManager()
                .getOrCreateResident(player.getUniqueId(), player.getName());
        if (resident.recordTownVisit(town.getUUID())) {
            plugin.getResidentManager().saveResident(resident);
        }
    }
}
