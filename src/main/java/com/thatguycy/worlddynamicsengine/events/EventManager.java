package com.thatguycy.worlddynamicsengine.events;

import com.palmergames.bukkit.towny.TownyAPI;
import com.palmergames.bukkit.towny.object.Resident;
import com.palmergames.bukkit.towny.object.Town;
import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.api.event.RandomEvent;
import com.thatguycy.worlddynamicsengine.api.event.RandomEventContext;
import com.thatguycy.worlddynamicsengine.api.event.RandomEventOccurrence;
import com.thatguycy.worlddynamicsengine.api.event.RandomEventRegistry;
import com.thatguycy.worlddynamicsengine.manager.economy.EconomyBridge;
import com.thatguycy.worlddynamicsengine.model.WDEtown;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Location;
import org.bukkit.Chunk;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.plugin.Plugin;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.world.PortalCreateEvent;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

/** 调度游戏事件并管理事件活动期间的生命周期。 */
public final class EventManager implements Listener, RandomEventRegistry {
    private static final String RAID_SUCCESS_LOSS_PERCENT_PATH =
            "generation.successful-raid-loss-percent";
    private static final double DEFAULT_RAID_SUCCESS_LOSS_PERCENT = 1.0D;
    private static final String EVENT_ID_PATTERN = "[a-z0-9][a-z0-9_-]{0,63}";
    private static final List<String> CONFIG_RESOURCES = List.of(
            "config/events/town-events/generation.yml",
            "config/events/road-events/blocking-vindicator.yml",
            "config/events/road-events/pillager-tent.yml",
            "config/events/road-events/structure-generation.yml",
            "config/events/road-events/settings.yml",
            "config/events/town-events/raiding.yml",
            "config/events/town-events/zombie-siege.yml",
            "config/events/town-events/refugees.yml",
            "config/events/town-events/nether-invasion.yml",
            "config/events/town-events/caravan.yml",
            "config/events/town-events/lightning-storm.yml",
            "config/events/town-events/wandering-livestock.yml",
            "config/events/town-events/maddened-animals.yml",
            "config/events/town-events/phantom-migration.yml",
            "config/events/random-text/children-request.yml",
            "config/events/random-text/mislead-enemies.yml",
            "config/events/random-text/weird-villager.yml",
            "config/events/random-text/weapons.yml");

    private final WorldDynamicsEngine plugin;
    private final Map<String, GameEvent> events = new ConcurrentHashMap<>();
    private final Map<String, Plugin> externalEventOwners = new ConcurrentHashMap<>();
    private final Map<UUID, EventOccurrence> activeEvents = new HashMap<>();
    private final Map<String, List<EventOccurrence>> activeTownEvents = new HashMap<>();
    private final Random random = new Random();
    private final RoadEventManager roadEventManager;
    private final RandomTextTaskManager randomTextTaskManager;
    private final NamespacedKey raidOwnerKey;
    private final NamespacedKey netherInvasionKey;
    private final NamespacedKey maddenedAnimalKey;
    private FileConfiguration config;
    private String warnedInvalidFormula;
    private BukkitTask generationTask;

    public EventManager(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
        this.randomTextTaskManager = new RandomTextTaskManager(plugin);
        this.roadEventManager = new RoadEventManager(plugin, this);
        this.raidOwnerKey = new NamespacedKey(plugin, "raid_owner");
        this.netherInvasionKey = new NamespacedKey(plugin, "nether_invasion_id");
        this.maddenedAnimalKey = new NamespacedKey(plugin, "maddened_animal_id");
        events.put("raiding", new RaidingEvent(plugin));
        events.put("zombie_siege", new ZombieSiegeEvent(plugin));
        events.put("caravan", new CaravanEvent(plugin));
        events.put("lightning_storm", new LightningStormEvent(plugin));
        events.put("refugees", new RefugeesEvent(plugin));
        events.put("nether_invasion", new NetherInvasionEvent(plugin));
        events.put("wandering_livestock", new WanderingLivestockEvent(plugin));
        events.put("maddened_animals", new MaddenedAnimalsEvent(plugin));
        events.put("phantom_migration", new PhantomMigrationEvent(plugin));
        events.put("children_request", new ChildrenRequestTextEvent(plugin));
        events.put("mislead_enemies", new MisleadEnemiesTextEvent(plugin));
        events.put("weird_villager", new WeirdVillagerEvent(plugin));
        reload();
    }

    public void reload() {
        loadConfig();
        roadEventManager.reload();
        warnedInvalidFormula = null;
    }

    public void start() {
        stop();
        removeOrphanedEntities();
        randomTextTaskManager.start();
        roadEventManager.start();
        long interval = Math.max(20L, config.getLong("generation.check-interval-ticks", 6000L));
        generationTask = plugin.getServer().getScheduler().runTaskTimer(plugin, this::checkEvents, interval, interval);
    }

    public void stop() {
        if (generationTask != null) {
            generationTask.cancel();
            generationTask = null;
        }
        roadEventManager.stop();
        for (EventOccurrence event : Set.copyOf(activeEvents.values())) {
            finishEvent(event, false);
        }
        activeEvents.clear();
        activeTownEvents.clear();
        randomTextTaskManager.stop();
    }

    public FileConfiguration getConfig() {
        return config;
    }

    public List<MerchantRecipe> getCaravanCustomTrades() {
        return CaravanTradePool.load(config.getConfigurationSection("caravan.custom-trades"));
    }

    public boolean saveCaravanCustomTrades(List<MerchantRecipe> recipes) {
        if (recipes == null || recipes.size() > 1000) {
            return false;
        }
        List<Map<String, Object>> entries;
        try {
            entries = CaravanTradePool.serialize(recipes);
        } catch (IllegalArgumentException exception) {
            return false;
        }

        String path = "caravan.custom-trades.entries";
        Object previous = config.get(path);
        config.set(path, entries);
        try {
            saveEventSection("caravan", configValue("caravan"));
            return true;
        } catch (IOException exception) {
            config.set(path, previous);
            plugin.getLogger().warning("Could not save caravan custom trades: " + exception.getMessage());
            return false;
        }
    }

    public RandomTextTaskManager getRandomTextTaskManager() {
        return randomTextTaskManager;
    }

