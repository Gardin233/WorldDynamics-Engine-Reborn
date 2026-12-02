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
import org.bukkit.entity.WanderingTrader;
import org.bukkit.inventory.MerchantRecipe;

/** Spawns a small caravan of wandering traders at the edge of a town's claims. */
final class CaravanEvent implements GameEvent {
    private final WorldDynamicsEngine plugin;
    private final Random random = new Random();

    CaravanEvent(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "caravan";
    }

    @Override
    public EventOccurrence execute(RandomEventContext context) {
        var eventConfig = plugin.getEventManager().getConfig();
        ConfigurationSection spawn = eventConfig.getConfigurationSection("caravan.spawn");
        ConfigurationSection tradeConfig = eventConfig.getConfigurationSection("caravan.custom-trades");
        int count = AnimalEventComposition.randomCount(3, 5, random);
        int centerAttempts = boundedInt(spawn, "center-attempts", 40, 1, 200);
        Location center = WildernessAnimalSpawns.findGroupCenter(
                context.town(), centerAttempts, random);
        if (center == null) {
            return null;
        }

        int groupRadius = boundedInt(spawn, "group-radius", 8, 1, 16);
        int attemptsPerTrader = boundedInt(spawn, "attempts-per-trader", 30, 1, 100);
        List<Location> locations = WildernessAnimalSpawns.findGroupLocations(
                center, count, groupRadius, attemptsPerTrader, random);
        if (locations.size() < count) {
            return null;
        }

        int despawnDelay = boundedInt(spawn, "despawn-delay-ticks", 48_000, 20, 2_400_000);
        int maximumCustomOffers = boundedInt(tradeConfig, "maximum-offers", 3, 0, 20);
        List<MerchantRecipe> customTrades = plugin.getEventManager().getCaravanCustomTrades();
        List<WanderingTrader> traders = new ArrayList<>(count);
        for (Location location : locations) {
            Entity entity = location.getWorld().spawnEntity(location, EntityType.WANDERING_TRADER);
            if (!(entity instanceof WanderingTrader trader)) {
                entity.remove();
                continue;
            }
            trader.setDespawnDelay(despawnDelay);
            trader.resetOffers();
            trader.setRecipes(CaravanTradePool.appendRandom(
                    trader.getRecipes(), customTrades, maximumCustomOffers, random));
            EventMobEffects.applyHighlight(trader);
            traders.add(trader);
        }
        if (traders.size() < count) {
            traders.forEach(Entity::remove);
            return null;
        }

        String arrived = plugin.getEventManager().message("caravan", "arrived")
                .replace("%town%", context.townName())
                .replace("%count%", String.valueOf(traders.size()));
        plugin.getEventManager().sendTownMessage(context.townName(), arrived);
        return new Arrival(context.eventId(), context.target().getUniqueId(), context.townName());
    }

    private static int boundedInt(ConfigurationSection section, String path,
                                  int defaultValue, int minimum, int maximum) {
        int configured = section == null ? defaultValue : section.getInt(path, defaultValue);
        return Math.max(minimum, Math.min(maximum, configured));
    }

    private record Arrival(UUID eventId, UUID ownerId, String townName) implements EventOccurrence {
        @Override
        public String eventTypeId() {
            return "caravan";
        }
    }
}
