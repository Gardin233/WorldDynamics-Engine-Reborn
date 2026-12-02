package com.thatguycy.worlddynamicsengine.manager.event;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.api.event.RandomEventContext;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;

/** Starts a night-only, strength-scaled siege made exclusively of zombies. */
final class ZombieSiegeEvent implements AttackGameEvent {
    private static final int MAXIMUM_ALLOWED_ZOMBIES = 200;

    private final WorldDynamicsEngine plugin;

    ZombieSiegeEvent(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "zombie_siege";
    }

    @Override
    public double minimumTownWealth() {
        double minimum = config().getDouble("zombie-siege.minimum-town-wealth", 1200.0D);
        return Double.isFinite(minimum) ? Math.max(0.0D, minimum) : 1200.0D;
    }

    @Override
    public boolean isEligible(RandomEventContext context) {
        return context != null && context.town() != null && context.town().getWorld() != null
                && PhantomMigrationEvent.isNight(context.town().getWorld().getTime());
    }

    @Override
    public EventOccurrence execute(RandomEventContext context) {
        if (!isEligible(context)) {
            return null;
        }
        return executeAtAnyTime(context);
    }

    EventOccurrence executeForced(RandomEventContext context) {
        return executeAtAnyTime(context);
    }

    private EventOccurrence executeAtAnyTime(RandomEventContext context) {
        ConfigurationSection config = config().getConfigurationSection("zombie-siege");
        ConfigurationSection strength = section(config, "strength");
        ConfigurationSection equipment = section(config, "equipment");
        int maximumZombies = Math.max(0, Math.min(MAXIMUM_ALLOWED_ZOMBIES,
                getInt(config, "maximum-zombies", 60)));
        int logicalCount = ZombieSiegeComposition.zombieCount(
                context.strengthPoints(),
                getDouble(strength, "zombies-per-strength-point", 1.0D),
                MAXIMUM_ALLOWED_ZOMBIES);
        if (logicalCount == 0 || maximumZombies == 0) return null;

        Random random = new Random();
        int strengthPointsPerTier = Math.max(1,
                getInt(strength, "points-per-equipment-tier", 10));
        List<RaidComposition.PendingMob> pending = new ArrayList<>(logicalCount);
        for (int index = 0; index < logicalCount; index++) {
            int quality = ZombieSiegeComposition.rollTier(
                    context.strengthPoints(), strengthPointsPerTier, random).ordinal();
            pending.add(new RaidComposition.PendingMob(EntityType.ZOMBIE, quality, 0, 1));
        }

        ConfigurationSection folding = section(config, "folding");
        int strengthThreshold = Math.max(0, getInt(folding, "strength-threshold", 20));
        int maximumFolds = Math.max(0, Math.min(MAXIMUM_ALLOWED_ZOMBIES,
                getInt(folding, "maximum-folds", 2)));
        int foldCount = Math.max(
                RaidComposition.foldsForStrength(
                        context.strengthPoints(), strengthThreshold, maximumFolds),
                Math.max(0, pending.size() - maximumZombies));
        pending = RaidComposition.fold(pending, foldCount, random);
        List<RaidComposition.PendingMob> lineup = RaidComposition.selectForSpawn(
                pending, maximumZombies, random);
        if (lineup.isEmpty()) return null;

        ConfigurationSection spawnConfig = section(config, "spawn");
        int centerAttempts = Math.max(1, Math.min(200, getInt(spawnConfig, "center-attempts", 40)));
        Location center = WildernessAnimalSpawns.findGroupCenter(context.town(), centerAttempts, random);
        if (center == null) return null;
        int groupRadius = Math.max(1, Math.min(16, getInt(spawnConfig, "group-radius", 5)));
        int attemptsPerZombie = Math.max(1, Math.min(100,
                getInt(spawnConfig, "attempts-per-zombie", 20)));
        List<Location> spawnLocations = WildernessAnimalSpawns.findGroupLocations(
                center, lineup.size(), groupRadius, attemptsPerZombie, random);

        double weaponChance = getChance(equipment, "weapon-chance", 0.65D);
        double armorPieceChance = getChance(equipment, "armor-piece-chance", 0.35D);
        double damageMultiplier = getDouble(folding, "damage-multiplier", 1.2D);
        UUID eventId = context.eventId();
        UUID ownerId = context.target().getUniqueId();
        int spawnedCount = 0;
        for (int index = 0; index < lineup.size() && index < spawnLocations.size(); index++) {
            Location spawn = spawnLocations.get(index);
            if (spawn == null || !TownyWilderness.isUnclaimed(spawn)) continue;
            Entity entity = spawn.getWorld().spawnEntity(spawn, EntityType.ZOMBIE);
            if (!(entity instanceof Zombie zombie)) {
                entity.remove();
                continue;
            }
            RaidComposition.PendingMob selectedMob = lineup.get(index);
            zombie.setAdult();
            EventMobEffects.applyHighlight(zombie);
            applyEquipment(zombie, ZombieSiegeComposition.rollEquipment(
                    ZombieSiegeComposition.EquipmentTier.values()[selectedMob.quality()],
                    weaponChance, armorPieceChance, random));
            applyFoldedAttributes(zombie, selectedMob, damageMultiplier);
            zombie.setTarget(context.target());
            spawnedCount++;
        }
        if (spawnedCount == 0) return null;

        context.target().sendMessage(plugin.getEventManager().message("zombie-siege", "arrived")
                .replace("%town%", context.townName())
                .replace("%count%", String.valueOf(spawnedCount))
                .replace("%points%", String.valueOf(context.strengthPoints())));
        return new Arrival(eventId, ownerId, context.townName());
    }

