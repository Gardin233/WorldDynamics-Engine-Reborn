package com.thatguycy.worlddynamicsengine.events;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.api.event.RandomEventContext;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

/** 执行已选定的袭击；计时、概率和目标选择由 EventManager 负责。 */
final class RaidingEvent implements AttackGameEvent {
    private final WorldDynamicsEngine plugin;

    RaidingEvent(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "raiding";
    }

    @Override
    public double minimumTownWealth() {
        double minimum = plugin.getEventManager().getConfig()
                .getDouble("raiding.minimum-town-wealth", 1200.0D);
        return Double.isFinite(minimum) ? Math.max(0.0D, minimum) : 1200.0D;
    }

    @Override
    public EventOccurrence execute(RandomEventContext context) {
        Player owner = context.target();
        var config = plugin.getEventManager().getConfig();
        Random random = new Random();
        List<RaidComposition.PendingMob> pending = RaidComposition.createPending(
                context.strengthPoints(),
                configuredMobCosts(config.getConfigurationSection("raiding.strength.mob-costs")),
                random);
        int maximumMobs = Math.max(0, config.getInt("raiding.maximum-mobs-per-raid", 40));
        ConfigurationSection folding = config.getConfigurationSection("raiding.folding");
        int strengthThreshold = Math.max(0, getInt(folding, "strength-threshold", 20));
        int maximumFolds = Math.max(0, Math.min(100, getInt(folding, "maximum-folds", 2)));
        if (maximumMobs > 0 && pending.size() > maximumMobs) {
            int foldCount = RaidComposition.foldsForStrength(
                    context.strengthPoints(), strengthThreshold, maximumFolds);
            pending = RaidComposition.fold(pending, foldCount, random);
        }
        List<RaidComposition.PendingMob> lineup = RaidComposition.selectForSpawn(
                pending, maximumMobs, random);
        if (lineup.isEmpty()) {
            return null;
        }

        ConfigurationSection spawnConfig = config.getConfigurationSection("raiding.spawn");
        int centerAttempts = Math.max(1, Math.min(200, getInt(spawnConfig, "center-attempts", 40)));
        Location center = WildernessAnimalSpawns.findGroupCenter(
                context.town(), centerAttempts, random);
        if (center == null) {
            return null;
        }
        int groupRadius = Math.max(1, Math.min(16, getInt(spawnConfig, "group-radius", 5)));
        int attemptsPerMob = Math.max(1, Math.min(100,
                getInt(spawnConfig, "attempts-per-mob", 20)));
        List<Location> spawnLocations = WildernessAnimalSpawns.findGroupLocations(
                center, lineup.size(), groupRadius, attemptsPerMob, random);
        int spawnedCount = 0;
        UUID raidId = context.eventId();
        UUID ownerId = owner.getUniqueId();
        TrackedMobRegistry mobRegistry = new TrackedMobRegistry();
        var ownerKey = plugin.getEventManager().getRaidOwnerKey();
        double damageMultiplier = getDouble(folding, "damage-multiplier", 1.2D);

        for (int mobIndex = 0; mobIndex < lineup.size() && mobIndex < spawnLocations.size(); mobIndex++) {
            RaidComposition.PendingMob selectedMob = lineup.get(mobIndex);
            EntityType type = selectedMob.type();
            Location spawn = spawnLocations.get(mobIndex);
            if (spawn == null || !TownyWilderness.isUnclaimed(spawn)) {
                continue;
            }
            Entity entity = spawn.getWorld().spawnEntity(spawn, type);
            if (!(entity instanceof Mob mob)) {
                entity.remove();
                continue;
            }
            EventMobEffects.applyHighlight(mob);
            applyFoldedAttributes(mob, selectedMob, damageMultiplier);
            mob.setPersistent(true);
            mob.getPersistentDataContainer().set(
                    ownerKey, PersistentDataType.STRING, raidId.toString());
            mob.setTarget(owner);
            mobRegistry.register(mob.getUniqueId());
            spawnedCount++;
        }

        if (spawnedCount == 0) {
            return null;
        }
        ConfigurationSection defense = config.getConfigurationSection("raiding.defense");
        ActiveRaid occurrence = new ActiveRaid(
                plugin, raidId, ownerId, context.town().getName(), context.townPlayers(),
                mobRegistry,
                Math.max(1, Math.min(100, getInt(defense, "success-kill-percentage", 75))),
                Math.max(1, Math.min(1440,
                        getInt(defense, "success-kill-percentage-decay-interval-minutes", 10))),
                Math.max(1L, Math.min(3650L * 24L * 60L,
                        config.getLong("raiding.duration-minutes", 60L))));
        owner.sendMessage(plugin.getEventManager().message("started")
                .replace("%town%", context.town().getName())
                .replace("%count%", String.valueOf(spawnedCount))
                .replace("%points%", String.valueOf(context.strengthPoints())));
        return occurrence;
    }

