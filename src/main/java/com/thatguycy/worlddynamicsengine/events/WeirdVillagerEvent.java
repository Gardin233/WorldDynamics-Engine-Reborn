package com.thatguycy.worlddynamicsengine.events;

import com.palmergames.bukkit.towny.TownyAPI;
import com.palmergames.bukkit.towny.object.WorldCoord;
import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.api.event.RandomEventContext;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Villager;
import org.bukkit.entity.Vindicator;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;

/** 引入一名古怪村民，并为镇长的回应暗中随机决定一种后果。 */
final class WeirdVillagerEvent extends RandomTextEvent implements Listener {
    private static final String CONFIG_PATH = "random-text-events.weird-villager";
    private static final List<Outcome> DECLINE_OUTCOMES = List.of(
            Outcome.LEAVE, Outcome.VINDICATOR, Outcome.VINDICATOR_AND_RAID);
    private static final List<Outcome> ACCEPT_OUTCOMES = List.of(
            Outcome.STAY, Outcome.IRON_TO_GOLD,
            Outcome.DELAYED_VINDICATOR, Outcome.DELAYED_ZOMBIE_SIEGE);

    private final Map<UUID, OfferVillager> offers = new HashMap<>();
    private final Map<UUID, IronConverter> ironConverters = new HashMap<>();
    private final VillagerExchangeLedger exchangeLedger = new VillagerExchangeLedger();
    private final Map<UUID, PendingTrigger> pendingTriggers = new HashMap<>();
    private final Set<UUID> expiredConverterEntities = new HashSet<>();
    private final Random random = new Random();
    private final NamespacedKey converterExpiryKey;
    private final NamespacedKey converterTownKey;
    private final NamespacedKey converterLanguageKey;