    public ForceEventResult forceEvent(String eventId, String townName, Player requestedTarget) {
        if (!plugin.getServer().isPrimaryThread()) {
            return ForceEventResult.FAILED;
        }
        GameEvent event = events.get(eventId == null ? "" : eventId.toLowerCase(java.util.Locale.ROOT));
        if (event == null) {
            return ForceEventResult.UNKNOWN_EVENT;
        }

        Town town = TownyAPI.getInstance().getTown(townName);
        if (town == null) {
            return ForceEventResult.INVALID_TOWN;
        }
        WDEtown townRecord = plugin.getTownManager().getTown(town.getName());
        if (townRecord == null) {
            return ForceEventResult.TOWN_NOT_REGISTERED;
        }

        Set<UUID> residentIds = new HashSet<>();
        for (Resident resident : town.getResidents()) {
            if (resident != null && resident.getUUID() != null) {
                residentIds.add(resident.getUUID());
            }
        }
        List<Player> townPlayers = new ArrayList<>();
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (residentIds.contains(player.getUniqueId())) {
                townPlayers.add(player);
            }
        }
        if (townPlayers.isEmpty()) {
            return ForceEventResult.NO_ONLINE_PLAYERS;
        }
        if (requestedTarget != null && !townPlayers.contains(requestedTarget)) {
            return ForceEventResult.INVALID_TARGET;
        }

        UUID mayorId = town.getMayor() == null ? null : town.getMayor().getUUID();
        Player mayor = mayorId == null ? null : townPlayers.stream()
                .filter(player -> player.getUniqueId().equals(mayorId))
                .findFirst().orElse(null);
        Player target = requestedTarget != null ? requestedTarget
                : event instanceof RandomTextEvent ? mayor : townPlayers.get(random.nextInt(townPlayers.size()));
        if (target == null) {
            return ForceEventResult.NO_ONLINE_MAYOR;
        }

        int population = Math.max(town.getResidents().size(), townPlayers.size());
        int strengthPoints = 1;
        if (event.requiresStrengthPoints()) {
            String formula = config.getString("generation.strength-formula", "max(1, floor(wealth / 10000))");
            int maximumPoints = Math.max(0, config.getInt("generation.maximum-strength-points", 100));
            try {
                strengthPoints = StrengthFormulaEvaluator.calculatePoints(
                        formula, townRecord.getWealth(), maximumPoints);
            } catch (IllegalArgumentException exception) {
                plugin.getLogger().warning("Cannot force random event '" + event.id()
                        + "' because generation.strength-formula is invalid: " + exception.getMessage());
                return ForceEventResult.INVALID_STRENGTH_FORMULA;
            }
            int unscaledStrengthPoints = strengthPoints;
            int onlineScaledStrengthPoints = StrengthFormulaEvaluator.scalePointsForOnlinePopulation(
                    unscaledStrengthPoints, townPlayers.size(), population);
            strengthPoints = strengthPointsForEvent(
                    event, unscaledStrengthPoints, onlineScaledStrengthPoints);
            double multiplier = event instanceof RandomTextEvent textEvent
                    ? textEvent.rollStrengthMultiplier(random) : event.strengthMultiplier();
            strengthPoints = StrengthFormulaEvaluator.applyMultiplier(strengthPoints, multiplier);
        }