    private static void applyFoldedAttributes(Zombie zombie, RaidComposition.PendingMob foldedMob,
                                              double damageMultiplier) {
        if (foldedMob.mergeCount() <= 0) return;
        var maximumHealth = zombie.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);
        if (maximumHealth != null) {
            maximumHealth.setBaseValue(maximumHealth.getBaseValue() * foldedMob.memberCount());
            zombie.setHealth(maximumHealth.getValue());
        }
        var attackDamage = zombie.getAttribute(org.bukkit.attribute.Attribute.ATTACK_DAMAGE);
        if (attackDamage != null && Double.isFinite(damageMultiplier) && damageMultiplier > 0.0D) {
            double scaledDamage = attackDamage.getBaseValue()
                    * Math.pow(damageMultiplier, foldedMob.mergeCount());
            if (Double.isFinite(scaledDamage)) {
                attackDamage.setBaseValue(scaledDamage);
            }
        }
    }

    private static void applyEquipment(Zombie zombie, ZombieSiegeComposition.EquipmentRoll roll) {
        EntityEquipment equipment = zombie.getEquipment();
        if (equipment == null) return;
        if (roll.weapon() != null) {
            equipment.setItemInMainHand(new ItemStack(roll.weapon().weapon()));
        }
        if (roll.helmet() != null) equipment.setHelmet(new ItemStack(roll.helmet().helmet()));
        if (roll.chestplate() != null) {
            equipment.setChestplate(new ItemStack(roll.chestplate().chestplate()));
        }
        if (roll.leggings() != null) equipment.setLeggings(new ItemStack(roll.leggings().leggings()));
        if (roll.boots() != null) equipment.setBoots(new ItemStack(roll.boots().boots()));
        equipment.setItemInMainHandDropChance(0.0F);
        equipment.setHelmetDropChance(0.0F);
        equipment.setChestplateDropChance(0.0F);
        equipment.setLeggingsDropChance(0.0F);
        equipment.setBootsDropChance(0.0F);
    }

    private org.bukkit.configuration.file.FileConfiguration config() {
        return plugin.getEventManager().getConfig();
    }

    private static ConfigurationSection section(ConfigurationSection parent, String path) {
        return parent == null ? null : parent.getConfigurationSection(path);
    }

    private static int getInt(ConfigurationSection section, String path, int fallback) {
        return section == null ? fallback : section.getInt(path, fallback);
    }

    private static double getDouble(ConfigurationSection section, String path, double fallback) {
        if (section == null) return fallback;
        double value = section.getDouble(path, fallback);
        return Double.isFinite(value) && value > 0.0D ? value : fallback;
    }

    private static double getChance(ConfigurationSection section, String path, double fallback) {
        if (section == null) return fallback;
        double value = section.getDouble(path, fallback);
        return Double.isFinite(value) ? Math.max(0.0D, Math.min(1.0D, value)) : fallback;
    }

    private record Arrival(UUID eventId, UUID ownerId, String townName) implements EventOccurrence {
        @Override
        public String eventTypeId() {
            return "zombie_siege";
        }

        @Override
        public boolean isOngoing() {
            return false;
        }
    }
}