    private void applyFoldedAttributes(Mob mob, RaidComposition.PendingMob foldedMob,
                                       double damageMultiplier) {
        if (foldedMob.mergeCount() <= 0) {
            return;
        }
        AttributeInstance maximumHealth = mob.getAttribute(Attribute.MAX_HEALTH);
        if (maximumHealth != null) {
            maximumHealth.setBaseValue(maximumHealth.getBaseValue() * foldedMob.memberCount());
            mob.setHealth(maximumHealth.getValue());
        }

        AttributeInstance attackDamage = mob.getAttribute(Attribute.ATTACK_DAMAGE);
        if (attackDamage != null && Double.isFinite(damageMultiplier) && damageMultiplier > 0.0D) {
            double scaledDamage = attackDamage.getBaseValue()
                    * Math.pow(damageMultiplier, foldedMob.mergeCount());
            if (Double.isFinite(scaledDamage)) {
                attackDamage.setBaseValue(scaledDamage);
            }
        }
    }

    private Map<EntityType, Integer> configuredMobCosts(ConfigurationSection section) {
        if (section == null) {
            plugin.getLogger().warning("Missing raiding.strength.mob-costs configuration; raids are disabled.");
            return Map.of();
        }
        var costs = new EnumMap<EntityType, Integer>(EntityType.class);
        for (String key : section.getKeys(false)) {
            EntityType type;
            try {
                type = EntityType.valueOf(key.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException exception) {
                plugin.getLogger().warning(
                        "Ignoring unknown raid mob type in config/events/town-events/raiding.yml: " + key);
                continue;
            }
            int cost = section.getInt(key, 0);
            if (!RaidComposition.isRaidType(type) || cost <= 0) {
                plugin.getLogger().warning(
                        "Ignoring invalid raid mob cost in config/events/town-events/raiding.yml: " + key);
                continue;
            }
            costs.put(type, cost);
        }
        return costs;
    }

    private static int getInt(ConfigurationSection section, String path, int defaultValue) {
        return section == null ? defaultValue : section.getInt(path, defaultValue);
    }

    private static double getDouble(ConfigurationSection section, String path, double defaultValue) {
        if (section == null) {
            return defaultValue;
        }
        double value = section.getDouble(path, defaultValue);
        return Double.isFinite(value) && value > 0.0D ? value : defaultValue;
    }

    /**
     * 保存进行中的袭击状态、敌对实体及结算计时。
     */
    private static final class ActiveRaid implements EventOccurrence {
        private final WorldDynamicsEngine plugin;
        private final UUID raidId;
        private final UUID ownerId;
        private final String townName;
        private final RaidSuccessTracker successTracker = new RaidSuccessTracker();
        private final RaidDefenseTracker defenseTracker;
        private final TrackedMobRegistry mobRegistry;
        private final int baseSuccessPercentage;
        private final long decayIntervalTicks;
        private final Map<UUID, String> participantWorlds = new HashMap<>();
        private final Random random = new Random();
        private final BukkitTask timeoutTask;
        private final RaidProgressBar progressBar;
        private boolean defenseSucceeded;
        private boolean townEmpty;
        private long elapsedTicks;

        private ActiveRaid(WorldDynamicsEngine plugin, UUID raidId, UUID ownerId, String townName,
                           List<Player> townPlayers, TrackedMobRegistry mobRegistry,
                           int defenseSuccessPercentage, int decayIntervalMinutes, long durationMinutes) {
            this.plugin = plugin;
            this.raidId = raidId;
            this.ownerId = ownerId;
            this.townName = townName;
            this.mobRegistry = mobRegistry;
            this.baseSuccessPercentage = defenseSuccessPercentage;
            this.decayIntervalTicks = decayIntervalMinutes * 1200L;
            townEmpty = townPlayers.isEmpty();
            defenseTracker = new RaidDefenseTracker(mobRegistry.livingCount(), defenseSuccessPercentage);
            townPlayers.forEach(this::addParticipant);
            if (townPlayers.stream().noneMatch(player -> player.getUniqueId().equals(ownerId))) {
                successTracker.addParticipant(ownerId);
            }
            long timeoutTicks = durationMinutes * 1200L;
            timeoutTask = Bukkit.getScheduler().runTaskLater(plugin,
                    () -> plugin.getEventManager().finishEvent(raidId, true), timeoutTicks);
            progressBar = new RaidProgressBar(
                    plugin, townName, "劫掠", durationMinutes, this::countRemainingMobs, townPlayers,
                    player -> "", this::onProgressTick);
        }

        @Override
        public boolean isOngoing() {
            return true;
        }

        @Override
        public UUID ownerId() {
            return ownerId;
        }

        @Override
        public UUID eventId() {
            return raidId;
        }

        @Override
        public String eventTypeId() {
            return "raiding";
        }

        @Override
        public String townName() {
            return townName;
        }

        @Override
        public void onPlayerDeath(UUID playerId) {
            successTracker.recordDeath(playerId);
        }

        @Override
        public void onPlayerQuit(UUID playerId) {
            successTracker.recordQuit(playerId);
        }

        @Override
        public void onEntityDeath(EntityDeathEvent event) {
            Entity entity = event.getEntity();
            String taggedOwner = entity.getPersistentDataContainer().get(
                    plugin.getEventManager().getRaidOwnerKey(), PersistentDataType.STRING);
            if (!raidId.toString().equals(taggedOwner)
                    || !mobRegistry.recordDeath(entity.getUniqueId())) {
                return;
            }
            defenseTracker.recordDeath(entity.getUniqueId(), currentSuccessPercentage());
            if (!defenseTracker.isDefenseSuccessful(currentSuccessPercentage())) {
                return;
            }
            defenseSucceeded = true;
            plugin.getEventManager().finishEvent(raidId, false);
        }

        @Override
        public void updateTownPlayers(List<Player> onlinePlayers) {
            townEmpty = onlinePlayers.isEmpty();
            onlinePlayers.forEach(this::addParticipant);
            progressBar.updatePlayers(onlinePlayers);
            List<Player> livingPlayers = onlinePlayers.stream()
                    .filter(player -> player.isOnline() && !player.isDead())
                    .toList();
            Player target = livingPlayers.isEmpty()
                    ? null : livingPlayers.get(random.nextInt(livingPlayers.size()));
            updateRaidTargets(target);
        }

        @Override
        public boolean wasSuccessful() {
            return successTracker.wasSuccessfulOrTownEmpty(townEmpty);
        }

        @Override
        public boolean finishesWhenSuccessful() {
            return true;
        }

        @Override
        public boolean endsWhenTownEmpty() {
            return true;
        }

        @Override
        public void finish(boolean successful) {
            timeoutTask.cancel();
            progressBar.close();
            removeMobs();
            if (successful) {
                plugin.getEventManager().chargeSuccessfulRaidLoss(
                        ownerId, participantWorlds.getOrDefault(ownerId, ""), townName);
            }
            if (defenseSucceeded) {
                plugin.getEventManager().sendTownMessage(
                        townName, plugin.getEventManager().message("defended")
                                .replace("%town%", townName)
                                .replace("%killed%", String.valueOf(defenseTracker.deaths()))
                                .replace("%count%", String.valueOf(defenseTracker.totalMobs())));
                return;
            }
            Player owner = plugin.getServer().getPlayer(ownerId);
            if (owner == null) {
                return;
            }
            if (successful) {
                owner.sendMessage(plugin.getEventManager().message("ended"));
            } else {
                owner.sendMessage(plugin.getEventManager().message("cancelled"));
            }
        }

        private void addParticipant(Player player) {
            UUID playerId = player.getUniqueId();
            successTracker.addParticipant(playerId);
            successTracker.recordOnline(playerId);
            participantWorlds.putIfAbsent(playerId, player.getWorld().getName());
        }

        private void updateRaidTargets(Player target) {
            var ownerKey = plugin.getEventManager().getRaidOwnerKey();
            for (World world : plugin.getServer().getWorlds()) {
                for (Entity entity : world.getEntities()) {
                    String taggedOwner = entity.getPersistentDataContainer().get(
                            ownerKey, PersistentDataType.STRING);
                    if (raidId.toString().equals(taggedOwner) && entity instanceof Mob mob) {
                        mob.setTarget(target);
                    }
                }
            }
        }

        private int countRemainingMobs() {
            return mobRegistry.livingCount();
        }

        private void onProgressTick() {
            elapsedTicks = Math.min(Long.MAX_VALUE - 20L, elapsedTicks) + 20L;
            if (!defenseSucceeded && defenseTracker.isDefenseSuccessful(currentSuccessPercentage())) {
                defenseSucceeded = true;
                plugin.getEventManager().finishEvent(raidId, false);
            }
        }

        private int currentSuccessPercentage() {
            return RaidDefenseTracker.decayedSuccessPercentage(
                    baseSuccessPercentage, elapsedTicks, decayIntervalTicks);
        }

        private void removeMobs() {
            for (World world : plugin.getServer().getWorlds()) {
                for (Entity entity : world.getEntities()) {
                    String taggedOwner = entity.getPersistentDataContainer().get(
                            plugin.getEventManager().getRaidOwnerKey(), PersistentDataType.STRING);
                    if (raidId.toString().equals(taggedOwner)) {
                        entity.remove();
                    }
                }
            }
        }
    }

}