        RandomEventContext context = new RandomEventContext(
                UUID.randomUUID(), target, town, townRecord.getWealth(), townPlayers.size(),
                population, townPlayers, strengthPoints);
        return executeForcedEvent(event.id(), context)
                ? ForceEventResult.STARTED : ForceEventResult.START_FAILED;
    }

    /**
     * 封装管理员强制触发事件的操作结果。
     */
    public enum ForceEventResult {
        STARTED,
        UNKNOWN_EVENT,
        INVALID_TOWN,
        TOWN_NOT_REGISTERED,
        NO_ONLINE_PLAYERS,
        INVALID_TARGET,
        NO_ONLINE_MAYOR,
        INVALID_STRENGTH_FORMULA,
        START_FAILED,
        FAILED
    }

    public CloseEventsResult closeEvents(String eventId, String townName) {
        if (!plugin.getServer().isPrimaryThread()) {
            return new CloseEventsResult(CloseEventsStatus.FAILED, 0);
        }
        boolean closeAllTypes = eventId != null && eventId.equalsIgnoreCase("all");
        if (!closeAllTypes && (eventId == null
                || !events.containsKey(eventId.toLowerCase(java.util.Locale.ROOT)))) {
            return new CloseEventsResult(CloseEventsStatus.UNKNOWN_EVENT, 0);
        }
        Town town = TownyAPI.getInstance().getTown(townName);
        if (town == null) {
            return new CloseEventsResult(CloseEventsStatus.INVALID_TOWN, 0);
        }

        List<EventOccurrence> matches = activeEvents.values().stream()
                .filter(occurrence -> occurrence.townName().equalsIgnoreCase(town.getName()))
                .filter(occurrence -> closeAllTypes
                        || occurrence.eventTypeId().equalsIgnoreCase(eventId))
                .toList();
        if (matches.isEmpty()) {
            return new CloseEventsResult(CloseEventsStatus.NO_ACTIVE_EVENTS, 0);
        }

        for (EventOccurrence occurrence : matches) {
            try {
                occurrence.onForcedClose();
            } catch (RuntimeException exception) {
                logApiFailure(occurrence.eventTypeId(), "forced-close callback", exception);
            } finally {
                finishEvent(occurrence, false);
            }
        }
        return new CloseEventsResult(CloseEventsStatus.CLOSED, matches.size());
    }

    /**
     * 定义关闭活动事件操作的结果状态。
     */
    public enum CloseEventsStatus {
        CLOSED,
        UNKNOWN_EVENT,
        INVALID_TOWN,
        NO_ACTIVE_EVENTS,
        FAILED
    }

    /**
     * 封装关闭活动事件的统计结果及状态信息。
     */
    public record CloseEventsResult(CloseEventsStatus status, int closedCount) {
    }

    @Override
    public boolean register(Plugin owner, RandomEvent event) {
        if (!plugin.getServer().isPrimaryThread() || owner == null || event == null) {
            return false;
        }

        String eventId;
        double defaultWeight;
        double minimumTownWealth;
        double strengthMultiplier;
        boolean requiresStrengthPoints;
        try {
            eventId = event.id();
            defaultWeight = event.defaultWeight();
            minimumTownWealth = event.minimumTownWealth();
            strengthMultiplier = event.strengthMultiplier();
            requiresStrengthPoints = event.requiresStrengthPoints();
        } catch (RuntimeException exception) {
            plugin.getLogger().warning("Rejected random event whose metadata failed: " + exception.getMessage());
            return false;
        }
        if (eventId == null || !eventId.matches(EVENT_ID_PATTERN)) {
            plugin.getLogger().warning("Rejected random event with invalid ID: " + eventId);
            return false;
        }
        if (!Double.isFinite(defaultWeight) || defaultWeight < 0.0D
                || !Double.isFinite(strengthMultiplier) || strengthMultiplier < 0.0D
                || Double.isNaN(minimumTownWealth)) {
            plugin.getLogger().warning("Rejected random event with invalid metadata: " + eventId);
            return false;
        }
        if (events.putIfAbsent(eventId, new RegisteredGameEvent(
                eventId, event, defaultWeight, minimumTownWealth,
                strengthMultiplier, requiresStrengthPoints)) != null) {
            return false;
        }

        externalEventOwners.put(eventId, owner);
        return true;
    }

    @Override
    public boolean unregister(Plugin owner, String eventId) {
        if (!plugin.getServer().isPrimaryThread() || owner == null || eventId == null
                || externalEventOwners.get(eventId) != owner) {
            return false;
        }

        externalEventOwners.remove(eventId);
        events.remove(eventId);
        for (EventOccurrence occurrence : List.copyOf(activeEvents.values())) {
            if (occurrence.eventTypeId().equals(eventId)) {
                finishEvent(occurrence, false);
            }
        }
        return true;
    }

    @Override
    public List<String> registeredEventIds() {
        return events.keySet().stream().sorted().toList();
    }

    NamespacedKey getRaidOwnerKey() {
        return raidOwnerKey;
    }

    NamespacedKey getNetherInvasionKey() {
        return netherInvasionKey;
    }

    NamespacedKey getMaddenedAnimalKey() {
        return maddenedAnimalKey;
    }

    String message(String key) {
        return message("raiding", key);
    }

    String message(String eventId, String key) {
        return config.getString(eventId + ".messages." + key, "")
                .replace("%percent%", formatRaidSuccessLossPercent(
                        config.getDouble(RAID_SUCCESS_LOSS_PERCENT_PATH,
                                DEFAULT_RAID_SUCCESS_LOSS_PERCENT)));
    }

    void sendTownMessage(String townName, String text) {
        for (Player player : onlineTownPlayers(townName, null)) {
            player.sendMessage(text);
        }
    }

    RandomEventContext refreshTownContext(RandomEventContext sourceContext) {
        if (sourceContext == null) {
            return null;
        }
        Set<UUID> residentIds = new HashSet<>();
        for (Resident resident : sourceContext.town().getResidents()) {
            if (resident != null && resident.getUUID() != null) {
                residentIds.add(resident.getUUID());
            }
        }
        List<Player> onlinePlayers = new ArrayList<>(plugin.getServer().getOnlinePlayers().stream()
                .filter(player -> residentIds.contains(player.getUniqueId()))
                .toList());
        if (onlinePlayers.isEmpty()) {
            return null;
        }
        UUID currentMayorId = sourceContext.town().getMayor() == null
                ? null : sourceContext.town().getMayor().getUUID();
        Player target = onlinePlayers.stream()
                .filter(player -> player.getUniqueId().equals(currentMayorId))
                .findFirst().orElse(onlinePlayers.get(0));
        return new RandomEventContext(sourceContext.eventId(), target, sourceContext.town(),
                sourceContext.townWealth(), onlinePlayers.size(),
                sourceContext.town().getResidents().size(), onlinePlayers, sourceContext.strengthPoints());
    }

    boolean executeForcedEvent(String eventId, RandomEventContext sourceContext) {
        if (!plugin.getServer().isPrimaryThread() || sourceContext == null) {
            return false;
        }
        GameEvent event = events.get(eventId);
        if (event == null) {
            return false;
        }
        RandomEventContext context = new RandomEventContext(
                UUID.randomUUID(), sourceContext.target(), sourceContext.town(),
                sourceContext.townWealth(), sourceContext.onlinePopulation(),
                sourceContext.population(), sourceContext.townPlayers(), sourceContext.strengthPoints());
        EventOccurrence occurrence = event instanceof ZombieSiegeEvent zombieSiege
                ? zombieSiege.executeForced(context)
                : event.execute(context);
        if (occurrence == null) {
            return false;
        }
        trackOccurrence(occurrence);
        return true;
    }

    void chargeSuccessfulRaidLoss(UUID playerId, String worldName, String townName) {
        chargeSuccessfulRaidLoss(playerId, worldName, townName, "raiding");
    }

    void chargeSuccessfulRaidLoss(UUID playerId, String worldName, String townName, String eventId) {
        EconomyBridge economy = plugin.getEconomyBridge();
        if (economy == null || !economy.supportsExactCurrency(economy.getDefaultCurrency())) {
            return;
        }
        String currency = economy.getDefaultCurrency();
        Set<UUID> chargedPlayers = new HashSet<>();
        if (playerId != null) {
            chargeRaidLoss(playerId, worldName, economy, currency, eventId);
            chargedPlayers.add(playerId);
        }
        for (Player player : onlineTownPlayers(townName, null)) {
            if (chargedPlayers.add(player.getUniqueId())) {
                chargeRaidLoss(player.getUniqueId(), player.getWorld().getName(), economy, currency, eventId);
            }
        }
    }

    private void chargeRaidLoss(UUID playerId, String worldName,
                                EconomyBridge economy, String currency, String eventId) {
        BigDecimal balance = economy.getBalance(playerId, worldName, currency).max(BigDecimal.ZERO);
        BigDecimal loss = calculateRaidSuccessLoss(balance,
                config.getDouble(RAID_SUCCESS_LOSS_PERCENT_PATH, DEFAULT_RAID_SUCCESS_LOSS_PERCENT));
        if (loss.signum() > 0 && economy.withdrawExact(
                playerId, worldName, economy.charge(loss, currency)).success()) {
            Player player = plugin.getServer().getPlayer(playerId);
            if (player != null) {
                player.sendMessage(message(eventId, "money-lost")
                        .replace("%amount%", economy.format(loss, currency)));
            }
        }
    }

    static BigDecimal calculateRaidSuccessLoss(BigDecimal balance, double configuredPercent) {
        BigDecimal safeBalance = balance == null ? BigDecimal.ZERO : balance.max(BigDecimal.ZERO);
        BigDecimal lossRate = normalizeRaidSuccessLossPercent(configuredPercent).movePointLeft(2);
        return safeBalance.multiply(lossRate).setScale(2, RoundingMode.HALF_UP);
    }

    static BigDecimal normalizeRaidSuccessLossPercent(double configuredPercent) {
        if (!Double.isFinite(configuredPercent)) {
            return BigDecimal.valueOf(DEFAULT_RAID_SUCCESS_LOSS_PERCENT);
        }
        return BigDecimal.valueOf(Math.max(0.0D, Math.min(100.0D, configuredPercent)));
    }

    private static String formatRaidSuccessLossPercent(double configuredPercent) {
        return normalizeRaidSuccessLossPercent(configuredPercent)
                .stripTrailingZeros()
                .toPlainString();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        Town town = TownyAPI.getInstance().getTown(player);
        if (town == null) {
            return;
        }
        List<Player> townPlayers = onlineTownPlayers(town.getName(), null);
        for (EventOccurrence activeEvent : activeEventsForTown(town.getName())) {
            activeEvent.updateTownPlayers(townPlayers);
            activeEvent.onPlayerDeath(player.getUniqueId());
            if (activeEvent.finishesWhenSuccessful() && activeEvent.wasSuccessful()) {
                finishEvent(activeEvent, true);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntityDeath(EntityDeathEvent event) {
        for (EventOccurrence activeEvent : List.copyOf(activeEvents.values())) {
            activeEvent.onEntityDeath(event);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        Town town = TownyAPI.getInstance().getTown(player);
        if (town == null) {
            return;
        }

        List<EventOccurrence> townEvents = activeEventsForTown(town.getName());
        if (townEvents.isEmpty()) {
            return;
        }
        List<Player> remainingPlayers = onlineTownPlayers(town.getName(), player.getUniqueId());
        for (EventOccurrence activeEvent : townEvents) {
            activeEvent.updateTownPlayers(remainingPlayers);
            activeEvent.onPlayerQuit(player.getUniqueId());
            boolean successful = activeEvent.wasSuccessful();
            if ((activeEvent.finishesWhenSuccessful() && successful)
                    || (remainingPlayers.isEmpty() && activeEvent.endsWhenTownEmpty())) {
                finishEvent(activeEvent, successful);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        for (EventOccurrence activeEvent : List.copyOf(activeEvents.values())) {
            if (activeEvent.onBlockBreak(event)) {
                finishEvent(activeEvent, true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        for (EventOccurrence activeEvent : List.copyOf(activeEvents.values())) {
            if (activeEvent.shouldCancelBlockPlace(event)) {
                event.setCancelled(true);
                event.getPlayer().sendMessage(message("nether-invasion", "building-blocked"));
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityPortal(EntityPortalEvent event) {
        for (EventOccurrence activeEvent : List.copyOf(activeEvents.values())) {
            if (activeEvent.shouldCancelPortal(event)) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPortalCreate(PortalCreateEvent event) {
        if (event.getReason() != PortalCreateEvent.CreateReason.FIRE) {
            return;
        }
        for (EventOccurrence activeEvent : List.copyOf(activeEvents.values())) {
            if (activeEvent.shouldBlockPortalActivation(event)) {
                event.setCancelled(true);
                notifyPortalActivationBlocked(event);
                return;
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        if (event.getTo() == null) {
            return;
        }
        for (EventOccurrence activeEvent : List.copyOf(activeEvents.values())) {
            Location ejection = activeEvent.ejectPlayerFromPortal(event);
            if (ejection != null) {
                event.setTo(ejection);
                return;
            }
        }
        roadEventManager.onPlayerMove(event);
    }

    private void notifyPortalActivationBlocked(PortalCreateEvent event) {
        String warning = message("nether-invasion", "portal-activation-blocked");
        if (event.getEntity() instanceof Player player) {
            player.sendMessage(warning);
            return;
        }
        if (event.getBlocks().isEmpty()) {
            return;
        }
        Location portalLocation = event.getBlocks().get(0).getLocation().add(0.5D, 0.5D, 0.5D);
        for (Player player : event.getWorld().getPlayers()) {
            if (player.getLocation().distanceSquared(portalLocation) <= 32.0D * 32.0D) {
                player.sendMessage(warning);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerJoin(PlayerJoinEvent event) {
        plugin.getServer().getScheduler().runTask(plugin, () -> updateActiveTownPlayers(event.getPlayer()));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        plugin.getServer().getScheduler().runTask(plugin, () -> updateActiveTownPlayers(event.getPlayer()));
    }

    @EventHandler
    public void onPluginDisable(PluginDisableEvent event) {
        List<String> eventIds = externalEventOwners.entrySet().stream()
                .filter(entry -> entry.getValue() == event.getPlugin())
                .map(Map.Entry::getKey)
                .toList();
        for (String eventId : eventIds) {
            unregister(event.getPlugin(), eventId);
        }
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        removeOrphanedEntities(event.getChunk());
    }

    private void checkEvents() {
        reconcileActiveTownEvents();
        if (!config.getBoolean("generation.enabled", true)) {
            return;
        }
        double configuredChance = config.getDouble("generation.chance-per-town-check", 0.05D);
        double chance = Double.isFinite(configuredChance)
                ? Math.max(0.0D, Math.min(1.0D, configuredChance)) : 0.0D;
        double configuredNoEventChance = config.getDouble("generation.no-event-chance", 0.25D);
        double noEventChance = Double.isFinite(configuredNoEventChance)
                ? Math.max(0.0D, Math.min(1.0D, configuredNoEventChance)) : 0.0D;
        String formula = config.getString("generation.strength-formula", "max(1, floor(wealth / 10000))");
        int maximumPoints = Math.max(0, config.getInt("generation.maximum-strength-points", 100));

        for (OnlineTown onlineTown : collectOnlineTowns()) {
            String townName = onlineTown.town().getName();
            List<GameEvent> eligibleEvents = eligibleEvents(
                    onlineTown.townWealth(), onlineTown.mayor() != null);
            if (eligibleEvents.isEmpty() || random.nextDouble() >= chance) {
                continue;
            }
            if (random.nextDouble() < noEventChance) {
                continue;
            }

            int unscaledStrengthPoints = 1;
            int onlineScaledStrengthPoints = 1;
            boolean hasStrengthEvent = eligibleEvents.stream().anyMatch(GameEvent::requiresStrengthPoints);
            if (hasStrengthEvent) {
                try {
                    unscaledStrengthPoints = StrengthFormulaEvaluator.calculatePoints(
                            formula, onlineTown.townWealth(), maximumPoints);
                    warnedInvalidFormula = null;
                } catch (IllegalArgumentException exception) {
                    if (!formula.equals(warnedInvalidFormula)) {
                        plugin.getLogger().warning("Invalid generation.strength-formula; skipping strength-dependent events: "
                                + exception.getMessage());
                        warnedInvalidFormula = formula;
                    }
                    eligibleEvents.removeIf(GameEvent::requiresStrengthPoints);
                }
                if (eligibleEvents.stream().anyMatch(GameEvent::requiresStrengthPoints)) {
                    onlineScaledStrengthPoints = StrengthFormulaEvaluator.scalePointsForOnlinePopulation(
                            unscaledStrengthPoints,
                            onlineTown.onlinePlayers().size(),
                            onlineTown.population());
                    int rawPointsForEligibility = unscaledStrengthPoints;
                    int scaledPointsForEligibility = onlineScaledStrengthPoints;
                    eligibleEvents.removeIf(event -> event.requiresStrengthPoints()
                            && strengthPointsForEvent(event, rawPointsForEligibility,
                            scaledPointsForEligibility) <= 0);
                }
            }
            if (eligibleEvents.isEmpty()) {
                continue;
            }

            GameEvent selected = chooseEvent(eligibleEvents);
            if (selected == null) {
                continue;
            }
            Player target = selected instanceof RandomTextEvent
                    ? onlineTown.mayor()
                    : onlineTown.onlinePlayers().get(random.nextInt(onlineTown.onlinePlayers().size()));
            int selectedStrengthPoints = strengthPointsForEvent(
                    selected, unscaledStrengthPoints, onlineScaledStrengthPoints);
            RandomEventContext context = new RandomEventContext(
                    UUID.randomUUID(), target, onlineTown.town(), onlineTown.townWealth(),
                    onlineTown.onlinePlayers().size(), onlineTown.population(),
                    onlineTown.onlinePlayers(), selectedStrengthPoints);
            if (selected.requiresStrengthPoints()) {
                double multiplier = selected instanceof RandomTextEvent textEvent
                        ? textEvent.rollStrengthMultiplier(random) : selected.strengthMultiplier();
                context = context.withStrengthPoints(StrengthFormulaEvaluator.applyMultiplier(
                        selectedStrengthPoints, multiplier));
            }
            if (!selected.isEligible(context)) {
                continue;
            }
            EventOccurrence occurrence = selected.execute(context);
            if (occurrence != null) {
                trackOccurrence(occurrence);
            }
        }
    }

    private List<OnlineTown> collectOnlineTowns() {
        Map<String, Town> towns = new LinkedHashMap<>();
        Map<String, List<Player>> onlinePlayers = new LinkedHashMap<>();
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            Town town = TownyAPI.getInstance().getTown(player);
            if (town == null) {
                continue;
            }
            towns.putIfAbsent(town.getName(), town);
            onlinePlayers.computeIfAbsent(town.getName(), ignored -> new ArrayList<>()).add(player);
        }

        List<OnlineTown> result = new ArrayList<>();
        for (Map.Entry<String, List<Player>> entry : onlinePlayers.entrySet()) {
            Town town = towns.get(entry.getKey());
            WDEtown record = plugin.getTownManager().getTown(entry.getKey());
            if (town == null || record == null) {
                continue;
            }
            Set<UUID> residentIds = new HashSet<>();
            for (Resident resident : town.getResidents()) {
                if (resident != null && resident.getUUID() != null) {
                    residentIds.add(resident.getUUID());
                }
            }
            List<Player> townOnline = entry.getValue().stream()
                    .filter(player -> residentIds.contains(player.getUniqueId()))
                    .toList();
            if (townOnline.isEmpty()) {
                continue;
            }
            int population = Math.max(town.getResidents().size(), townOnline.size());
            UUID mayorId = town.getMayor() == null ? null : town.getMayor().getUUID();
            Player mayor = townOnline.stream()
                    .filter(player -> player.getUniqueId().equals(mayorId))
                    .findFirst().orElse(null);
            result.add(new OnlineTown(town, townOnline, population, record.getWealth(), mayor));
        }
        return result;
    }

    private List<GameEvent> eligibleEvents(double townWealth, boolean mayorOnline) {
        List<GameEvent> eligible = new ArrayList<>();
        for (GameEvent event : List.copyOf(events.values())) {
            if (event instanceof RandomTextEvent && !mayorOnline) {
                continue;
            }
            if (eventWeight(event) <= 0.0D) {
                continue;
            }
            double minimumTownWealth = event.minimumTownWealth();
            if (Double.isNaN(minimumTownWealth) || townWealth < minimumTownWealth) {
                continue;
            }
            eligible.add(event);
        }
        return eligible;
    }

    private GameEvent chooseEvent(List<GameEvent> eligibleEvents) {
        double totalWeight = eligibleEvents.stream()
                .mapToDouble(this::eventWeight)
                .sum();
        if (!Double.isFinite(totalWeight) || totalWeight <= 0.0D) {
            return null;
        }
        double selection = random.nextDouble() * totalWeight;
        for (GameEvent event : eligibleEvents) {
            selection -= eventWeight(event);
            if (selection < 0.0D) {
                return event;
            }
        }
        return eligibleEvents.get(eligibleEvents.size() - 1);
    }

    private double eventWeight(GameEvent event) {
        double weight = config.getDouble("generation.event-weights." + event.id(), event.defaultWeight());
        return Double.isFinite(weight) ? Math.max(0.0D, weight) : 0.0D;
    }

    private int strengthPointsForEvent(GameEvent event, int unscaledPoints, int onlineScaledPoints) {
        boolean scaleByOnlinePopulation = !(event instanceof RandomTextEvent textEvent)
                || textEvent.scalesStrengthForOnlinePopulation();
        return StrengthFormulaEvaluator.pointsForEvent(
                unscaledPoints, onlineScaledPoints, scaleByOnlinePopulation);
    }

    private void trackOccurrence(EventOccurrence occurrence) {
        boolean ongoing = occurrence.isOngoing();
        if (ongoing) {
            activeEvents.put(occurrence.eventId(), occurrence);
            activeTownEvents.computeIfAbsent(occurrence.townName(), ignored -> new ArrayList<>()).add(occurrence);
        }
        recordTownHistoryEvent(occurrence.townName(),
                ongoing ? "TOWN_RANDOM_EVENT_STARTED" : "TOWN_RANDOM_EVENT_OCCURRED",
                Map.of("event", occurrence.eventTypeId()));
    }

    private void finishEvent(EventOccurrence occurrence, boolean successful) {
        boolean tracked = activeEvents.remove(occurrence.eventId(), occurrence);
        List<EventOccurrence> townEvents = activeTownEvents.get(occurrence.townName());
        if (townEvents != null) {
            townEvents.remove(occurrence);
            if (townEvents.isEmpty()) {
                activeTownEvents.remove(occurrence.townName());
            }
        }
        try {
            occurrence.finish(successful);
        } finally {
            if (tracked) {
                recordTownHistoryEvent(occurrence.townName(), "TOWN_RANDOM_EVENT_FINISHED",
                        Map.of("event", occurrence.eventTypeId(),
                                "result", successful ? "SUCCESS" : "FAILED"));
            }
        }
    }

    private void recordTownHistoryEvent(String townName, String type, Map<String, Object> values) {
        var history = plugin.getTownHistoryManager();
        if (history == null) return;
        try {
            history.recordEvent(townName, type, values);
        } catch (RuntimeException exception) {
            plugin.getLogger().warning("Could not record random event '" + values.get("event")
                    + "' in the town chronicle: " + exception.getMessage());
        }
    }

    void finishEvent(UUID eventId, boolean successful) {
        EventOccurrence occurrence = activeEvents.get(eventId);
        if (occurrence != null) {
            finishEvent(occurrence, successful);
        }
    }

    private void updateActiveTownPlayers(Player player) {
        Town town = TownyAPI.getInstance().getTown(player);
        if (town == null) {
            return;
        }
        List<EventOccurrence> townEvents = activeEventsForTown(town.getName());
        if (!townEvents.isEmpty()) {
            List<Player> players = onlineTownPlayers(town.getName(), null);
            for (EventOccurrence occurrence : townEvents) {
                occurrence.updateTownPlayers(players);
            }
        }
    }

    private void reconcileActiveTownEvents() {
        for (EventOccurrence occurrence : List.copyOf(activeEvents.values())) {
            List<Player> townPlayers = onlineTownPlayers(occurrence.townName(), null);
            occurrence.updateTownPlayers(townPlayers);
            if (townPlayers.isEmpty() && occurrence.endsWhenTownEmpty()) {
                finishEvent(occurrence, occurrence.wasSuccessful());
            }
        }
    }

    private List<EventOccurrence> activeEventsForTown(String townName) {
        return List.copyOf(activeTownEvents.getOrDefault(townName, List.of()));
    }

    private List<Player> onlineTownPlayers(String townName, UUID excludedPlayer) {
        List<Player> townPlayers = new ArrayList<>();
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            if (player.getUniqueId().equals(excludedPlayer)) {
                continue;
            }
            Town town = TownyAPI.getInstance().getTown(player);
            if (town != null && town.getName().equalsIgnoreCase(townName)) {
                townPlayers.add(player);
            }
        }
        return townPlayers;
    }

    private void removeOrphanedEntities() {
        for (var world : plugin.getServer().getWorlds()) {
            for (var entity : world.getEntities()) {
                removeIfOrphaned(entity);
            }
        }
    }

    private void removeOrphanedEntities(Chunk chunk) {
        for (var entity : chunk.getEntities()) {
            removeIfOrphaned(entity);
        }
    }

    private void removeIfOrphaned(org.bukkit.entity.Entity entity) {
        String owner = entity.getPersistentDataContainer().get(raidOwnerKey, PersistentDataType.STRING);
        if (owner != null) {
            try {
                if (!activeEvents.containsKey(UUID.fromString(owner))) {
                    entity.remove();
                }
            } catch (IllegalArgumentException exception) {
                entity.remove();
            }
        }

        String invasionId = entity.getPersistentDataContainer().get(
                netherInvasionKey, PersistentDataType.STRING);
        if (invasionId != null) {
            try {
                if (!activeEvents.containsKey(UUID.fromString(invasionId))) {
                    entity.remove();
                }
            } catch (IllegalArgumentException exception) {
                entity.remove();
            }
        }

        String maddenedAnimalId = entity.getPersistentDataContainer().get(
                maddenedAnimalKey, PersistentDataType.STRING);
        if (maddenedAnimalId != null) {
            try {
                if (!activeEvents.containsKey(UUID.fromString(maddenedAnimalId))) {
                    entity.remove();
                }
            } catch (IllegalArgumentException exception) {
                entity.remove();
            }
        }
    }

    private void logApiFailure(String eventId, String operation, RuntimeException exception) {
        plugin.getLogger().warning("Random event '" + eventId + "' failed during " + operation
                + ": " + exception.getMessage());
    }

    /**
     * 保存已注册事件及其权重和触发配置。
     */
    private final class RegisteredGameEvent implements GameEvent {
        private final String eventId;
        private final RandomEvent delegate;
        private final double defaultWeight;
        private final double minimumTownWealth;
        private final double strengthMultiplier;
        private final boolean requiresStrengthPoints;

        private RegisteredGameEvent(String eventId, RandomEvent delegate, double defaultWeight,
                                    double minimumTownWealth, double strengthMultiplier,
                                    boolean requiresStrengthPoints) {
            this.eventId = eventId;
            this.delegate = delegate;
            this.defaultWeight = defaultWeight;
            this.minimumTownWealth = minimumTownWealth;
            this.strengthMultiplier = strengthMultiplier;
            this.requiresStrengthPoints = requiresStrengthPoints;
        }

        @Override
        public String id() {
            return eventId;
        }

        @Override
        public double defaultWeight() {
            return defaultWeight;
        }

        @Override
        public double minimumTownWealth() {
            return minimumTownWealth;
        }

        @Override
        public boolean requiresStrengthPoints() {
            return requiresStrengthPoints;
        }

        @Override
        public double strengthMultiplier() {
            return strengthMultiplier;
        }

        @Override
        public boolean isEligible(RandomEventContext context) {
            try {
                return delegate.isEligible(context);
            } catch (RuntimeException exception) {
                logApiFailure(eventId, "eligibility check", exception);
                return false;
            }
        }

        @Override
        public EventOccurrence execute(RandomEventContext context) {
            try {
                RandomEventOccurrence occurrence = delegate.execute(context);
                return occurrence == null ? null : new RegisteredOccurrence(
                        context.eventId(), eventId, context.target().getUniqueId(),
                        context.townName(), occurrence);
            } catch (RuntimeException exception) {
                logApiFailure(eventId, "execution", exception);
                return null;
            }
        }
    }

    /**
     * 保存事件实例与其所属事件、城镇和生命周期状态的关联。
     */
    private final class RegisteredOccurrence implements EventOccurrence {
        private final UUID eventId;
        private final String eventTypeId;
        private final UUID ownerId;
        private final String townName;
        private final RandomEventOccurrence delegate;

        private RegisteredOccurrence(UUID eventId, String eventTypeId, UUID ownerId, String townName,
                                     RandomEventOccurrence delegate) {
            this.eventId = eventId;
            this.eventTypeId = eventTypeId;
            this.ownerId = ownerId;
            this.townName = townName;
            this.delegate = delegate;
        }

        @Override
        public UUID eventId() {
            return eventId;
        }

        @Override
        public String eventTypeId() {
            return eventTypeId;
        }

        @Override
        public UUID ownerId() {
            return ownerId;
        }

        @Override
        public String townName() {
            return townName;
        }

        @Override
        public boolean isOngoing() {
            try {
                return delegate.isOngoing();
            } catch (RuntimeException exception) {
                logApiFailure(eventTypeId, "lifecycle initialization", exception);
                finish(false);
                return false;
            }
        }

        @Override
        public boolean endsWhenTownEmpty() {
            try {
                return delegate.endsWhenTownEmpty();
            } catch (RuntimeException exception) {
                logApiFailure(eventTypeId, "empty-town policy", exception);
                return true;
            }
        }

        @Override
        public void onPlayerDeath(UUID playerId) {
            try {
                delegate.onPlayerDeath(playerId);
            } catch (RuntimeException exception) {
                logApiFailure(eventTypeId, "player-death callback", exception);
            }
        }

        @Override
        public void onEntityDeath(EntityDeathEvent event) {
            if (delegate instanceof EventOccurrence occurrence) {
                try {
                    occurrence.onEntityDeath(event);
                } catch (RuntimeException exception) {
                    logApiFailure(eventTypeId, "entity-death callback", exception);
                }
            }
        }

        @Override
        public void onPlayerQuit(UUID playerId) {
            if (delegate instanceof EventOccurrence occurrence) {
                try {
                    occurrence.onPlayerQuit(playerId);
                } catch (RuntimeException exception) {
                    logApiFailure(eventTypeId, "player-quit callback", exception);
                }
            }
        }

        @Override
        public void updateTownPlayers(List<Player> onlinePlayers) {
            try {
                delegate.updateTownPlayers(onlinePlayers);
            } catch (RuntimeException exception) {
                logApiFailure(eventTypeId, "town-player update", exception);
            }
        }

        @Override
        public boolean wasSuccessful() {
            try {
                return delegate.wasSuccessful();
            } catch (RuntimeException exception) {
                logApiFailure(eventTypeId, "success check", exception);
                return false;
            }
        }

        @Override
        public boolean finishesWhenSuccessful() {
            try {
                return delegate.finishesWhenSuccessful();
            } catch (RuntimeException exception) {
                logApiFailure(eventTypeId, "success completion policy", exception);
                return false;
            }
        }

        @Override
        public void finish(boolean successful) {
            try {
                delegate.finish(successful);
            } catch (RuntimeException exception) {
                logApiFailure(eventTypeId, "finish callback", exception);
            }
        }

        @Override
        public void onForcedClose() {
            if (delegate instanceof EventOccurrence occurrence) {
                try {
                    occurrence.onForcedClose();
                } catch (RuntimeException exception) {
                    logApiFailure(eventTypeId, "forced-close callback", exception);
                }
            }
        }
    }

    /**
     * 封装城镇标识、在线居民和财富等事件抽选数据。
     */
    private record OnlineTown(Town town, List<Player> onlinePlayers, int population,
                              double townWealth, Player mayor) {
    }

    private void loadConfig() {
        config = new YamlConfiguration();
        Set<String> loadedResources = new HashSet<>();
        for (String resource : CONFIG_RESOURCES) {
            File file = new File(plugin.getDataFolder(), resource);
            if (!file.isFile()) {
                plugin.saveResource(resource, false);
            }
            FileConfiguration fragment = YamlConfiguration.loadConfiguration(file);
            boolean changed = migrateLegacyTextGeneration(resource, fragment);
            changed |= repairEventDefaults(resource, fragment);
            if (changed) {
                try {
                    fragment.save(file);
                } catch (IOException exception) {
                    plugin.getLogger().warning("Could not repair " + resource + ": " + exception.getMessage());
                }
            }
            mergeConfig(config, fragment);
            loadedResources.add(file.toPath().toAbsolutePath().normalize().toString());
        }
        File configFolder = new File(plugin.getDataFolder(), "config/events");
        if (configFolder.isDirectory()) {
            try (var paths = java.nio.file.Files.walk(configFolder.toPath())) {
                paths.filter(java.nio.file.Files::isRegularFile)
                        .filter(path -> path.toString().endsWith(".yml"))
                        .sorted()
                        .filter(path -> !loadedResources.contains(
                                path.toAbsolutePath().normalize().toString()))
                        .forEach(path -> mergeConfig(config,
                                YamlConfiguration.loadConfiguration(path.toFile())));
            } catch (IOException exception) {
                plugin.getLogger().warning("Could not read config/events/: " + exception.getMessage());
            }
        }
        if (migrateLegacySettings()) {
            saveEventConfigFragments();
        }
    }

    private boolean migrateLegacyTextGeneration(String resource, FileConfiguration eventConfig) {
        String prefix = "config/events/random-text/";
        if (!resource.startsWith(prefix)) return false;
        String configId = resource.substring(prefix.length()).replaceFirst("(?i)\\.yml$", "");
        String textPath = "random-text-events." + configId + ".text-generation";
        if (eventConfig.contains(textPath)) return false;

        FileConfiguration chinese = loadLegacyEventQuestFile("zh");
        FileConfiguration english = loadLegacyEventQuestFile("en");
        Map<String, Object> textRules =
                collectLegacyTextGenerationRules(configId, chinese, english);
        if (textRules.isEmpty()) return false;
        eventConfig.set(textPath, textRules);
        plugin.getLogger().info("Migrated legacy text rules for random event '"
                + configId + "' into its event config.");
        return true;
    }

    private FileConfiguration loadLegacyEventQuestFile(String language) {
        File file = new File(plugin.getDataFolder(),
                "lang/tynan/" + language + "/event-quests.yml");
        return YamlConfiguration.loadConfiguration(file);
    }

    static Map<String, Object> collectLegacyTextGenerationRules(String configId,
            ConfigurationSection chineseRoot, ConfigurationSection englishRoot) {
        if (configId == null || chineseRoot == null || englishRoot == null) {
            return Map.of();
        }
        String legacyId = configId.replace('-', '_');
        ConfigurationSection chineseQuest =
                chineseRoot.getConfigurationSection("eventQuests." + legacyId);
        ConfigurationSection englishQuest =
                englishRoot.getConfigurationSection("eventQuests." + legacyId);
        Map<String, Object> textRules = new LinkedHashMap<>();
        Map<String, Object> questRules = mergeLegacyQuestRules(chineseQuest, englishQuest);
        if (!questRules.isEmpty()) {
            textRules.put("quest", questRules);
        }
        if ("weird-villager".equals(configId)) {
            ConfigurationSection chineseFarewell =
                    chineseRoot.getConfigurationSection("eventQuests.weird_villager_farewell");
            ConfigurationSection englishFarewell =
                    englishRoot.getConfigurationSection("eventQuests.weird_villager_farewell");
            List<Map<String, Object>> farewellPhrases = mergeLegacyTextChoices(
                    chineseFarewell, englishFarewell, "phrases");
            if (!farewellPhrases.isEmpty()) {
                textRules.put("phrases", Map.of(
                        "farewell", Map.of("phrases", farewellPhrases)));
            }
        }
        return textRules;
    }

    private static Map<String, Object> mergeLegacyQuestRules(ConfigurationSection chinese,
            ConfigurationSection english) {
        Map<String, Object> rules = new LinkedHashMap<>();
        for (String section : List.of(
                "opening", "problem", "proposal", "risk", "terms", "anomaly")) {
            List<Map<String, Object>> choices =
                    mergeLegacyTextChoices(chinese, english, section);
            if (!choices.isEmpty()) {
                rules.put(section, choices);
            }
        }
        return rules;
    }

    private static List<Map<String, Object>> mergeLegacyTextChoices(ConfigurationSection chinese,
            ConfigurationSection english, String key) {
        List<Map<?, ?>> chineseChoices = chinese == null ? List.of() : chinese.getMapList(key);
        List<Map<?, ?>> englishChoices = english == null ? List.of() : english.getMapList(key);
        List<Map<String, Object>> result = new ArrayList<>();
        int choiceCount = Math.max(chineseChoices.size(), englishChoices.size());
        for (int index = 0; index < choiceCount; index++) {
            Map<?, ?> chineseChoice = index < chineseChoices.size()
                    ? chineseChoices.get(index) : Map.of();
            Map<?, ?> englishChoice = index < englishChoices.size()
                    ? englishChoices.get(index) : Map.of();
            Map<String, Object> choice = new LinkedHashMap<>();
            Object weight = chineseChoice.get("weight");
            if (weight == null) weight = englishChoice.get("weight");
            if (weight != null) choice.put("weight", weight);
            addLocalizedText(choice, "zh", chineseChoice.get("zh"));
            addLocalizedText(choice, "en", englishChoice.get("en"));
            if (choice.containsKey("zh") || choice.containsKey("en")) {
                result.add(choice);
            }
        }
        return result;
    }

    private static void addLocalizedText(Map<String, Object> choice, String language, Object rawText) {
        if (rawText instanceof String text && !text.isBlank()) {
            choice.put(language, text);
        }
    }

    private boolean repairEventDefaults(String resource, FileConfiguration fragment) {
        try (var input = plugin.getResource(resource)) {
            if (input == null) return false;
            FileConfiguration defaults = YamlConfiguration.loadConfiguration(
                    new InputStreamReader(input, StandardCharsets.UTF_8));
            boolean changed = false;
            for (String path : defaults.getKeys(true)) {
                if (!defaults.isConfigurationSection(path) && !fragment.contains(path)) {
                    fragment.set(path, defaults.get(path));
                    changed = true;
                }
            }
            return changed;
        } catch (Exception exception) {
            plugin.getLogger().warning("Could not read defaults from " + resource + ": "
                    + exception.getMessage());
            return false;
        }
    }

    private void mergeConfig(FileConfiguration target, FileConfiguration source) {
        for (String path : source.getKeys(true)) {
            if (!source.isConfigurationSection(path)) {
                target.set(path, source.get(path));
            }
        }
    }

    private void saveEventConfigFragments() {
        try {
            for (String event : config.getKeys(false)) {
                if ("generation".equals(event) || "road-events".equals(event)
                        || "random-text-events".equals(event)
                        || "random-text-weapons".equals(event)
                        || !event.matches(EVENT_ID_PATTERN)) {
                    continue;
                }
                saveEventSection(event, configValue(event));
            }
            saveEventSection("generation", configValue("generation"));
            var randomText = config.getConfigurationSection("random-text-events");
            if (randomText != null) {
                for (String event : randomText.getKeys(false)) {
                    if (!event.matches(EVENT_ID_PATTERN)) continue;
                    saveRandomTextEvent(event, configValue("random-text-events." + event));
                }
            }
        } catch (IOException exception) {
            plugin.getLogger().warning("Could not save migrated event config: " + exception.getMessage());
        }
    }

    private void saveEventSection(String event, Object value) throws IOException {
        if (!event.matches(EVENT_ID_PATTERN)) {
            throw new IOException("Invalid event config ID: " + event);
        }
        File file = new File(plugin.getDataFolder(), "config/events/town-events/" + event + ".yml");
        YamlConfiguration fragment = new YamlConfiguration();
        fragment.set(event, value);
        File parent = file.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("Could not create " + parent.getAbsolutePath());
        }
        fragment.save(file);
    }

    private Object configValue(String path) {
        return copyConfigValue(config.get(path));
    }

    private Object copyConfigValue(Object value) {
        if (value instanceof ConfigurationSection section) {
            Map<String, Object> result = new LinkedHashMap<>();
            for (String key : section.getKeys(false)) {
                result.put(key, copyConfigValue(section.get(key)));
            }
            return result;
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> result = new LinkedHashMap<>();
            map.forEach((key, nested) -> result.put(String.valueOf(key), copyConfigValue(nested)));
            return result;
        }
        if (value instanceof List<?> list) {
            return list.stream().map(this::copyConfigValue).toList();
        }
        return value;
    }

    private void saveRandomTextEvent(String event, Object value) throws IOException {
        File file = new File(plugin.getDataFolder(),
                "config/events/random-text/" + event + ".yml");
        YamlConfiguration fragment = new YamlConfiguration();
        fragment.set("random-text-events." + event, value);
        File parent = file.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("Could not create " + parent.getAbsolutePath());
        }
        fragment.save(file);
    }

    private boolean migrateLegacySettings() {
        boolean changed = false;
        changed |= migrate("raiding.check-interval-ticks", "generation.check-interval-ticks");
        changed |= migrate("raiding.chance-per-check", "generation.chance-per-town-check");
        changed |= migrate("raiding.strength.formula", "generation.strength-formula");
        changed |= migrate("raiding.strength.maximum-points", "generation.maximum-strength-points");
        changed |= migrate("raiding.strength.maximum-mobs-per-raid", "raiding.maximum-mobs-per-raid");
        if ("floor(wealth / 10000)".equals(config.getString("generation.strength-formula"))) {
            config.set("generation.strength-formula", "max(1, floor(wealth / 10000))");
            changed = true;
        }
        if (!config.contains("raiding.minimum-town-wealth")
                && config.contains("raiding.minimum-player-wealth")) {
            config.set("raiding.minimum-town-wealth", config.get("raiding.minimum-player-wealth"));
            changed = true;
        }
        for (String path : List.of(
                "raiding.minimum-town-wealth",
                "nether-invasion.minimum-town-wealth",
                "maddened-animals.minimum-town-wealth")) {
            if (Double.compare(config.getDouble(path, Double.NaN), 10000.0D) == 0) {
                config.set(path, 1200.0D);
                changed = true;
            }
        }
        if (!config.contains("generation.event-weights.raiding")) {
            config.set("generation.event-weights.raiding",
                    config.getBoolean("raiding.enabled", true) ? 1.0D : 0.0D);
            changed = true;
        }
        for (String path : List.of("raiding.check-interval-ticks", "raiding.chance-per-check",
                "raiding.cooldown-minutes", "generation.town-cooldown-minutes",
                "raiding.enabled", "raiding.minimum-player-wealth",
                "raiding.strength.formula", "raiding.strength.maximum-points",
                "raiding.strength.maximum-mobs-per-raid",
                "nether-invasion.spawn.minimum-radius", "nether-invasion.spawn.maximum-radius")) {
            if (config.contains(path)) {
                config.set(path, null);
                changed = true;
            }
        }
        return changed;
    }

    private boolean migrate(String source, String target) {
        if (config.contains(source) && !config.contains(target)) {
            config.set(target, config.get(source));
            return true;
        }
        return false;
    }
}