    WeirdVillagerEvent(WorldDynamicsEngine plugin) {
        super(plugin, "weird_villager", CONFIG_PATH);
        converterExpiryKey = new NamespacedKey(plugin, "weird_villager_expiry");
        converterTownKey = new NamespacedKey(plugin, "weird_villager_town");
        converterLanguageKey = new NamespacedKey(plugin, "weird_villager_language");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::expireIronConverters, 20L, 20L);
        Bukkit.getScheduler().runTask(plugin, this::restoreLoadedConverters);
    }

    @Override
    protected boolean canOffer(RandomEventContext context) {
        return !WildernessPlots.findBordering(context.town()).isEmpty();
    }

    @Override
    protected boolean prepareOffer(RandomEventContext context, String personName) {
        int attempts = Math.max(1, Math.min(200, config().getInt("spawn.location-attempts", 40)));
        Location location = findSpawnLocation(context, attempts);
        if (location == null) {
            return false;
        }

        Entity entity = location.getWorld().spawnEntity(location, EntityType.VILLAGER);
        if (!(entity instanceof Villager villager)) {
            entity.remove();
            return false;
        }

        villager.setAdult();
        villager.setProfession(Villager.Profession.NITWIT);
        villager.setCustomName(personName);
        villager.setCustomNameVisible(true);
        villager.setPersistent(true);
        EventMobEffects.applyHighlight(villager);
        offers.put(context.eventId(), new OfferVillager(
                villager.getUniqueId(), personName, villager.getLocation().clone(), context));
        return true;
    }

    @Override
    protected String dialogTitle(String personName, RandomEventContext context) {
        return message("title")
                .replace("%name%", personName)
                .replace("%town%", context.townName());
    }

    @Override
    protected String dialogBody(String personName, String generatedText,
                                String rewardSummary, String rewardMoney, String rewardItem,
                                RandomEventContext context) {
        return renderDialogBody(message("body"), personName, context.townName(), generatedText);
    }

    /**
     * 渲染村民事件正文，并兼容遗漏故事占位符的旧版自定义配置。
     *
     * @param template 正文模板
     * @param personName 来访者姓名
     * @param townName 城镇名称
     * @param generatedText 已生成的事件故事
     * @return 含可见事件故事的正文
     */
    static String renderDialogBody(String template, String personName,
            String townName, String generatedText) {
        if (template == null) template = "";
        String story = generatedText == null ? "" : generatedText;
        String body = template
                .replace("%name%", personName)
                .replace("%town%", townName)
                .replace("%story%", story);
        if (!template.contains("%story%") && !story.isBlank()) {
            body += "\n\n§f" + story;
        }
        return body;
    }

    @Override
    protected boolean onAccepted(RandomEventContext context) {
        return onAccepted(context, context.target());
    }

    @Override
    protected boolean onAccepted(RandomEventContext context, Player actor) {
        OfferVillager offer = offers.get(context.eventId());
        Villager villager = offer == null ? null : getVillager(offer);
        if (offer == null || villager == null) {
            return false;
        }

        Outcome outcome = rollOutcome(ACCEPT_OUTCOMES, "accept");
        offer.resolved = true;
        switch (outcome) {
            case STAY -> {
                return true;
            }
            case IRON_TO_GOLD -> {
                return activateIronConverter(villager, offer);
            }
            case DELAYED_VINDICATOR -> {
                scheduleTrigger(offer, Outcome.DELAYED_VINDICATOR);
                return true;
            }
            case DELAYED_ZOMBIE_SIEGE -> {
                scheduleTrigger(offer, Outcome.DELAYED_ZOMBIE_SIEGE);
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    @Override
    protected void onDeclined(RandomEventContext context) {
        OfferVillager offer = offers.get(context.eventId());
        if (offer == null) {
            return;
        }
        offer.resolved = true;
        Outcome outcome = rollOutcome(DECLINE_OUTCOMES, "decline");
        switch (outcome) {
            case LEAVE -> removeVillager(offer.villagerId());
            case VINDICATOR -> replaceWithVindicator(offer, context.target());
            case VINDICATOR_AND_RAID -> {
                replaceWithVindicator(offer, context.target());
                plugin.getEventManager().executeForcedEvent("raiding", context);
            }
            default -> {
                // 拒绝时只会从三种拒绝结果中随机选择一种。
            }
        }
    }

    @Override
    protected void onFinished(RandomEventContext context, boolean successful) {
        OfferVillager offer = offers.remove(context.eventId());
        if (offer != null && !offer.resolved) {
            removeVillager(offer.villagerId());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onVillagerInteract(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND
                || !(event.getRightClicked() instanceof Villager villager)) {
            return;
        }
        UUID villagerId = villager.getUniqueId();
        IronConverter converter = ironConverters.get(villagerId);
        if (converter == null) {
            return;
        }
        event.setCancelled(true);
        if (converter.deadline().isExpired(converter.world().getFullTime())) {
            expireIronConverter(villagerId, converter);
            return;
        }
        Player player = event.getPlayer();
        var town = TownyAPI.getInstance().getTown(player);
        if (town == null || !town.getName().equals(converter.townName())) {
            player.sendMessage(plugin.getLocaleMessage(
                    player.getLocale(), "weird_villager_exchange_town_only"));
            return;
        }

        UUID residentId = player.getUniqueId();
        NamespacedKey exchangeUseKey = exchangeUseKey(residentId);
        PersistentDataContainer villagerData = villager.getPersistentDataContainer();
        if (exchangeLedger.hasUsed(villagerId, residentId)
                || villagerData.has(exchangeUseKey, PersistentDataType.BYTE)) {
            player.sendMessage(plugin.getLocaleMessage(
                    player.getLocale(), "weird_villager_exchange_already_used"));
            return;
        }
        if (convertIron(player)) {
            exchangeLedger.recordUse(villagerId, residentId);
            villagerData.set(exchangeUseKey, PersistentDataType.BYTE, (byte) 1);
        }
    }

    @EventHandler
    public void onConverterChunkLoad(ChunkLoadEvent event) {
        for (Entity entity : event.getChunk().getEntities()) {
            if (entity instanceof Villager villager) {
                restoreIronConverter(villager);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onVillagerAttacked(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Villager villager)
                || !pendingTriggers.containsKey(villager.getUniqueId())) {
            return;
        }
        Player attacker = playerDamager(event.getDamager());
        if (attacker == null) {
            return;
        }
        event.setCancelled(true);
        activateTrigger(villager.getUniqueId(), attacker);
    }

    @EventHandler
    public void onTrackedVillagerDeath(EntityDeathEvent event) {
        UUID villagerId = event.getEntity().getUniqueId();
        ironConverters.remove(villagerId);
        exchangeLedger.forgetVillager(villagerId);
        PendingTrigger pending = pendingTriggers.remove(villagerId);
        if (pending != null && pending.task != null) {
            pending.task.cancel();
        }
    }

    private boolean convertIron(Player player) {
        var inventory = player.getInventory();
        ItemStack[] storage = inventory.getStorageContents();
        int ironCount = 0;
        for (ItemStack item : storage) {
            if (item != null && item.getType() == Material.IRON_INGOT) {
                ironCount += item.getAmount();
            }
        }

        int ironPerGold = Math.max(1, Math.min(64, config().getInt("iron-to-gold.iron-per-gold", 1)));
        int goldCount = ironCount / ironPerGold;
        if (goldCount <= 0) {
            player.sendMessage(plugin.getLocaleMessage(player.getLocale(), "weird_villager_iron_unavailable"));
            return false;
        }

        int ironToRemove = goldCount * ironPerGold;
        for (int slot = 0; slot < storage.length && ironToRemove > 0; slot++) {
            ItemStack item = inventory.getItem(slot);
            if (item == null || item.getType() != Material.IRON_INGOT) {
                continue;
            }
            int removed = Math.min(ironToRemove, item.getAmount());
            int remaining = item.getAmount() - removed;
            ItemStack remainder = item.clone();
            remainder.setAmount(remaining);
            inventory.setItem(slot, remaining == 0 ? null : remainder);
            ironToRemove -= removed;
        }

        int convertedIron = goldCount * ironPerGold;
        int goldRemaining = goldCount;
        while (goldRemaining > 0) {
            int stackSize = Math.min(Material.GOLD_INGOT.getMaxStackSize(), goldRemaining);
            Map<Integer, ItemStack> overflow = inventory.addItem(
                    new ItemStack(Material.GOLD_INGOT, stackSize));
            overflow.values().forEach(item ->
                    player.getWorld().dropItemNaturally(player.getLocation(), item));
            goldRemaining -= stackSize;
        }
        player.sendMessage(plugin.formatLocaleMessage(
                player.getLocale(), "weird_villager_iron_converted", convertedIron, goldCount));
        return true;
    }

    private boolean activateIronConverter(Villager villager, OfferVillager offer) {
        World world = offer.context().town().getWorld();
        if (world == null) {
            return false;
        }
        int lifetimeDays = Math.max(1, Math.min(3650,
                config().getInt("iron-to-gold.lifetime-minecraft-days", 5)));
        RandomTextTaskDeadline deadline = RandomTextTaskDeadline.start(
                RandomTextTaskDeadline.Clock.RS, "days", lifetimeDays, world.getFullTime());
        String language = offer.context().target().getLocale()
                .toLowerCase(Locale.ROOT).startsWith("en") ? "en" : "zh";
        IronConverter converter = new IronConverter(
                offer.context().townName(), offer.name(), villager.getLocation().clone(),
                world, language, deadline);
        PersistentDataContainer data = villager.getPersistentDataContainer();
        data.set(converterExpiryKey, PersistentDataType.LONG, deadline.expiresAt());
        data.set(converterTownKey, PersistentDataType.STRING, converter.townName());
        data.set(converterLanguageKey, PersistentDataType.STRING, language);
        ironConverters.put(offer.villagerId(), converter);
        return true;
    }

    private void restoreLoadedConverters() {
        for (World world : plugin.getServer().getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (entity instanceof Villager villager) {
                    restoreIronConverter(villager);
                }
            }
        }
    }

    private void restoreIronConverter(Villager villager) {
        PersistentDataContainer data = villager.getPersistentDataContainer();
        Long expiresAt = data.get(converterExpiryKey, PersistentDataType.LONG);
        String townName = data.get(converterTownKey, PersistentDataType.STRING);
        if (expiresAt == null || townName == null || townName.isBlank()) {
            return;
        }
        UUID villagerId = villager.getUniqueId();
        String name = villager.getCustomName() == null ? villager.getName() : villager.getCustomName();
        String language = data.get(converterLanguageKey, PersistentDataType.STRING);
        if (!"en".equalsIgnoreCase(language)) {
            language = "zh";
        }
        IronConverter restored = new IronConverter(
                townName, name, villager.getLocation().clone(), villager.getWorld(), language,
                new RandomTextTaskDeadline(RandomTextTaskDeadline.Clock.RS, expiresAt));
        IronConverter converter = ironConverters.putIfAbsent(villagerId, restored);
        if (converter == null) {
            converter = restored;
        }
        if (converter.deadline().isExpired(converter.world().getFullTime())) {
            expireIronConverter(villagerId, converter);
        }
    }

    private void expireIronConverters() {
        if (ironConverters.isEmpty()) {
            return;
        }
        for (Map.Entry<UUID, IronConverter> entry : new ArrayList<>(ironConverters.entrySet())) {
            IronConverter converter = entry.getValue();
            if (converter.deadline().isExpired(converter.world().getFullTime())) {
                expireIronConverter(entry.getKey(), converter);
            }
        }
    }

    private void expireIronConverter(UUID villagerId, IronConverter converter) {
        if (!ironConverters.remove(villagerId, converter)) {
            return;
        }
        exchangeLedger.forgetVillager(villagerId);
        boolean alreadyAnnounced = expiredConverterEntities.remove(villagerId);
        Villager villager = findConverterVillager(villagerId, converter);
        if (villager != null && villager.isValid()) {
            villager.remove();
        } else {
            expiredConverterEntities.add(villagerId);
        }
        if (!alreadyAnnounced) {
            sendFarewell(converter);
        }
    }

    private Villager findConverterVillager(UUID villagerId, IronConverter converter) {
        Entity entity = Bukkit.getEntity(villagerId);
        if (entity instanceof Villager villager && villager.isValid()) {
            return villager;
        }
        Location location = converter.location();
        if (location.getWorld() != null) {
            location.getWorld().getChunkAt(location);
            entity = Bukkit.getEntity(villagerId);
            if (entity instanceof Villager villager && villager.isValid()) {
                return villager;
            }
        }
        return null;
    }

    private void sendFarewell(IronConverter converter) {
        String farewell = plugin.getTynanTextCompositionManager()
                .generateRandomEventPhrase(converter.language(), "farewell", Map.of(
                        "PERSON", converter.name(),
                        "TOWN", converter.townName()), random.nextLong(),
                        config().getConfigurationSection(
                                CONFIG_PATH + ".text-generation.phrases.farewell"))
                .text();
        plugin.getEventManager().sendTownMessage(converter.townName(), farewell);
    }

    private Outcome rollOutcome(List<Outcome> choices, String branch) {
        double maximumWeight = choices.stream()
                .mapToDouble(outcome -> config().getDouble(
                        "outcomes." + branch + "." + outcome.configKey(), 1.0D))
                .filter(weight -> Double.isFinite(weight) && weight > 0.0D)
                .max().orElse(0.0D);
        if (maximumWeight <= 0.0D) {
            return choices.get(random.nextInt(choices.size()));
        }

        double totalWeight = 0.0D;
        for (Outcome outcome : choices) {
            double weight = config().getDouble(
                    "outcomes." + branch + "." + outcome.configKey(), 1.0D);
            if (Double.isFinite(weight) && weight > 0.0D) {
                totalWeight += weight / maximumWeight;
            }
        }
        double selection = random.nextDouble() * totalWeight;
        for (Outcome outcome : choices) {
            double weight = config().getDouble(
                    "outcomes." + branch + "." + outcome.configKey(), 1.0D);
            if (!Double.isFinite(weight) || weight <= 0.0D) {
                continue;
            }
            selection -= weight / maximumWeight;
            if (selection < 0.0D) {
                return outcome;
            }
        }
        return choices.getLast();
    }

    private void scheduleTrigger(OfferVillager offer, Outcome outcome) {
        long delaySeconds = Math.max(1L, Math.min(86_400L,
                config().getLong("transformation-delay-seconds", 300L)));
        PendingTrigger pending = new PendingTrigger(outcome, offer);
        pendingTriggers.put(offer.villagerId(), pending);
        pending.task = Bukkit.getScheduler().runTaskLater(plugin,
                () -> activateTrigger(offer.villagerId(), null), delaySeconds * 20L);
    }

    private void activateTrigger(UUID villagerId, Player attacker) {
        PendingTrigger pending = pendingTriggers.remove(villagerId);
        if (pending == null) {
            return;
        }
        if (pending.task != null) {
            pending.task.cancel();
        }
        ironConverters.remove(villagerId);

        RandomEventContext currentContext = plugin.getEventManager()
                .refreshTownContext(pending.offer.context());
        if (currentContext == null) {
            currentContext = pending.offer.context();
        }
        if (pending.outcome == Outcome.DELAYED_VINDICATOR) {
            replaceWithVindicator(pending.offer, attacker);
        } else if (pending.outcome == Outcome.DELAYED_ZOMBIE_SIEGE) {
            plugin.getEventManager().executeForcedEvent("zombie_siege", currentContext);
        }
    }

    private boolean replaceWithVindicator(OfferVillager offer, Player target) {
        Villager villager = getVillager(offer);
        Location location = villager == null
                ? offer.spawnLocation().clone() : villager.getLocation().clone();
        Entity entity = location.getWorld().spawnEntity(location, EntityType.VINDICATOR);
        if (!(entity instanceof Vindicator vindicator)) {
            entity.remove();
            return false;
        }
        vindicator.setCustomName(offer.name());
        vindicator.setCustomNameVisible(true);
        vindicator.setPersistent(true);
        EventMobEffects.applyHighlight(vindicator);
        if (target != null && target.isOnline()) {
            vindicator.setTarget(target);
        }
        if (villager != null) {
            villager.remove();
        }
        ironConverters.remove(offer.villagerId());
        exchangeLedger.forgetVillager(offer.villagerId());
        return true;
    }

    private Villager getVillager(OfferVillager offer) {
        Entity entity = Bukkit.getEntity(offer.villagerId());
        if (entity instanceof Villager villager && villager.isValid()) {
            return villager;
        }

        Location location = offer.spawnLocation();
        if (location.getWorld() != null) {
            location.getWorld().getChunkAt(location);
            entity = Bukkit.getEntity(offer.villagerId());
            if (entity instanceof Villager villager && villager.isValid()) {
                return villager;
            }
        }
        return null;
    }

    private void removeVillager(UUID villagerId) {
        Entity entity = Bukkit.getEntity(villagerId);
        if (entity != null && entity.isValid()) {
            entity.remove();
        }
        ironConverters.remove(villagerId);
        exchangeLedger.forgetVillager(villagerId);
        PendingTrigger pending = pendingTriggers.remove(villagerId);
        if (pending != null && pending.task != null) {
            pending.task.cancel();
        }
    }

    private Location findSpawnLocation(RandomEventContext context, int attempts) {
        List<WorldCoord> plots = new ArrayList<>(WildernessPlots.findBordering(context.town()));
        for (int attempt = 0; attempt < attempts && !plots.isEmpty(); attempt++) {
            int index = random.nextInt(plots.size());
            var plot = plots.remove(index);
            Location location = WildernessPlots.randomSafeLocation(plot, random);
            if (location != null && TownyWilderness.isUnclaimed(location)) {
                return location;
            }
        }
        return null;
    }

    private Player playerDamager(Entity damager) {
        if (damager instanceof Player player) {
            return player;
        }
        if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Player player) {
            return player;
        }
        return null;
    }

    private NamespacedKey exchangeUseKey(UUID residentId) {
        return new NamespacedKey(plugin, "weird_villager_exchange_" + residentId);
    }

    private String message(String key) {
        return config().getString("messages." + key, "");
    }

    private org.bukkit.configuration.file.FileConfiguration config() {
        return plugin.getEventManager().getConfig();
    }

    /**
     * 定义古怪村民交易产生的兑换和后果类型。
     */
    private enum Outcome {
        LEAVE("leave"),
        VINDICATOR("vindicator"),
        VINDICATOR_AND_RAID("vindicator-and-raid"),
        STAY("stay"),
        IRON_TO_GOLD("iron-to-gold"),
        DELAYED_VINDICATOR("delayed-vindicator"),
        DELAYED_ZOMBIE_SIEGE("delayed-zombie-siege");

        private final String configKey;

        Outcome(String configKey) {
            this.configKey = configKey;
        }

        String configKey() {
            return configKey;
        }
    }

    /**
     * 处理古怪村民的铁锭兑换及每位居民的使用限制。
     */
    private record IronConverter(
            String townName, String name, Location location, World world, String language,
            RandomTextTaskDeadline deadline) {
    }

    /**
     * 保存提供交易选项的村民及其交易状态。
     */
    private static final class OfferVillager {
        private final UUID villagerId;
        private final String name;
        private final Location spawnLocation;
        private final RandomEventContext context;
        private boolean resolved;

        private OfferVillager(UUID villagerId, String name, Location spawnLocation,
                              RandomEventContext context) {
            this.villagerId = villagerId;
            this.name = name;
            this.spawnLocation = spawnLocation;
            this.context = context;
        }

        UUID villagerId() {
            return villagerId;
        }

        String name() {
            return name;
        }

        Location spawnLocation() {
            return spawnLocation;
        }

        RandomEventContext context() {
            return context;
        }
    }

    /**
     * 暂存待执行的交易结果，供实体事件回调完成处理。
     */
    private static final class PendingTrigger {
        private final Outcome outcome;
        private final OfferVillager offer;
        private BukkitTask task;

        private PendingTrigger(Outcome outcome, OfferVillager offer) {
            this.outcome = outcome;
            this.offer = offer;
        }
    }
}
