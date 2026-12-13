package com.thatguycy.worlddynamicsengine.manager.ideology.mood;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.api.ideology.PlayerMoodEvent;
import com.thatguycy.worlddynamicsengine.model.WDEresident;
import com.thatguycy.worlddynamicsengine.model.WDEreligion;
import com.thatguycy.worlddynamicsengine.util.WeightedSelector;
import com.palmergames.bukkit.towny.TownyAPI;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Consumable;
import io.papermc.paper.datacomponent.item.FoodProperties;
import io.papermc.paper.datacomponent.item.UseRemainder;
import io.papermc.paper.datacomponent.item.consumable.ConsumeEffect;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Snowball;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.ThrownPotion;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.TNTPrimeEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerShearEntityEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.event.player.PlayerToggleSprintEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import com.thatguycy.worlddynamicsengine.manager.ideology.religion.ReligionManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.governance.IdeologyChurchManager;

/** 应用并恢复按严重程度划分的限时精神崩溃效果。 */
public final class MentalCollapseManager implements Listener {
    private static final String MANUAL_COLLAPSE_FLAG = "wde:manual_collapse";
    private static final String NONHUMANIZATION_DOCTRINE_ID = "gardin233:wder/nonhumanization";
    private static final Set<Material> HAZARDOUS_WANDER_BLOCKS = Set.of(
            Material.CACTUS, Material.CAMPFIRE, Material.SOUL_CAMPFIRE, Material.FIRE,
            Material.SOUL_FIRE, Material.MAGMA_BLOCK, Material.SWEET_BERRY_BUSH,
            Material.POWDER_SNOW, Material.LAVA);
    private static final Set<Material> FIRE_BLOCKS = Set.of(
            Material.FIRE, Material.SOUL_FIRE, Material.CAMPFIRE, Material.SOUL_CAMPFIRE);
    private static final List<String> DEFAULT_COLD_INDIFFERENCE_COMMAND_BLACKLIST = List.of(
            "msg", "message", "tell", "w", "whisper", "m", "pm", "dm", "reply", "r");

    /** 定义精神崩溃效果的严重程度等级。 */
    public enum Severity { MILD, MODERATE, SEVERE, ANY }

    /** 描述管理员手动触发崩溃的结果，供命令层显示具体失败原因。 */
    public enum ManualCollapseResult {
        STARTED,
        CULTURE_DISABLED,
        PLAYER_OFFLINE,
        RESIDENT_NOT_FOUND,
        UNKNOWN_EFFECT,
        EFFECT_DISABLED,
        ALREADY_ACTIVE,
        NO_ELIGIBLE_FOOD,
        DEHUMANIZATION_REQUIRED,
        START_FAILED
    }

    /** 定义可触发的崩溃效果、配置键及其适用严重程度。 */
    private enum CollapseEffect {
        SAD_WANDER("sad_wander", "sadWander", Severity.MILD),
        DARK_VISION("dark_vision", "darkVision", Severity.MODERATE),
        NO_LIGHT_LONGING("no_light_longing", "noLightLonging", Severity.ANY),
        NONHUMAN_FEAR("nonhuman_fear", "nonhumanFear", Severity.ANY),
        NERVOUS_VOMITING("nervous_vomiting", "nervousVomiting", Severity.ANY),
        CRAZY_TALK("crazy_talk", "crazyTalk", Severity.MODERATE),
        CONFESSION("confession", "confession", Severity.MODERATE),
        INSULTING_PLEASURE("insulting_pleasure", "insultingPleasure", Severity.MODERATE),
        COLD_INDIFFERENCE("cold_indifference", "coldIndifference", Severity.MODERATE),
        SELF_DOUBT("self_doubt", "selfDoubt", Severity.ANY),
        HUMMING_WHISPERS("humming_whispers", "hummingWhispers", Severity.ANY),
        PHOTOPHOBIA("photophobia", "photophobia", Severity.ANY),
        ARSON("arson", "arson", Severity.SEVERE),
        HUMANITY_COLLAPSE("humanity_collapse", "humanityCollapse", Severity.SEVERE),
        CATATONIC_STUPOR("catatonic_stupor", "catatonicStupor", Severity.SEVERE),
        FAITH_CRISIS("faith_crisis", "faithCrisis", Severity.SEVERE),
        SELF_HARM("self_harm", "selfHarm", Severity.SEVERE),
        WILD_OUTBURST("wild_outburst", "wildOutburst", Severity.SEVERE),
        OVEREATING("overeating", "overeating", Severity.ANY);

        private final String id;
        private final String configKey;
        private final Severity severity;

        CollapseEffect(String id, String configKey, Severity severity) {
            this.id = id;
            this.configKey = configKey;
            this.severity = severity;
        }

        static CollapseEffect fromId(String id) {
            if (id == null) return null;
            for (CollapseEffect effect : values()) {
                if (effect.id.equalsIgnoreCase(id.trim())) return effect;
            }
            return null;
        }
    }

    private final WorldDynamicsEngine plugin;
    private final Map<UUID, CollapseEffect> active = new ConcurrentHashMap<>();
    private final Map<UUID, List<BukkitTask>> tasks = new HashMap<>();
    private final Map<UUID, WanderState> wanderStates = new HashMap<>();
    private final Map<UUID, WeaknessSnapshot> previousSelfDoubtWeakness = new HashMap<>();
    private final Map<UUID, LightDebuffSnapshot> previousLightLongingEffects = new HashMap<>();
    private final Map<UUID, NauseaSnapshot> previousNervousVomitingEffects = new HashMap<>();
    private final Map<UUID, Block> arsonTntTargets = new HashMap<>();
    private final Map<UUID, Long> nextArsonTntSearchAt = new HashMap<>();
    private final Map<UUID, Long> nextArsonFireAt = new HashMap<>();
    private final Map<UUID, Float> previousWalkSpeeds = new HashMap<>();
    private final Map<UUID, ScriptedCrazyTalk> scriptedCrazyTalk = new ConcurrentHashMap<>();
    private final Map<UUID, Long> nextBingeEatAt = new HashMap<>();
    private BukkitTask operatorExemptionTask;

    /**
     * 表示玩家精神崩溃期间需要执行的预设对话。
     */
    private record ScriptedCrazyTalk(String message, long expiresAt) {}
    private record WeaknessSnapshot(PotionEffect effect) {}
    private record LightDebuffSnapshot(
            PotionEffect weakness, PotionEffect miningFatigue, long capturedAtMillis) {}
    private record NauseaSnapshot(PotionEffect effect, long capturedAtMillis) {}

    /** 保存单名玩家当前游荡目标、移动方向和重试间隔。 */
    private static final class WanderState {
        private Location target;
        private Vector heading = new Vector();
        private int retryTicks;
    }

    /**
     * 表示游荡任务中的单个移动步骤。
     */
    private enum WanderStep { BLOCKED, WALK, JUMP }

    public MentalCollapseManager(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
    }

    public void initializeOnlinePlayers() {
        if (operatorExemptionTask == null) {
            operatorExemptionTask = Bukkit.getScheduler().runTaskTimer(
                    plugin, this::enforceOperatorExemption, 20L, 20L);
        }
        for (Player player : Bukkit.getOnlinePlayers()) resumeCollapse(player);
    }

    /** 取消运行中的任务，但保留各居民已持久化的崩溃状态。 */
    public void stopTasks() {
        if (operatorExemptionTask != null) {
            operatorExemptionTask.cancel();
            operatorExemptionTask = null;
        }
        for (UUID uuid : new HashSet<>(tasks.keySet())) cancelRuntimeTasks(uuid);
        for (UUID uuid : new HashSet<>(active.keySet())) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && active.get(uuid) == CollapseEffect.OVEREATING) {
                player.clearActiveItem();
            }
            if (player != null && active.get(uuid) == CollapseEffect.PHOTOPHOBIA) {
                player.setFireTicks(0);
            }
        }
        for (UUID uuid : new HashSet<>(previousWalkSpeeds.keySet())) {
            restoreWanderMovement(uuid, Bukkit.getPlayer(uuid));
        }
        active.clear();
        wanderStates.clear();
        arsonTntTargets.clear();
        nextArsonTntSearchAt.clear();
        nextArsonFireAt.clear();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onMood(PlayerMoodEvent event) {
        if (event.getOutcome() != PlayerMoodEvent.Outcome.COLLAPSE || !plugin.religionEnabled) return;
        Player player = event.getPlayer();
        if (player == null || !player.isOnline()
                || plugin.getMoodManager().isMoodExempt(player)
                || hasActiveCollapse(player.getUniqueId())) return;

        CollapseEffect effect = chooseEffect(event);
        if (effect != null) beginCollapse(player, effect, true, false);
    }

    /** 直接启动已选择的崩溃效果，也适用于免受自动心情检查影响的管理员。 */
    public boolean triggerManualCollapse(Player player, String effectId) {
        return triggerManualCollapseDetailed(player, effectId) == ManualCollapseResult.STARTED;
    }

    /** 手动触发崩溃并返回可用于管理员反馈的具体结果。 */
    public ManualCollapseResult triggerManualCollapseDetailed(Player player, String effectId) {
        if (!plugin.religionEnabled) return ManualCollapseResult.CULTURE_DISABLED;
        if (player == null || !player.isOnline()) return ManualCollapseResult.PLAYER_OFFLINE;
        WDEresident resident = plugin.getResidentManager().getResident(player.getUniqueId());
        if (resident == null) return ManualCollapseResult.RESIDENT_NOT_FOUND;
        CollapseEffect effect = CollapseEffect.fromId(effectId);
        if (effect == null) return ManualCollapseResult.UNKNOWN_EFFECT;
        if (!isEnabled(effect)) return ManualCollapseResult.EFFECT_DISABLED;
        if (hasActiveCollapse(player.getUniqueId())
                || resident.hasActiveCollapse(System.currentTimeMillis())) {
            return ManualCollapseResult.ALREADY_ACTIVE;
        }
        if (effect == CollapseEffect.OVEREATING && !hasBingeFood(player)) {
            return ManualCollapseResult.NO_ELIGIBLE_FOOD;
        }
        if (effect == CollapseEffect.HUMMING_WHISPERS && !resident.isDehumanized()) {
            return ManualCollapseResult.DEHUMANIZATION_REQUIRED;
        }
        beginCollapse(player, effect, true, true);
        return isActive(player.getUniqueId(), effect)
                ? ManualCollapseResult.STARTED : ManualCollapseResult.START_FAILED;
    }

    /** 取消玩家当前的崩溃状态，但不发放奖励或执行结束效果。 */
    public boolean cancelCollapse(Player player) {
        if (player == null) return false;
        UUID uuid = player.getUniqueId();
        WDEresident resident = plugin.getResidentManager().getResident(uuid);
        CollapseEffect effect = active.get(uuid);
        if (resident != null && !resident.getActiveCollapseId().isBlank()) {
            effect = CollapseEffect.fromId(resident.getActiveCollapseId());
        }
        boolean hadState = effect != null || resident != null
                && (!resident.getActiveCollapseId().isBlank() || resident.hasFlag(MANUAL_COLLAPSE_FLAG));
        if (!hadState) return false;

        cancelRuntimeTasks(uuid);
        active.remove(uuid);
        if (effect == CollapseEffect.OVEREATING) player.clearActiveItem();
        if (effect == CollapseEffect.PHOTOPHOBIA) player.setFireTicks(0);
        if (effect == CollapseEffect.SELF_DOUBT) clearSelfDoubtWeakness(uuid, player);
        if (effect == CollapseEffect.NO_LIGHT_LONGING) clearLightLongingDebuffs(uuid, player);
        if (effect == CollapseEffect.NERVOUS_VOMITING) clearNervousVomiting(uuid, player);
        if (hasBlindnessEffect(effect)) player.removePotionEffect(PotionEffectType.BLINDNESS);
        if (resident != null) {
            resident.clearActiveCollapse();
            resident.removeFlag(MANUAL_COLLAPSE_FLAG);
            plugin.getResidentManager().saveResident(resident);
        }
        return true;
    }

    public List<String> getEnabledManualEffectIds() {
        List<String> ids = new ArrayList<>();
        for (CollapseEffect effect : CollapseEffect.values()) {
            if (isEnabled(effect)) ids.add(effect.id);
        }
        return List.copyOf(ids);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            clearLightLongingDebuffs(event.getPlayer().getUniqueId(), event.getPlayer());
            resumeCollapse(event.getPlayer());
        });
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            clearLightLongingDebuffs(event.getPlayer().getUniqueId(), event.getPlayer());
            resumeCollapse(event.getPlayer());
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerDeath(PlayerDeathEvent event) {
        cancelCollapse(event.getEntity());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        scriptedCrazyTalk.remove(uuid);
        if (active.get(uuid) == CollapseEffect.OVEREATING) event.getPlayer().clearActiveItem();
        if (active.get(uuid) == CollapseEffect.PHOTOPHOBIA) event.getPlayer().setFireTicks(0);
        if (active.get(uuid) == CollapseEffect.NO_LIGHT_LONGING) {
            clearLightLongingDebuffs(uuid, event.getPlayer());
        }
        clearArsonState(uuid);
        restoreWanderMovement(uuid, event.getPlayer());
        cancelRuntimeTasks(uuid);
        active.remove(uuid);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onMove(PlayerMoveEvent event) {
        if (event.getTo() == null) return;
        CollapseEffect effect = active.get(event.getPlayer().getUniqueId());
        if (effect == CollapseEffect.HUMMING_WHISPERS) {
            if (event instanceof PlayerTeleportEvent) {
                event.setCancelled(true);
                return;
            }
            Location from = event.getFrom();
            Location to = event.getTo();
            if (from.getX() != to.getX() || from.getY() != to.getY() || from.getZ() != to.getZ()) {
                event.setTo(new Location(from.getWorld(), from.getX(), from.getY(), from.getZ(),
                        to.getYaw(), to.getPitch()));
            }
            event.getPlayer().setVelocity(new Vector(0, 0, 0));
            return;
        }
        if (event instanceof PlayerTeleportEvent) return;
        if (effect == CollapseEffect.CATATONIC_STUPOR) {
            if (hasPositionChanged(event)) event.setTo(event.getFrom());
            return;
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        CollapseEffect effect = active.get(event.getPlayer().getUniqueId());
        if (effect == CollapseEffect.COLD_INDIFFERENCE) {
            if (isCommandBlacklisted(event.getMessage(), getColdIndifferenceCommandBlacklist())) {
                event.setCancelled(true);
            }
            return;
        }
        if (effect == CollapseEffect.SAD_WANDER || effect == CollapseEffect.CATATONIC_STUPOR
                || effect == CollapseEffect.WILD_OUTBURST || effect == CollapseEffect.OVEREATING) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();
        if (isCatatonic(player)) {
            event.setCancelled(true);
            return;
        }
        UUID uuid = player.getUniqueId();
        if (consumeScriptedCrazyTalk(uuid, event.getMessage())) return;
        if (isActive(uuid, CollapseEffect.CRAZY_TALK)
                || isActive(uuid, CollapseEffect.CONFESSION)
                || isActive(uuid, CollapseEffect.COLD_INDIFFERENCE)) {
            event.setCancelled(true);
        }
    }

    static boolean isCommandBlacklisted(String command, List<String> blacklist) {
        String commandLabel = normalizeCommandLabel(command);
        if (commandLabel.isEmpty() || blacklist == null || blacklist.isEmpty()) return false;
        String commandAlias = commandLabel.substring(commandLabel.lastIndexOf(':') + 1);
        for (String entry : blacklist) {
            String blockedLabel = normalizeCommandLabel(entry);
            if (blockedLabel.isEmpty()) continue;
            String blockedAlias = blockedLabel.substring(blockedLabel.lastIndexOf(':') + 1);
            if (commandLabel.equals(blockedLabel) || commandAlias.equals(blockedAlias)) return true;
        }
        return false;
    }

    private static String normalizeCommandLabel(String command) {
        if (command == null) return "";
        String normalized = command.trim();
        while (normalized.startsWith("/")) normalized = normalized.substring(1).trim();
        String[] parts = normalized.split("\\s+", 2);
        return parts[0].toLowerCase(java.util.Locale.ROOT);
    }

    private List<String> getColdIndifferenceCommandBlacklist() {
        var config = plugin.getIdeologyConfig();
        String path = "mood.collapse.effects.coldIndifference.commandBlacklist";
        return config == null || !config.contains(path)
                ? DEFAULT_COLD_INDIFFERENCE_COMMAND_BLACKLIST
                : config.getStringList(path);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        if (isInventoryLocked(event.getPlayer())
                || isActive(event.getPlayer().getUniqueId(), CollapseEffect.ARSON)
                && isFireBlock(event.getClickedBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (isInventoryLocked(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onArmorStand(PlayerArmorStandManipulateEvent event) {
        if (isInventoryLocked(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onShear(PlayerShearEntityEvent event) {
        if (isInventoryLocked(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlockBreak(BlockBreakEvent event) {
        if (isCatatonic(event.getPlayer())
                || isActive(event.getPlayer().getUniqueId(), CollapseEffect.ARSON)
                && isFireBlock(event.getBlock())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBlockPlace(BlockPlaceEvent event) {
        if (isInventoryLocked(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrop(PlayerDropItemEvent event) {
        if (isCatatonic(event.getPlayer()) || isActive(event.getPlayer().getUniqueId(), CollapseEffect.OVEREATING)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player && isInventoryLocked(player)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player && isInventoryLocked(player)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getWhoClicked() instanceof Player player && isInventoryLocked(player)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (event.getPlayer() instanceof Player player && isInventoryLocked(player)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onConsume(PlayerItemConsumeEvent event) {
        if (isActive(event.getPlayer().getUniqueId(), CollapseEffect.SELF_DOUBT)
                && isMilkBucket(event.getItem())) {
            event.setCancelled(true);
            return;
        }
        if (isActive(event.getPlayer().getUniqueId(), CollapseEffect.OVEREATING)) {
            boolean internalFoodUse = event.getHand() == EquipmentSlot.HAND
                    && isBingeFood(event.getItem())
                    && event.getItem().isSimilar(event.getPlayer().getInventory().getItemInMainHand());
            if (!internalFoodUse) event.setCancelled(true);
            return;
        }
        if (isInventoryLocked(event.getPlayer())) event.setCancelled(true);
    }

    static boolean isMilkBucket(ItemStack item) {
        return item != null && item.getType() == Material.MILK_BUCKET;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onFoodLevelChange(FoodLevelChangeEvent event) {
        if (event.getEntity() instanceof Player player
                && isActive(player.getUniqueId(), CollapseEffect.OVEREATING)) {
            event.setFoodLevel(10);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSwapHands(PlayerSwapHandItemsEvent event) {
        if (isInventoryLocked(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onItemHeld(PlayerItemHeldEvent event) {
        if (isInventoryLocked(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onToggleSprint(PlayerToggleSprintEvent event) {
        if (isMovementLocked(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onToggleSneak(PlayerToggleSneakEvent event) {
        if (isMovementLocked(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onToggleFlight(PlayerToggleFlightEvent event) {
        if (isMovementLocked(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBucketEmpty(PlayerBucketEmptyEvent event) {
        if (isInventoryLocked(event.getPlayer())
                || isActive(event.getPlayer().getUniqueId(), CollapseEffect.ARSON)
                && event.getBucket() == Material.WATER_BUCKET) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBucketFill(PlayerBucketFillEvent event) {
        if (isInventoryLocked(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onFish(PlayerFishEvent event) {
        if (isCatatonic(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDamageByPlayer(EntityDamageByEntityEvent event) {
        Entity damager = event.getDamager();
        if (damager instanceof Player player && isCatatonic(player)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onNonhumanFearDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)
                || !isActive(victim.getUniqueId(), CollapseEffect.NONHUMAN_FEAR)
                || !isEligibleNonhumanFearDamage(
                        isPlayerDamageSource(event.getDamager()), event.getDamage())) {
            return;
        }
        event.setDamage(doubleNonhumanFearDamage(event.getDamage()));
    }

    static boolean isEligibleNonhumanFearDamage(boolean sourceIsPlayer, double damage) {
        return !sourceIsPlayer && damage > 0D;
    }

    static double doubleNonhumanFearDamage(double damage) {
        return damage * 2D;
    }

    private static boolean isPlayerDamageSource(Entity damager) {
        if (damager instanceof Player) return true;
        return damager instanceof Projectile projectile && projectile.getShooter() instanceof Player;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onProjectileLaunch(ProjectileLaunchEvent event) {
        if (!(event.getEntity().getShooter() instanceof Player player)) return;
        if (isInventoryLocked(player)
                || isActive(player.getUniqueId(), CollapseEffect.ARSON)
                && isFireExtinguishingProjectile(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    private static boolean isFireExtinguishingProjectile(org.bukkit.entity.Projectile projectile) {
        if (projectile instanceof Snowball) return true;
        if (!(projectile instanceof ThrownPotion potion)
                || potion.getItem().getType() != Material.SPLASH_POTION
                || !(potion.getItem().getItemMeta() instanceof PotionMeta meta)) {
            return false;
        }
        return meta.getBasePotionType() == PotionType.WATER;
    }

    /** 暴食症期间不应用食物戒律或品质带来的心情变化。 */
    public boolean suppressesFoodMoodChanges(Player player) {
        return player != null && isActive(player.getUniqueId(), CollapseEffect.OVEREATING);
    }

    private CollapseEffect chooseEffect(PlayerMoodEvent event) {
        boolean dehumanized = isDehumanized(event.getPlayer());
        if (hasRequiredNonhumanizationAttitude(event.getPlayer()) && !dehumanized) {
            return isEnabled(CollapseEffect.HUMANITY_COLLAPSE)
                    ? CollapseEffect.HUMANITY_COLLAPSE : null;
        }
        Severity severity = severityFor(event.getMood());
        List<CollapseEffect> candidates = new ArrayList<>();
        Set<String> configuredMemeEffects = new HashSet<>();
        boolean hasMemeEffectFilter = false;
        for (var meme : event.getMemes()) {
            List<String> ids = meme.getOutcomeEffects("collapse");
            boolean hasEligibleConfiguredEffect = false;
            for (String id : ids) {
                if (!isEffectEligibleForDehumanizedState(id, dehumanized)) continue;
                hasEligibleConfiguredEffect = true;
                if (CollapseEffect.fromId(id) != null) {
                    configuredMemeEffects.add(id.toLowerCase(java.util.Locale.ROOT));
                }
            }
            hasMemeEffectFilter |= hasEligibleConfiguredEffect;
        }

        for (CollapseEffect effect : CollapseEffect.values()) {
            if (!isEnabled(effect)) continue;
            if (!isEffectEligibleForSeverity(getEffectSeverity(effect.id, plugin.getIdeologyConfig()), severity)) {
                continue;
            }
            if (effect == CollapseEffect.OVEREATING
                    && (!configuredMemeEffects.contains(effect.id) || !hasBingeFood(event.getPlayer()))) {
                continue;
            }
            if (requiresMemeConfiguration(effect.id)
                    && !configuredMemeEffects.contains(effect.id)) continue;
            if (effect == CollapseEffect.HUMMING_WHISPERS
                    && (!dehumanized || !configuredMemeEffects.contains(effect.id))) continue;
            if (hasMemeEffectFilter && !configuredMemeEffects.contains(effect.id)) continue;
            candidates.add(effect);
        }
        return WeightedSelector.select(candidates, this::getEffectWeight);
    }

    private boolean hasRequiredNonhumanizationAttitude(Player player) {
        if (player == null) return false;
        WDEresident resident = plugin.getResidentManager().getResident(player.getUniqueId());
        if (resident == null) return false;
        String attitude = plugin.getReligionManager().getMoodDoctrineAttitudes(resident)
                .get(NONHUMANIZATION_DOCTRINE_ID);
        return isRequiredNonhumanizationAttitude(NONHUMANIZATION_DOCTRINE_ID, attitude);
    }

    static boolean isRequiredNonhumanizationAttitude(String doctrineId, String attitudeId) {
        return NONHUMANIZATION_DOCTRINE_ID.equals(doctrineId)
                && attitudeId != null && attitudeId.endsWith("/required");
    }

    static boolean isEffectEligibleForDehumanizedState(String effectId, boolean dehumanized) {
        return CollapseEffect.fromId(effectId) != CollapseEffect.HUMMING_WHISPERS || dehumanized;
    }

    private boolean isDehumanized(Player player) {
        if (player == null) return false;
        WDEresident resident = plugin.getResidentManager().getResident(player.getUniqueId());
        return resident != null && resident.isDehumanized();
    }

    private Severity severityFor(int mood) {
        var config = plugin.getIdeologyConfig();
        int mildMinimum = config == null ? 34 : config.getInt("mood.collapse.severity.mildMinimumMood", 34);
        int moderateMinimum = config == null ? 17 : config.getInt("mood.collapse.severity.moderateMinimumMood", 17);
        return getSeverityForMood(mood, mildMinimum, moderateMinimum);
    }

    public static Severity getSeverityForMood(int mood, int mildMinimum, int moderateMinimum) {
        mildMinimum = Math.max(1, Math.min(49, mildMinimum));
        moderateMinimum = Math.max(0, Math.min(mildMinimum - 1, moderateMinimum));
        if (mood >= mildMinimum) return Severity.MILD;
        if (mood >= moderateMinimum) return Severity.MODERATE;
        return Severity.SEVERE;
    }

    static Severity getEffectSeverity(String effectId) {
        CollapseEffect effect = CollapseEffect.fromId(effectId);
        return effect == null ? null : effect.severity;
    }

    static Severity getEffectSeverity(String effectId, FileConfiguration config) {
        CollapseEffect effect = CollapseEffect.fromId(effectId);
        if (effect == null) return null;
        if (effect == CollapseEffect.WILD_OUTBURST) return Severity.SEVERE;
        if (config == null) return effect.severity;

        String path = "mood.collapse.effects." + effect.configKey + ".severity";
        String configured = config.getString(path, effect.severity.name());
        try {
            return Severity.valueOf(configured.trim().toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException | NullPointerException exception) {
            return effect.severity;
        }
    }

    private double getEffectWeight(CollapseEffect effect) {
        var config = plugin.getIdeologyConfig();
        if (config == null) return 1D;
        String path = "mood.collapse.effects." + effect.configKey + ".weight";
        return Math.max(0D, config.getDouble(path, 1D));
    }

    static boolean isEffectEligibleForSeverity(Severity effectSeverity, Severity collapseSeverity) {
        return effectSeverity == Severity.ANY || effectSeverity == collapseSeverity;
    }

    static boolean isExposedToLight(int skyLight, int blockLight,
                                    int minimumSkyLight, int minimumBlockLight) {
        return skyLight >= minimumSkyLight || blockLight >= minimumBlockLight;
    }

    static boolean requiresMemeConfiguration(String effectId) {
        return CollapseEffect.SELF_HARM.id.equals(effectId)
                || CollapseEffect.SELF_DOUBT.id.equals(effectId)
                || CollapseEffect.FAITH_CRISIS.id.equals(effectId)
                || CollapseEffect.CONFESSION.id.equals(effectId)
                || CollapseEffect.NO_LIGHT_LONGING.id.equals(effectId)
                || CollapseEffect.NONHUMAN_FEAR.id.equals(effectId)
                || CollapseEffect.NERVOUS_VOMITING.id.equals(effectId);
    }

    private void beginCollapse(Player player, CollapseEffect effect, boolean newlyTriggered, boolean manuallyTriggered) {
        UUID uuid = player.getUniqueId();
        WDEresident resident = plugin.getResidentManager().getResident(uuid);
        if (resident == null || !player.isOnline()
                || effect == CollapseEffect.OVEREATING && !hasBingeFood(player)) return;
        var config = plugin.getIdeologyConfig();
        String path = "mood.collapse.effects." + effect.configKey + ".";
        int defaultDurationSeconds = effect == CollapseEffect.WILD_OUTBURST ? 86_400
                : effect == CollapseEffect.OVEREATING ? 60
                : effect == CollapseEffect.PHOTOPHOBIA ? 300
                : effect == CollapseEffect.SELF_DOUBT ? 300
                : effect == CollapseEffect.NONHUMAN_FEAR ? 600
                : effect == CollapseEffect.NERVOUS_VOMITING ? 300 : 180;
        int maximumDurationSeconds = effect == CollapseEffect.OVEREATING ? 60 : 86_400;
        int durationSeconds = config == null ? defaultDurationSeconds
                : Math.max(1, Math.min(maximumDurationSeconds,
                        config.getInt(path + "durationSeconds", defaultDurationSeconds)));
        long now = System.currentTimeMillis();
        long expiresAt = now + durationSeconds * 1000L;
        resident.setActiveCollapse(effect.id, expiresAt);
        if (manuallyTriggered) resident.addFlag(MANUAL_COLLAPSE_FLAG);
        else resident.removeFlag(MANUAL_COLLAPSE_FLAG);
        if (effect == CollapseEffect.SELF_HARM && plugin.getBodyConditionManager() != null) {
            plugin.getBodyConditionManager().addScarSeverity(uuid, 5.0D);
        }
        plugin.getResidentManager().saveResident(resident);
        active.put(uuid, effect);
        if (newlyTriggered) showCollapseWarning(player, effect);
        startRuntimeEffect(player, effect, expiresAt, newlyTriggered);
    }

    private void resumeCollapse(Player player) {
        if (player == null || !player.isOnline()) return;
        WDEresident resident = plugin.getResidentManager().getResident(player.getUniqueId());
        if (resident == null) return;
        if (!plugin.religionEnabled) {
            CollapseEffect previousEffect = CollapseEffect.fromId(resident.getActiveCollapseId());
            cancelRuntimeTasks(player.getUniqueId());
            active.remove(player.getUniqueId());
            if (hasBlindnessEffect(previousEffect)) {
                player.removePotionEffect(PotionEffectType.BLINDNESS);
            }
            if (previousEffect == CollapseEffect.SELF_DOUBT) {
                clearSelfDoubtWeakness(player.getUniqueId(), player);
            }
            if (previousEffect == CollapseEffect.NO_LIGHT_LONGING) {
                clearLightLongingDebuffs(player.getUniqueId(), player);
            }
            if (previousEffect == CollapseEffect.NERVOUS_VOMITING) {
                clearNervousVomiting(player.getUniqueId(), player);
            }
            if (!resident.getActiveCollapseId().isBlank() || resident.hasFlag(MANUAL_COLLAPSE_FLAG)) {
                resident.clearActiveCollapse();
                resident.removeFlag(MANUAL_COLLAPSE_FLAG);
                plugin.getResidentManager().saveResident(resident);
            }
            return;
        }
        long now = System.currentTimeMillis();
        if (!resident.getActiveCollapseId().isBlank() && player.isOp()
                && !resident.hasFlag(MANUAL_COLLAPSE_FLAG)) {
            cancelAutomaticCollapse(player, resident);
            return;
        }
        if (!resident.hasActiveCollapse(now)) {
            if (!resident.getActiveCollapseId().isBlank()) endCollapse(player.getUniqueId());
            else if (resident.hasFlag(MANUAL_COLLAPSE_FLAG)) {
                resident.removeFlag(MANUAL_COLLAPSE_FLAG);
                plugin.getResidentManager().saveResident(resident);
            }
            return;
        }
        CollapseEffect effect = CollapseEffect.fromId(resident.getActiveCollapseId());
        if (effect == null || !isEnabled(effect)) {
            cancelRuntimeTasks(player.getUniqueId());
            active.remove(player.getUniqueId());
            if (hasBlindnessEffect(effect)) {
                player.removePotionEffect(PotionEffectType.BLINDNESS);
            }
            if (effect == CollapseEffect.SELF_DOUBT) {
                clearSelfDoubtWeakness(player.getUniqueId(), player);
            }
            if (effect == CollapseEffect.NO_LIGHT_LONGING) {
                clearLightLongingDebuffs(player.getUniqueId(), player);
            }
            if (effect == CollapseEffect.NERVOUS_VOMITING) {
                clearNervousVomiting(player.getUniqueId(), player);
            }
            resident.clearActiveCollapse();
            resident.removeFlag(MANUAL_COLLAPSE_FLAG);
            plugin.getResidentManager().saveResident(resident);
            return;
        }
        active.put(player.getUniqueId(), effect);
        startRuntimeEffect(player, effect, resident.getActiveCollapseExpiresAt(), false);
    }

    private void enforceOperatorExemption() {
        for (UUID uuid : new HashSet<>(active.keySet())) {
            Player player = Bukkit.getPlayer(uuid);
            if (player == null || !player.isOp()) continue;
            WDEresident resident = plugin.getResidentManager().getResident(uuid);
            if (resident == null || !resident.hasFlag(MANUAL_COLLAPSE_FLAG)) {
                if (resident != null) cancelAutomaticCollapse(player, resident);
                else {
                    cancelRuntimeTasks(uuid);
                    active.remove(uuid);
                }
            }
        }
    }

    private void cancelAutomaticCollapse(Player player, WDEresident resident) {
        UUID uuid = player.getUniqueId();
        CollapseEffect effect = CollapseEffect.fromId(resident.getActiveCollapseId());
        cancelRuntimeTasks(uuid);
        active.remove(uuid);
        if (hasBlindnessEffect(effect)) {
            player.removePotionEffect(PotionEffectType.BLINDNESS);
        }
        if (effect == CollapseEffect.SELF_DOUBT) {
            clearSelfDoubtWeakness(uuid, player);
        }
        if (effect == CollapseEffect.NO_LIGHT_LONGING) {
            clearLightLongingDebuffs(uuid, player);
        }
        if (effect == CollapseEffect.NERVOUS_VOMITING) {
            clearNervousVomiting(uuid, player);
        }
        resident.clearActiveCollapse();
        resident.removeFlag(MANUAL_COLLAPSE_FLAG);
        plugin.getResidentManager().saveResident(resident);
    }

    private void startRuntimeEffect(Player player, CollapseEffect effect, long expiresAt, boolean newlyTriggered) {
        UUID uuid = player.getUniqueId();
        cancelRuntimeTasks(uuid);
        long remainingTicks = Math.max(1L, (expiresAt - System.currentTimeMillis()) * 20L / 1000L);
        trackTask(uuid, Bukkit.getScheduler().runTaskLater(plugin, () -> endCollapse(uuid), remainingTicks));

        var config = plugin.getIdeologyConfig();
        String path = "mood.collapse.effects." + effect.configKey + ".";
        switch (effect) {
            case SAD_WANDER -> {
                previousWalkSpeeds.putIfAbsent(uuid, player.getWalkSpeed());
                player.setWalkSpeed(0.0F);
                wanderStates.put(uuid, new WanderState());
                trackTask(uuid, Bukkit.getScheduler().runTaskTimer(plugin,
                        () -> wander(uuid), 1L, 1L));
            }
            case DARK_VISION -> {
                applyBlindness(player, remainingTicks);
                long interval = config == null ? 80L
                        : Math.max(20L, Math.min(1200L,
                                config.getLong(path + "soundIntervalTicks", 80L)));
                playGhastSound(uuid);
                trackTask(uuid, Bukkit.getScheduler().runTaskTimer(
                        plugin, () -> playGhastSound(uuid), interval, interval));
            }
            case NO_LIGHT_LONGING -> {
                long interval = config == null ? 20L
                        : Math.max(1L, Math.min(200L,
                                config.getLong(path + "exposureCheckIntervalTicks", 20L)));
                lightLongingTick(uuid, expiresAt);
                trackTask(uuid, Bukkit.getScheduler().runTaskTimer(
                        plugin, () -> lightLongingTick(uuid, expiresAt), interval, interval));
            }
            case NONHUMAN_FEAR -> { }
            case NERVOUS_VOMITING -> {
                previousNervousVomitingEffects.putIfAbsent(uuid,
                        new NauseaSnapshot(
                                newlyTriggered ? player.getPotionEffect(PotionEffectType.NAUSEA) : null,
                                System.currentTimeMillis()));
                player.addPotionEffect(new PotionEffect(
                        PotionEffectType.NAUSEA,
                        (int) Math.min(Integer.MAX_VALUE, remainingTicks),
                        0, true, false, true), true);
            }
            case CRAZY_TALK, CONFESSION -> {
                long interval = config == null ? 20L * 15
                        : Math.max(20L, config.getLong(path + "intervalSeconds", 15L) * 20L);
                trackTask(uuid, Bukkit.getScheduler().runTaskTimer(plugin,
                        () -> sendRandomMessage(uuid, effect), interval, interval));
            }
            case INSULTING_PLEASURE -> {
                long interval = config == null ? 20L * 15
                        : Math.max(20L, config.getLong(path + "intervalSeconds", 15L) * 20L);
                trackTask(uuid, Bukkit.getScheduler().runTaskTimer(plugin,
                        () -> sendRandomInsult(uuid), interval, interval));
            }
            case COLD_INDIFFERENCE -> { }
            case SELF_DOUBT -> {
                previousSelfDoubtWeakness.putIfAbsent(uuid, new WeaknessSnapshot(
                        newlyTriggered ? player.getPotionEffect(PotionEffectType.WEAKNESS) : null));
                player.addPotionEffect(new PotionEffect(
                        PotionEffectType.WEAKNESS, (int) Math.min(Integer.MAX_VALUE, remainingTicks),
                        1, true, false, true), true);
            }
            case HUMMING_WHISPERS -> {
                applyBlindness(player, remainingTicks);
                player.setVelocity(new Vector(0, 0, 0));
                long interval = config == null ? 40L
                        : Math.max(20L, Math.min(1200L,
                                config.getLong(path + "titleIntervalTicks", 40L)));
                trackTask(uuid, Bukkit.getScheduler().runTaskTimer(plugin,
                        () -> showRandomHummingTitle(uuid), 1L, interval));
            }
            case PHOTOPHOBIA -> {
                long interval = config == null ? 20L
                        : Math.max(1L, Math.min(200L,
                                config.getLong(path + "exposureCheckIntervalTicks", 20L)));
                trackTask(uuid, Bukkit.getScheduler().runTaskTimer(plugin,
                        () -> photophobiaTick(uuid), 1L, interval));
            }
            case ARSON -> {
                long now = System.currentTimeMillis();
                nextArsonTntSearchAt.put(uuid, now);
                nextArsonFireAt.put(uuid, now);
                trackTask(uuid, Bukkit.getScheduler().runTaskTimer(
                        plugin, () -> arsonTick(uuid), 1L, 1L));
            }
            case CATATONIC_STUPOR -> {
                player.setVelocity(new Vector(0, 0, 0));
            }
            case HUMANITY_COLLAPSE -> {
                applyBlindness(player, remainingTicks);
                scheduleHumanityCollapseFlow(uuid, expiresAt);
            }
            case FAITH_CRISIS -> { if (newlyTriggered) randomizeFaith(player); }
            case SELF_HARM -> { }
            case WILD_OUTBURST -> {
                long interval = getWildOutburstDropIntervalTicks();
                trackTask(uuid, Bukkit.getScheduler().runTaskTimer(
                        plugin, () -> dropWildOutburstItem(uuid), 1L, interval));
            }
            case OVEREATING -> {
                player.setFoodLevel(10);
                nextBingeEatAt.put(uuid, System.currentTimeMillis());
                trackTask(uuid, Bukkit.getScheduler().runTaskTimer(
                        plugin, () -> bingeTick(uuid), 1L, 1L));
}
        }
    }

    private void arsonTick(UUID uuid) {
        Player player = Bukkit.getPlayer(uuid);
        if (player == null || !player.isOnline() || !isActive(uuid, CollapseEffect.ARSON)) return;

        long now = System.currentTimeMillis();
        Block target = arsonTntTargets.get(uuid);
        if (target != null && target.getType() != Material.TNT) {
            arsonTntTargets.remove(uuid);
            target = null;
            nextArsonTntSearchAt.put(uuid, now);
            stopHorizontalMovement(player);
        }
        if (target == null && now >= nextArsonTntSearchAt.getOrDefault(uuid, 0L)) {
            target = findNearbyTnt(player);
            nextArsonTntSearchAt.put(uuid, now + getArsonTntSearchIntervalTicks() * 50L);
            if (target != null) arsonTntTargets.put(uuid, target);
        }

        if (target != null) {
            Location targetLocation = target.getLocation().add(0.5, 0, 0.5);
            if (player.getLocation().distanceSquared(targetLocation) <= 9.0D) {
                stopHorizontalMovement(player);
                igniteTnt(player, target);
            } else {
                moveTowardTnt(player, targetLocation);
            }
            return;
        }

        if (now >= nextArsonFireAt.getOrDefault(uuid, 0L)) {
            igniteRandomBlock(player);
            nextArsonFireAt.put(uuid, now + getArsonFireIntervalSeconds() * 1000L);
        }
    }

    private void photophobiaTick(UUID uuid) {
        Player player = Bukkit.getPlayer(uuid);
        if (player == null || !player.isOnline() || !isActive(uuid, CollapseEffect.PHOTOPHOBIA)
                || !isExposedToSun(player)) {
            return;
        }

        int checkInterval = configuredPhotophobiaCheckIntervalTicks();
        if (player.getFireTicks() > checkInterval) return;
        player.setFireTicks(Math.max(player.getFireTicks(), configuredPhotophobiaFireTicks()));
    }

    private boolean isExposedToSun(Player player) {
        World world = player.getWorld();
        int skyLight = player.getLocation().getBlock().getLightFromSky();
        return isSunlightExposure(world.getEnvironment() == World.Environment.NORMAL,
                world.isDayTime(), skyLight);
    }

    static boolean isSunlightExposure(boolean overworld, boolean dayTime, int skyLight) {
        return overworld && dayTime && skyLight >= 15;
    }

    private int configuredPhotophobiaCheckIntervalTicks() {
        var config = plugin.getIdeologyConfig();
        return config == null ? 20 : Math.max(1, Math.min(200,
                config.getInt("mood.collapse.effects.photophobia.exposureCheckIntervalTicks", 20)));
    }

    private int configuredPhotophobiaFireTicks() {
        var config = plugin.getIdeologyConfig();
        return config == null ? 60 : Math.max(20, Math.min(1200,
                config.getInt("mood.collapse.effects.photophobia.combustDurationTicks", 60)));
    }

    private Block findNearbyTnt(Player player) {
        int radius = getArsonTntSearchRadius();
        int verticalRadius = Math.min(8, radius);
        int originX = player.getLocation().getBlockX();
        int originY = player.getLocation().getBlockY();
        int originZ = player.getLocation().getBlockZ();
        var world = player.getWorld();
        Block nearest = null;
        double nearestDistanceSquared = Double.MAX_VALUE;

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                int horizontalDistanceSquared = dx * dx + dz * dz;
                if (horizontalDistanceSquared > radius * radius
                        || !world.isChunkLoaded((originX + dx) >> 4, (originZ + dz) >> 4)) {
                    continue;
                }
                for (int dy = -verticalRadius; dy <= verticalRadius; dy++) {
                    int distanceSquared = horizontalDistanceSquared + dy * dy;
                    if (distanceSquared > radius * radius || distanceSquared >= nearestDistanceSquared) continue;
                    Block block = world.getBlockAt(originX + dx, originY + dy, originZ + dz);
                    if (block.getType() == Material.TNT) {
                        nearest = block;
                        nearestDistanceSquared = distanceSquared;
                    }
                }
            }
        }
        return nearest;
    }

    private void moveTowardTnt(Player player, Location target) {
        Location current = player.getLocation();
        Vector desired = target.toVector().subtract(current.toVector()).setY(0);
        if (desired.lengthSquared() < 1.0e-4) {
            Vector velocity = player.getVelocity();
            double vertical = player.isOnGround() && target.getY() > current.getY() + 1
                    ? 0.42D : velocity.getY();
            player.setVelocity(new Vector(0, vertical, 0));
            return;
        }

        Vector heading = chooseArsonHeading(current, target, desired.normalize());
        if (heading == null) {
            stopHorizontalMovement(player);
            return;
        }
        WanderStep step = assessWanderStep(current, heading);
        double speed = configuredArsonSpeed();
        Vector velocity = player.getVelocity();
        double verticalVelocity = player.isOnGround()
                ? step == WanderStep.JUMP ? 0.42D : 0.0D
                : velocity.getY();
        player.setVelocity(new Vector(heading.getX() * speed, verticalVelocity,
                heading.getZ() * speed));
        float yaw = (float) Math.toDegrees(Math.atan2(-heading.getX(), heading.getZ()));
        player.setRotation(yaw, current.getPitch());
    }

    private Vector chooseArsonHeading(Location current, Location target, Vector desired) {
        double bestDistance = horizontalDistanceSquared(current, target);
        Vector bestHeading = null;
        double[] offsets = {0D, Math.PI / 4D, -Math.PI / 4D, Math.PI / 2D, -Math.PI / 2D,
                3D * Math.PI / 4D, -3D * Math.PI / 4D, Math.PI};
        for (double offset : offsets) {
            Vector candidate = desired.clone().rotateAroundY(offset).normalize();
            if (assessWanderStep(current, candidate) == WanderStep.BLOCKED) continue;
            Location next = current.clone().add(candidate.clone().multiply(0.65D));
            double distance = horizontalDistanceSquared(next, target);
            if (distance < bestDistance) {
                bestDistance = distance;
                bestHeading = candidate;
            }
        }
        return bestHeading;
    }

    private void igniteRandomBlock(Player player) {
        int radius = getArsonFireRadius();
        Location origin = player.getLocation();
        for (int attempt = 0; attempt < 32; attempt++) {
            int x = origin.getBlockX() + ThreadLocalRandom.current().nextInt(-radius, radius + 1);
            int y = origin.getBlockY() + ThreadLocalRandom.current().nextInt(-1, 3);
            int z = origin.getBlockZ() + ThreadLocalRandom.current().nextInt(-radius, radius + 1);
            Block fire = player.getWorld().getBlockAt(x, y, z);
            Block floor = fire.getRelative(0, -1, 0);
            if (!fire.isEmpty() || floor.isLiquid() || !floor.getType().isSolid()) continue;

            BlockIgniteEvent event = new BlockIgniteEvent(
                    fire, BlockIgniteEvent.IgniteCause.FLINT_AND_STEEL, player);
            Bukkit.getPluginManager().callEvent(event);
            if (!event.isCancelled() && fire.isEmpty()) {
                fire.setType(Material.FIRE, false);
                return;
            }
        }
    }

    private void igniteTnt(Player player, Block tntBlock) {
        UUID uuid = player.getUniqueId();
        arsonTntTargets.remove(uuid);
        nextArsonTntSearchAt.put(uuid,
                System.currentTimeMillis() + getArsonTntSearchIntervalTicks() * 50L);
        if (tntBlock.getType() != Material.TNT) return;

        TNTPrimeEvent event = new TNTPrimeEvent(tntBlock, TNTPrimeEvent.PrimeCause.FIRE,
                player, player.getLocation().getBlock());
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) return;

        Location spawnLocation = tntBlock.getLocation().add(0.5, 0.5, 0.5);
        tntBlock.setType(Material.AIR, false);
        try {
            Entity spawned = player.getWorld().spawnEntity(spawnLocation, EntityType.TNT);
            if (spawned instanceof TNTPrimed primed) {
                primed.setSource(player);
                primed.setFuseTicks(80);
                return;
            }
        } catch (RuntimeException exception) {
            plugin.getLogger().fine("Could not prime TNT for arson collapse: " + exception.getMessage());
        }
        if (tntBlock.getType().isAir()) {
            tntBlock.setType(Material.TNT, false);
        }
    }

    private int getArsonTntSearchRadius() {
        var config = plugin.getIdeologyConfig();
        return config == null ? 12 : Math.max(4, Math.min(24,
                config.getInt("mood.collapse.effects.arson.tntSearchRadius", 12)));
    }

    private long getArsonTntSearchIntervalTicks() {
        var config = plugin.getIdeologyConfig();
        return config == null ? 20L : Math.max(5L, Math.min(200L,
                config.getLong("mood.collapse.effects.arson.tntSearchIntervalTicks", 20L)));
    }

    private int getArsonFireRadius() {
        var config = plugin.getIdeologyConfig();
        return config == null ? 6 : Math.max(2, Math.min(16,
                config.getInt("mood.collapse.effects.arson.fireRadius", 6)));
    }

    private int getArsonFireIntervalSeconds() {
        var config = plugin.getIdeologyConfig();
        return config == null ? 5 : Math.max(1, Math.min(60,
                config.getInt("mood.collapse.effects.arson.fireIntervalSeconds", 5)));
    }

    private double configuredArsonSpeed() {
        var config = plugin.getIdeologyConfig();
        return config == null ? 0.11D : Math.max(0.04D, Math.min(0.25D,
                config.getDouble("mood.collapse.effects.arson.moveSpeed", 0.11D)));
    }

    private static boolean isFireBlock(Block block) {
        return block != null && FIRE_BLOCKS.contains(block.getType());
    }

    private void clearArsonState(UUID uuid) {
        arsonTntTargets.remove(uuid);
        nextArsonTntSearchAt.remove(uuid);
        nextArsonFireAt.remove(uuid);
    }

    private void bingeTick(UUID uuid) {
        Player player = Bukkit.getPlayer(uuid);
        if (player == null || !player.isOnline() || !isActive(uuid, CollapseEffect.OVEREATING)) return;
        player.setFoodLevel(10);
        if (!hasBingeFood(player)) {
            endCollapse(uuid);
            return;
        }

        PlayerInventory inventory = player.getInventory();
        ItemStack mainHand = inventory.getItemInMainHand();
        if (!isBingeFood(mainHand)) {
            int foodSlot = findBingeFoodSlot(inventory);
            if (foodSlot >= 0) {
                ItemStack displaced = mainHand == null ? null : mainHand.clone();
                ItemStack food = inventory.getItem(foodSlot);
                inventory.setItem(foodSlot, displaced);
                inventory.setItemInMainHand(food);
            } else if (isBingeFood(inventory.getItemInOffHand())) {
                ItemStack displaced = mainHand == null ? null : mainHand.clone();
                inventory.setItemInMainHand(inventory.getItemInOffHand());
                inventory.setItemInOffHand(displaced);
            }
            mainHand = inventory.getItemInMainHand();
        }

        long now = System.currentTimeMillis();
        if (now < nextBingeEatAt.getOrDefault(uuid, 0L)) return;

        boolean consumed = consumeBingeFood(player, mainHand);
        player.setFoodLevel(10);
        nextBingeEatAt.put(uuid, now + (consumed ? 1_600L : 2_000L));
        if (!hasBingeFood(player)) endCollapse(uuid);
    }

    private boolean consumeBingeFood(Player player, ItemStack heldFood) {
        if (!isBingeFood(heldFood)) return false;
        ItemStack original = heldFood.clone();
        PlayerItemConsumeEvent event = new PlayerItemConsumeEvent(
                player, original.clone(), EquipmentSlot.HAND);
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) return false;

        PlayerInventory inventory = player.getInventory();
        ItemStack current = inventory.getItemInMainHand();
        if (current == null || !current.equals(original)) return false;

        ItemStack consumedItem = event.getItem() == null ? original : event.getItem().clone();
        ItemStack replacement = bingeFoodRemainder(original, event);
        if (current.getAmount() > 1) {
            current.setAmount(current.getAmount() - 1);
            inventory.setItemInMainHand(current);
            giveBingeRemainder(player, replacement);
        } else {
            inventory.setItemInMainHand(replacement);
        }

        applyBingeFoodNutrition(player, consumedItem);
        applyBingeConsumableEffects(player, consumedItem);
        playBingeConsumeCue(player, consumedItem);
        return true;
    }

    private static ItemStack bingeFoodRemainder(ItemStack original, PlayerItemConsumeEvent event) {
        ItemStack replacement = event.getReplacement();
        if (replacement != null && !replacement.getType().isAir()) return replacement.clone();
        UseRemainder useRemainder = original.getData(DataComponentTypes.USE_REMAINDER);
        if (useRemainder == null) return null;
        ItemStack transformed = useRemainder.transformInto();
        return transformed == null || transformed.getType().isAir() ? null : transformed.clone();
    }

    private static void giveBingeRemainder(Player player, ItemStack remainder) {
        if (remainder == null || remainder.getType().isAir()) return;
        var overflow = player.getInventory().addItem(remainder);
        overflow.values().forEach(item ->
                player.getWorld().dropItemNaturally(player.getLocation(), item));
    }

    private void applyBingeFoodNutrition(Player player, ItemStack foodItem) {
        BingeFoodStats stats = bingeFoodStats(foodItem);
        if (stats == null) return;

        int newFoodLevel = Math.min(20, player.getFoodLevel() + stats.nutrition());
        FoodLevelChangeEvent event = new FoodLevelChangeEvent(player, newFoodLevel, foodItem);
        Bukkit.getPluginManager().callEvent(event);
        if (!event.isCancelled()) {
            player.setFoodLevel(event.getFoodLevel());
            float saturation = player.getSaturation()
                    + stats.nutrition() * stats.saturation() * 2F;
            player.setSaturation(Math.min(player.getFoodLevel(), saturation));
        }
        player.setFoodLevel(10);
    }

    private void applyBingeConsumableEffects(Player player, ItemStack foodItem) {
        Consumable consumable = foodItem.getData(DataComponentTypes.CONSUMABLE);
        if (consumable == null) return;
        for (ConsumeEffect effect : consumable.consumeEffects()) {
            if (effect instanceof ConsumeEffect.ApplyStatusEffects statusEffects) {
                if (ThreadLocalRandom.current().nextFloat() <= statusEffects.probability()) {
                    statusEffects.effects().forEach(potion -> player.addPotionEffect(potion, true));
                }
            } else if (effect instanceof ConsumeEffect.ClearAllStatusEffects) {
                player.clearActivePotionEffects();
            } else if (effect instanceof ConsumeEffect.RemoveStatusEffects removeEffects) {
                removeEffects.removeEffects().resolve(Registry.POTION_EFFECT_TYPE)
                        .forEach(player::removePotionEffect);
            } else if (effect instanceof ConsumeEffect.TeleportRandomly teleport) {
                teleportAfterBingeFood(player, teleport.diameter());
            } else if (effect instanceof ConsumeEffect.PlaySound sound) {
                player.playSound(player.getLocation(), sound.sound().asString(),
                        SoundCategory.PLAYERS, 1F, 1F);
            }
        }
    }

    private static void teleportAfterBingeFood(Player player, float diameter) {
        Location origin = player.getLocation();
        for (int attempt = 0; attempt < 16; attempt++) {
            double x = origin.getX() + (ThreadLocalRandom.current().nextDouble() * 2D - 1D) * diameter;
            double y = origin.getY() + ThreadLocalRandom.current().nextInt(-4, 5);
            double z = origin.getZ() + (ThreadLocalRandom.current().nextDouble() * 2D - 1D) * diameter;
            Location destination = new Location(origin.getWorld(), x, y, z);
            if (isSafeBingeTeleport(destination)) {
                player.teleport(destination,
                        org.bukkit.event.player.PlayerTeleportEvent.TeleportCause.CHORUS_FRUIT);
                return;
            }
        }
    }

    private static boolean isSafeBingeTeleport(Location location) {
        if (location.getWorld() == null) return false;
        var feet = location.getBlock();
        var head = location.clone().add(0, 1, 0).getBlock();
        var floor = location.clone().add(0, -1, 0).getBlock();
        return feet.isPassable() && head.isPassable() && !feet.isLiquid()
                && !head.isLiquid() && floor.getType().isSolid();
    }

    private static void playBingeConsumeCue(Player player, ItemStack foodItem) {
        Location location = player.getLocation();
        float pitch = 0.85F + ThreadLocalRandom.current().nextFloat() * 0.3F;
        Consumable consumable = foodItem.getData(DataComponentTypes.CONSUMABLE);
        if (consumable != null && consumable.sound() != null) {
            player.playSound(location, consumable.sound().asString(),
                    SoundCategory.PLAYERS, 0.8F, pitch);
        } else {
            player.playSound(location, Sound.ENTITY_GENERIC_EAT, SoundCategory.PLAYERS, 0.8F, pitch);
        }
        Location particleLocation = player.getEyeLocation()
                .add(player.getLocation().getDirection().multiply(0.35));
        player.getWorld().spawnParticle(Particle.ITEM, particleLocation,
                6, 0.12, 0.12, 0.12, 0.02, foodItem.clone());
    }

    private record BingeFoodStats(int nutrition, float saturation) {}

    private static BingeFoodStats bingeFoodStats(ItemStack item) {
        if (item == null || item.getType().isAir()) return null;
        FoodProperties componentFood = item.getData(DataComponentTypes.FOOD);
        if (componentFood != null) {
            return new BingeFoodStats(componentFood.nutrition(), componentFood.saturation());
        }
        var meta = item.getItemMeta();
        if (meta != null && meta.hasFood()) {
            var food = meta.getFood();
            return food == null ? null : new BingeFoodStats(food.getNutrition(), food.getSaturation());
        }
        return null;
    }

    private static int findBingeFoodSlot(PlayerInventory inventory) {
        int heldSlot = inventory.getHeldItemSlot();
        for (int slot = 0; slot < inventory.getStorageContents().length; slot++) {
            if (slot == heldSlot) continue;
            if (isBingeFood(inventory.getItem(slot))) return slot;
        }
        return -1;
    }

    private static boolean hasBingeFood(Player player) {
        PlayerInventory inventory = player.getInventory();
        for (ItemStack item : inventory.getStorageContents()) {
            if (isBingeFood(item)) return true;
        }
        return isBingeFood(inventory.getItemInOffHand());
    }

    static boolean isBingeFood(ItemStack item) {
        if (item == null || item.getType().isAir()) return false;
        BingeFoodStats stats = bingeFoodStats(item);
        return stats == null ? item.getType().isEdible()
                : isBingeFood(stats.nutrition(), stats.saturation());
    }

    static boolean isBingeFood(int nutrition, float saturation) {
        return nutrition > 0 && saturation > 0F;
    }

    private static boolean hasBlindnessEffect(CollapseEffect effect) {
        return effect == CollapseEffect.DARK_VISION || effect == CollapseEffect.HUMANITY_COLLAPSE
                || effect == CollapseEffect.HUMMING_WHISPERS;
    }

    private static void applyBlindness(Player player, long durationTicks) {
        int ticks = (int) Math.min(Integer.MAX_VALUE, durationTicks);
        player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, ticks, 0, true, false, true), true);
    }

    private void clearSelfDoubtWeakness(UUID uuid, Player player) {
        WeaknessSnapshot snapshot = previousSelfDoubtWeakness.remove(uuid);
        if (player == null) return;
        player.removePotionEffect(PotionEffectType.WEAKNESS);
        if (snapshot != null && snapshot.effect() != null
                && snapshot.effect().getDuration() > 0) {
            player.addPotionEffect(snapshot.effect(), true);
        }
    }

    private void scheduleHumanityCollapseFlow(UUID uuid, long expiresAt) {
        var config = plugin.getIdeologyConfig();
        if (config == null) return;
        String path = "mood.collapse.effects.humanityCollapse.";
        List<Map<?, ?>> sequence = config.getMapList(path + "sequence");
        long durationSeconds = Math.max(1L, Math.min(86_400L,
                config.getLong(path + "durationSeconds", 180L)));
        long durationMillis = durationSeconds * 1000L;
        long startedAt = expiresAt - durationMillis;
        long now = System.currentTimeMillis();
        for (Map<?, ?> step : sequence) {
            Object rawDelay = step.get("delaySeconds");
            long delaySeconds = rawDelay instanceof Number number
                    ? Math.max(0L, Math.min(86_400L, number.longValue())) : 0L;
            long showAt = startedAt + delaySeconds * 1000L;
            if (showAt < now || showAt >= expiresAt) continue;

            String title = promptText(step.get("title"));
            String subtitle = promptText(step.get("subtitle"));
            String chat = promptText(step.get("chat"));
            long delayTicks = Math.max(1L, (showAt - now + 49L) / 50L);
            trackTask(uuid, Bukkit.getScheduler().runTaskLater(plugin,
                    () -> showHumanityCollapsePrompt(uuid, title, subtitle, chat), delayTicks));
        }
    }

    private static String promptText(Object value) {
        return value == null ? "" : String.valueOf(value).trim();
    }

    private void showHumanityCollapsePrompt(UUID uuid, String title, String subtitle, String chat) {
        Player player = Bukkit.getPlayer(uuid);
        if (player == null || !isActive(uuid, CollapseEffect.HUMANITY_COLLAPSE)) return;
        var config = plugin.getIdeologyConfig();
        String path = "mood.collapse.effects.humanityCollapse.";
        int fadeIn = configuredTitleTicks(config, path + "titleFadeInTicks", 5, 0);
        int stay = configuredTitleTicks(config, path + "titleStayTicks", 40, 1);
        int fadeOut = configuredTitleTicks(config, path + "titleFadeOutTicks", 10, 0);
        LegacyComponentSerializer serializer = LegacyComponentSerializer.legacyAmpersand();
        String name = player.getName();
        if (!title.isBlank() || !subtitle.isBlank()) {
            player.showTitle(Title.title(
                    serializer.deserialize(title.replace("%player_name%", name)),
                    serializer.deserialize(subtitle.replace("%player_name%", name)),
                    Title.Times.times(Duration.ofMillis(fadeIn * 50L), Duration.ofMillis(stay * 50L),
                            Duration.ofMillis(fadeOut * 50L))));
        }
        if (!chat.isBlank()) {
            player.sendMessage(serializer.deserialize(chat.replace("%player_name%", name)));
        }
    }

    private static int configuredTitleTicks(org.bukkit.configuration.file.FileConfiguration config,
                                            String path, int fallback, int minimum) {
        int value = config == null ? fallback : config.getInt(path, fallback);
        return Math.max(minimum, Math.min(200, value));
    }

    private void showRandomHummingTitle(UUID uuid) {
        Player player = Bukkit.getPlayer(uuid);
        if (player == null || !isActive(uuid, CollapseEffect.HUMMING_WHISPERS)) return;
        var config = plugin.getIdeologyConfig();
        String path = "mood.collapse.effects.hummingWhispers.";
        List<String> messages = config == null ? List.of(
                "&5Ph'nglui mglw'nafh...") : config.getStringList(path + "titleMessages");
        if (messages.isEmpty()) return;
        String message = messages.get(ThreadLocalRandom.current().nextInt(messages.size()));
        if (message == null || message.isBlank()) return;

        int fadeIn = configuredTitleTicks(config, path + "titleFadeInTicks", 0, 0);
        int stay = configuredTitleTicks(config, path + "titleStayTicks", 32, 1);
        int fadeOut = configuredTitleTicks(config, path + "titleFadeOutTicks", 8, 0);
        LegacyComponentSerializer serializer = LegacyComponentSerializer.legacyAmpersand();
        player.showTitle(Title.title(
                serializer.deserialize(message.replace("%player_name%", player.getName())),
                serializer.deserialize(""),
                Title.Times.times(Duration.ofMillis(fadeIn * 50L), Duration.ofMillis(stay * 50L),
                        Duration.ofMillis(fadeOut * 50L))));
    }

    private void wander(UUID uuid) {
        Player player = Bukkit.getPlayer(uuid);
        if (player == null || !isActive(uuid, CollapseEffect.SAD_WANDER)) return;
        WanderState state = wanderStates.computeIfAbsent(uuid, ignored -> new WanderState());
        Location current = player.getLocation();
        if (state.retryTicks > 0) {
            state.retryTicks--;
            stopHorizontalMovement(player);
            return;
        }

        if (state.target == null || state.target.getWorld() != current.getWorld()
                || horizontalDistanceSquared(current, state.target) < 0.5) {
            state.target = chooseWanderTarget(current);
            if (state.target == null) {
                state.retryTicks = 10;
                stopHorizontalMovement(player);
                return;
            }
        }

        Vector desiredHeading = state.target.toVector().subtract(current.toVector()).setY(0);
        if (desiredHeading.lengthSquared() < 1.0e-4) {
            state.target = null;
            return;
        }
        desiredHeading.normalize();
        Vector heading = state.heading.lengthSquared() < 1.0e-4
                ? desiredHeading
                : state.heading.clone().multiply(0.82).add(desiredHeading.clone().multiply(0.18));
        if (heading.lengthSquared() < 1.0e-4) heading = desiredHeading;
        heading.normalize();
        state.heading = heading;

        WanderStep step = assessWanderStep(current, heading);
        if (step == WanderStep.BLOCKED) {
            state.target = null;
            state.heading.zero();
            state.retryTicks = 2;
            stopHorizontalMovement(player);
            return;
        }

        var config = plugin.getIdeologyConfig();
        String path = "mood.collapse.effects.sadWander.";
        double speed = config == null ? 0.11
                : Math.max(0.04, Math.min(0.25, config.getDouble(path + "walkSpeed", 0.11)));
        Vector currentVelocity = player.getVelocity();
        double verticalVelocity = player.isOnGround()
                ? step == WanderStep.JUMP ? 0.42 : 0.0
                : currentVelocity.getY();
        player.setVelocity(new Vector(heading.getX() * speed, verticalVelocity, heading.getZ() * speed));
        float yaw = (float) Math.toDegrees(Math.atan2(-heading.getX(), heading.getZ()));
        player.setRotation(yaw, current.getPitch());
    }

    private Location chooseWanderTarget(Location origin) {
        var config = plugin.getIdeologyConfig();
        double radius = config == null ? 6.0
                : Math.max(2.0, Math.min(12.0,
                        config.getDouble("mood.collapse.effects.sadWander.wanderRadius", 6.0)));
        double minimumDistance = Math.min(1.5, radius * 0.5);
        int searchRadius = (int) Math.ceil(radius);
        int originX = origin.getBlockX();
        int originZ = origin.getBlockZ();
        List<Location> candidates = new ArrayList<>();
        for (int dx = -searchRadius; dx <= searchRadius; dx++) {
            for (int dz = -searchRadius; dz <= searchRadius; dz++) {
                double targetX = originX + dx + 0.5;
                double targetZ = originZ + dz + 0.5;
                double distanceSquared = Math.pow(targetX - origin.getX(), 2)
                        + Math.pow(targetZ - origin.getZ(), 2);
                if (distanceSquared < minimumDistance * minimumDistance
                        || distanceSquared > radius * radius) {
                    continue;
                }
                Location target = new Location(origin.getWorld(), targetX, origin.getY(), targetZ);
                if (hasSafeWanderTile(target)) candidates.add(target);
            }
        }
        return candidates.isEmpty()
                ? null : candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
    }

    private WanderStep assessWanderStep(Location current, Vector heading) {
        Location nextStep = current.clone().add(heading.clone().multiply(0.65));
        int feetY = getWanderFeetBlockY(nextStep.getY());
        if (hasSafeWanderTileAt(nextStep, feetY)) return WanderStep.WALK;
        if (hasSafeWanderTileAt(nextStep, feetY + 1)) return WanderStep.JUMP;
        if (hasSafeWanderTileAt(nextStep, feetY - 1)) return WanderStep.WALK;
        return WanderStep.BLOCKED;
    }

    static int getWanderFeetBlockY(double feetY) {
        return (int) Math.ceil(feetY - 1.0e-4);
    }

    private boolean hasSafeWanderTile(Location location) {
        if (location.getWorld() == null) return false;
        int baseY = location.getBlockY();
        return hasSafeWanderTileAt(location, baseY)
                || hasSafeWanderTileAt(location, baseY + 1)
                || hasSafeWanderTileAt(location, baseY - 1);
    }

    private boolean hasSafeWanderTileAt(Location location, int feetY) {
        if (location.getWorld() == null) return false;
        int x = location.getBlockX();
        int z = location.getBlockZ();
        Block floor = location.getWorld().getBlockAt(x, feetY - 1, z);
        Block feet = location.getWorld().getBlockAt(x, feetY, z);
        Block head = location.getWorld().getBlockAt(x, feetY + 1, z);
        return isSafeWanderFloorType(floor.getType()) && hasWanderFloorCollision(floor)
                && feet.isPassable() && head.isPassable()
                && !feet.isLiquid() && !head.isLiquid()
                && !HAZARDOUS_WANDER_BLOCKS.contains(feet.getType())
                && !HAZARDOUS_WANDER_BLOCKS.contains(head.getType());
    }

    static boolean isSafeWanderFloorType(Material material) {
        return material != null
                && material != Material.AIR && material != Material.CAVE_AIR && material != Material.VOID_AIR
                && material != Material.WATER && material != Material.LAVA
                && !HAZARDOUS_WANDER_BLOCKS.contains(material);
    }

    private static boolean hasWanderFloorCollision(Block floor) {
        return floor.getCollisionShape().getBoundingBoxes().stream()
                .anyMatch(box -> box.getMaxY() > 0.0);
    }

    private static double horizontalDistanceSquared(Location first, Location second) {
        double dx = first.getX() - second.getX();
        double dz = first.getZ() - second.getZ();
        return dx * dx + dz * dz;
    }

    private static void stopHorizontalMovement(Player player) {
        Vector velocity = player.getVelocity();
        player.setVelocity(new Vector(0, velocity.getY(), 0));
    }

    private void sendRandomMessage(UUID uuid, CollapseEffect effect) {
        Player player = Bukkit.getPlayer(uuid);
        if (player == null || !isActive(uuid, effect)) return;
        var config = plugin.getIdeologyConfig();
        List<String> messages = config == null ? List.of()
                : config.getStringList("mood.collapse.effects." + effect.configKey + ".messages");
        if (messages.isEmpty()) return;
        String message = messages.get(ThreadLocalRandom.current().nextInt(messages.size()));
        if (message != null && !message.isBlank() && !message.startsWith("/")) {
            scriptedCrazyTalk.put(uuid, new ScriptedCrazyTalk(message, System.currentTimeMillis() + 5_000L));
            player.chat(message);
        }
    }

    private void lightLongingTick(UUID uuid, long expiresAt) {
        Player player = Bukkit.getPlayer(uuid);
        if (player == null || !player.isOnline() || !isActive(uuid, CollapseEffect.NO_LIGHT_LONGING)) {
            clearLightLongingDebuffs(uuid, player);
            return;
        }

        var config = plugin.getIdeologyConfig();
        String path = "mood.collapse.effects.noLightLonging.";
        int minimumSkyLight = config == null ? 1
                : Math.max(1, Math.min(15, config.getInt(path + "minimumSkyLight", 1)));
        int minimumBlockLight = config == null ? 8
                : Math.max(1, Math.min(15, config.getInt(path + "minimumBlockLight", 8)));
        Block eyeBlock = player.getEyeLocation().getBlock();
        if (!isExposedToLight(eyeBlock.getLightFromSky(), eyeBlock.getLightFromBlocks(),
                minimumSkyLight, minimumBlockLight)) {
            clearLightLongingDebuffs(uuid, player);
            return;
        }

        previousLightLongingEffects.computeIfAbsent(uuid,
                ignored -> new LightDebuffSnapshot(
                        player.getPotionEffect(PotionEffectType.WEAKNESS),
                        player.getPotionEffect(PotionEffectType.MINING_FATIGUE),
                        System.currentTimeMillis()));
        int weaknessLevel = config == null ? 5
                : Math.max(1, Math.min(255, config.getInt(path + "weaknessLevel", 5)));
        int miningFatigueLevel = config == null ? 5
                : Math.max(1, Math.min(255, config.getInt(path + "miningFatigueLevel", 5)));
        long remainingTicks = Math.max(1L, (expiresAt - System.currentTimeMillis()) * 20L / 1000L);
        long refreshDurationTicks = Math.max(40L,
                Math.max(1L, Math.min(200L,
                        config == null ? 20L : config.getLong(path + "exposureCheckIntervalTicks", 20L))) * 2L);
        int durationTicks = (int) Math.min(remainingTicks, refreshDurationTicks);
        player.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, durationTicks,
                weaknessLevel - 1, true, false, true), true);
        player.addPotionEffect(new PotionEffect(PotionEffectType.MINING_FATIGUE, durationTicks,
                miningFatigueLevel - 1, true, false, true), true);
    }

    private void clearLightLongingDebuffs(UUID uuid, Player player) {
        if (player == null) return;
        LightDebuffSnapshot previous = previousLightLongingEffects.remove(uuid);
        if (previous == null) return;
        player.removePotionEffect(PotionEffectType.WEAKNESS);
        player.removePotionEffect(PotionEffectType.MINING_FATIGUE);
        long elapsedTicks = Math.max(0L,
                (System.currentTimeMillis() - previous.capturedAtMillis()) / 50L);
        restoreLightLongingEffect(player, previous.weakness(), elapsedTicks);
        restoreLightLongingEffect(player, previous.miningFatigue(), elapsedTicks);
    }

    private void clearNervousVomiting(UUID uuid, Player player) {
        if (player == null) return;
        NauseaSnapshot previous = previousNervousVomitingEffects.remove(uuid);
        player.removePotionEffect(PotionEffectType.NAUSEA);
        if (previous == null || previous.effect() == null) return;

        long elapsedTicks = Math.max(0L,
                (System.currentTimeMillis() - previous.capturedAtMillis()) / 50L);
        long remainingTicks = previous.effect().getDuration() - elapsedTicks;
        if (remainingTicks <= 0L) return;
        PotionEffect restored = new PotionEffect(PotionEffectType.NAUSEA,
                (int) Math.min(Integer.MAX_VALUE, remainingTicks),
                previous.effect().getAmplifier(), previous.effect().isAmbient(),
                previous.effect().hasParticles(), previous.effect().hasIcon());
        player.addPotionEffect(restored, true);
    }

    private void restoreLightLongingEffect(Player player, PotionEffect previous, long elapsedTicks) {
        if (previous == null) return;
        long remainingTicks = previous.getDuration() - elapsedTicks;
        if (remainingTicks <= 0L) return;
        PotionEffect restored = new PotionEffect(previous.getType(),
                (int) Math.min(Integer.MAX_VALUE, remainingTicks), previous.getAmplifier(),
                previous.isAmbient(), previous.hasParticles(), previous.hasIcon());
        player.addPotionEffect(restored, true);
    }

    private void sendRandomInsult(UUID uuid) {
        Player speaker = Bukkit.getPlayer(uuid);
        if (speaker == null || !isActive(uuid, CollapseEffect.INSULTING_PLEASURE)) return;
        Player target = chooseInsultTarget(speaker);
        if (target == null) return;

        var config = plugin.getIdeologyConfig();
        List<String> messages = config == null ? List.of()
                : config.getStringList("mood.collapse.effects.insultingPleasure.messages");
        if (messages.isEmpty()) return;
        String message = messages.get(ThreadLocalRandom.current().nextInt(messages.size()));
        if (message == null || message.isBlank() || message.startsWith("/")) return;

        message = message.replace("%player_name%", speaker.getName())
                .replace("%target_name%", target.getName());
        scriptedCrazyTalk.put(uuid,
                new ScriptedCrazyTalk(message, System.currentTimeMillis() + 5_000L));
        speaker.chat(message);
    }

    private Player chooseInsultTarget(Player speaker) {
        List<? extends Player> otherPlayers = Bukkit.getOnlinePlayers().stream()
                .filter(player -> !player.getUniqueId().equals(speaker.getUniqueId()))
                .toList();
        if (otherPlayers.isEmpty()) return null;

        String speakerTown = getHomeTownName(speaker);
        if (speakerTown != null) {
            List<? extends Player> townspeople = otherPlayers.stream()
                    .filter(player -> speakerTown.equalsIgnoreCase(getHomeTownName(player)))
                    .toList();
            if (!townspeople.isEmpty()) return randomPlayer(townspeople);
        }
        return randomPlayer(otherPlayers);
    }

    private static String getHomeTownName(Player player) {
        try {
            var town = TownyAPI.getInstance().getTown(player);
            return town == null ? null : town.getName();
        } catch (RuntimeException | LinkageError exception) {
            return null;
        }
    }

    private static Player randomPlayer(List<? extends Player> players) {
        return players.get(ThreadLocalRandom.current().nextInt(players.size()));
    }

    private boolean consumeScriptedCrazyTalk(UUID uuid, String message) {
        ScriptedCrazyTalk pending = scriptedCrazyTalk.get(uuid);
        if (pending == null) return false;
        if (pending.expiresAt() < System.currentTimeMillis()) {
            scriptedCrazyTalk.remove(uuid, pending);
            return false;
        }
        return pending.message().equals(message) && scriptedCrazyTalk.remove(uuid, pending);
    }

    private void showCollapseWarning(Player player, CollapseEffect effect) {
        LegacyComponentSerializer serializer = LegacyComponentSerializer.legacyAmpersand();
        String title = plugin.getLocaleMessage("mood_collapse_warning_title");
        String effectName = plugin.getLocaleMessage("mood_collapse_effect_" + effect.id);
        String subtitle = plugin.formatLocaleMessage("mood_collapse_warning_effect", effectName);
        player.showTitle(Title.title(
                serializer.deserialize(title),
                serializer.deserialize(subtitle),
                Title.Times.times(Duration.ofMillis(250), Duration.ofSeconds(4), Duration.ofMillis(500))));
    }

    private boolean randomizeFaith(Player player) {
        WDEresident resident = plugin.getResidentManager().getResident(player.getUniqueId());
        if (resident == null) return false;
        ReligionManager religions = plugin.getReligionManager();
        IdeologyChurchManager churchManager = plugin.getIdeologyChurchManager();
        String current = resident.getReligionName();

        if (religions.getLedIdeology(player.getUniqueId()) != null
                && !religions.canLeaveLeadership(player.getUniqueId())) return false;
        if (churchManager != null && churchManager.isChurchHead(player.getUniqueId())) return false;

        FileConfiguration config = plugin.getIdeologyConfig();
        String defaultFaith = config == null ? "普世价值"
                : config.getString("mood.defaultCulture.name", "普世价值");
        List<String> eligibleFaiths = religions.getAllReligionNames().stream()
                .filter(name -> {
                    WDEreligion faith = religions.getReligion(name);
                    return faith != null && !faith.isPlayerExcommunicated(player.getUniqueId());
                })
                .toList();
        List<String> choices = faithChangeCandidates(
                eligibleFaiths, current, defaultFaith);
        if (choices.isEmpty()) return false;

        String selected = choices.get(ThreadLocalRandom.current().nextInt(choices.size()));
        resident.setReligionName(selected);
        resident.setReligionChosen(true);
        plugin.getResidentManager().saveResidents();
        religions.onResidentIdeologyChanged(player.getUniqueId());
        if (churchManager != null) churchManager.onResidentIdeologyChanged(player.getUniqueId());
        return true;
    }

    static List<String> faithChangeCandidates(List<String> faithNames, String currentFaith,
                                              String defaultFaith) {
        List<String> candidates = new ArrayList<>();
        for (String name : faithNames) {
            if (name == null || name.isBlank()
                    || name.trim().equalsIgnoreCase(currentFaith == null ? "" : currentFaith.trim())
                    || isDefaultFaithName(name, defaultFaith)) {
                continue;
            }
            candidates.add(name);
        }
        return List.copyOf(candidates);
    }

    static boolean isDefaultFaithName(String faithName, String configuredDefaultFaith) {
        if (faithName == null || faithName.isBlank()) return false;
        String normalized = faithName.trim().toLowerCase(Locale.ROOT);
        return normalized.equals("普世价值")
                || configuredDefaultFaith != null && !configuredDefaultFaith.isBlank()
                && normalized.equals(configuredDefaultFaith.trim().toLowerCase(Locale.ROOT));
    }

    private void endCollapse(UUID uuid) {
        Player player = Bukkit.getPlayer(uuid);
        WDEresident resident = plugin.getResidentManager().getResident(uuid);
        if (resident == null || resident.getActiveCollapseId().isBlank()) {
            CollapseEffect runningEffect = active.get(uuid);
            cancelRuntimeTasks(uuid);
            active.remove(uuid);
            if (runningEffect == CollapseEffect.SELF_DOUBT) {
                clearSelfDoubtWeakness(uuid, player);
            }
            if (runningEffect == CollapseEffect.NO_LIGHT_LONGING) {
                clearLightLongingDebuffs(uuid, player);
            }
            if (runningEffect == CollapseEffect.NERVOUS_VOMITING) {
                clearNervousVomiting(uuid, player);
            }
            return;
        }
        CollapseEffect effect = CollapseEffect.fromId(resident.getActiveCollapseId());
        if (effect == CollapseEffect.NO_LIGHT_LONGING) {
            clearLightLongingDebuffs(uuid, player);
        }
        if (effect == CollapseEffect.WILD_OUTBURST
                && (player == null || !isInventoryEmpty(player))) {
            long expiresAt = System.currentTimeMillis()
                    + getWildOutburstDurationSeconds() * 1000L;
            resident.setActiveCollapse(effect.id, expiresAt);
            plugin.getResidentManager().saveResident(resident);
            if (player == null) {
                cancelRuntimeTasks(uuid);
                active.remove(uuid);
            } else {
                active.put(uuid, effect);
                startRuntimeEffect(player, effect, expiresAt, false);
            }
            return;
        }

        cancelRuntimeTasks(uuid);
        active.remove(uuid);
        if (hasBlindnessEffect(effect) && player != null) {
            player.removePotionEffect(PotionEffectType.BLINDNESS);
        }
        if (effect == CollapseEffect.SELF_DOUBT) {
            clearSelfDoubtWeakness(uuid, player);
        }
        if (effect == CollapseEffect.NO_LIGHT_LONGING) {
            clearLightLongingDebuffs(uuid, player);
        }
        if (effect == CollapseEffect.NERVOUS_VOMITING) {
            clearNervousVomiting(uuid, player);
        }
        boolean manuallyTriggered = resident.hasFlag(MANUAL_COLLAPSE_FLAG);
        resident.clearActiveCollapse();
        resident.removeFlag(MANUAL_COLLAPSE_FLAG);
        boolean dehumanizedByCollapse = effect == CollapseEffect.HUMANITY_COLLAPSE;
        if (dehumanizedByCollapse) {
            resident.setDehumanized(true);
            if (plugin.getNonhumanizationMoodManager() != null) {
                plugin.getNonhumanizationMoodManager().refreshResident(uuid);
            }
            if (player != null && plugin.getInspirationManager() != null) {
                plugin.getInspirationManager().clearStretchInspiration(player);
            }
        }
        var config = plugin.getIdeologyConfig();
        int releaseBonus = config == null ? 40
                : Math.max(0, Math.min(100, config.getInt("mood.collapse.release.moodBonus", 40)));
        int releaseMinutes = config == null ? 30
                : Math.max(1, Math.min(1440,
                        config.getInt("mood.collapse.release.durationMinutes", 30)));
        if (!dehumanizedByCollapse && releaseBonus > 0 && (player == null || !player.isOp() || manuallyTriggered)) {
            long releaseExpiresAt = System.currentTimeMillis() + releaseMinutes * 60_000L;
            resident.addMoodChange("relief", releaseBonus, releaseExpiresAt);
        }
        plugin.getResidentManager().saveResident(resident);
    }

    private void dropWildOutburstItem(UUID uuid) {
        if (!isActive(uuid, CollapseEffect.WILD_OUTBURST)) return;
        Player player = Bukkit.getPlayer(uuid);
        if (player == null || !player.isOnline()) return;
        if (!dropNextInventoryStack(player)) endCollapse(uuid);
    }

    private boolean dropNextInventoryStack(Player player) {
        for (int slot = 0; slot < 42; slot++) {
            ItemStack stack = getInventorySlot(player, slot);
            if (stack == null || stack.getType().isAir() || stack.getAmount() <= 0) continue;

            ItemStack original = stack.clone();
            Item droppedItem = player.getWorld().dropItemNaturally(
                    player.getLocation(), original.clone());
            PlayerDropItemEvent event = new PlayerDropItemEvent(player, droppedItem);
            Bukkit.getPluginManager().callEvent(event);
            if (event.isCancelled() || !droppedItem.isValid()
                    || !original.equals(getInventorySlot(player, slot))) {
                droppedItem.remove();
                return true;
            }
            clearInventorySlot(player, slot);
            return true;
        }
        return false;
    }

    private static boolean isInventoryEmpty(Player player) {
        for (int slot = 0; slot < 42; slot++) {
            ItemStack stack = getInventorySlot(player, slot);
            if (stack != null && !stack.getType().isAir() && stack.getAmount() > 0) return false;
        }
        return true;
    }

    private static ItemStack getInventorySlot(Player player, int slot) {
        PlayerInventory inventory = player.getInventory();
        if (slot < 36) return inventory.getItem(slot);
        if (slot < 40) return inventory.getArmorContents()[slot - 36];
        if (slot == 40) return inventory.getItemInOffHand();
        return player.getOpenInventory().getCursor();
    }

    private static void clearInventorySlot(Player player, int slot) {
        PlayerInventory inventory = player.getInventory();
        if (slot < 36) {
            inventory.setItem(slot, null);
        } else if (slot < 40) {
            ItemStack[] armor = inventory.getArmorContents();
            armor[slot - 36] = null;
            inventory.setArmorContents(armor);
        } else if (slot == 40) {
            inventory.setItemInOffHand(null);
        } else {
            player.getOpenInventory().setCursor(null);
        }
    }

    private long getWildOutburstDurationSeconds() {
        var config = plugin.getIdeologyConfig();
        return config == null ? 86_400L
                : Math.max(1L, Math.min(86_400L,
                        config.getLong("mood.collapse.effects.wildOutburst.durationSeconds", 86_400L)));
    }

    private long getWildOutburstDropIntervalTicks() {
        var config = plugin.getIdeologyConfig();
        return config == null ? 10L
                : Math.max(1L, Math.min(1200L,
                        config.getLong("mood.collapse.effects.wildOutburst.dropIntervalTicks", 10L)));
    }

    private boolean isInventoryLocked(Player player) {
        CollapseEffect effect = active.get(player.getUniqueId());
        return effect == CollapseEffect.CATATONIC_STUPOR || effect == CollapseEffect.WILD_OUTBURST
                || effect == CollapseEffect.OVEREATING;
    }

    private void trackTask(UUID uuid, BukkitTask task) {
        tasks.computeIfAbsent(uuid, ignored -> new ArrayList<>()).add(task);
    }

    private void cancelRuntimeTasks(UUID uuid) {
        if (active.get(uuid) == CollapseEffect.OVEREATING) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) player.clearActiveItem();
        }
        if (active.get(uuid) == CollapseEffect.PHOTOPHOBIA) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) player.setFireTicks(0);
        }
        if (active.get(uuid) == CollapseEffect.NO_LIGHT_LONGING) {
            clearLightLongingDebuffs(uuid, Bukkit.getPlayer(uuid));
        }
        nextBingeEatAt.remove(uuid);
        clearArsonState(uuid);
        if (active.get(uuid) == CollapseEffect.DARK_VISION) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) player.stopSound(Sound.ENTITY_GHAST_AMBIENT);
        }
        List<BukkitTask> playerTasks = tasks.remove(uuid);
        if (playerTasks != null) playerTasks.forEach(BukkitTask::cancel);
        scriptedCrazyTalk.remove(uuid);
        restoreWanderMovement(uuid, Bukkit.getPlayer(uuid));
    }

    private void playGhastSound(UUID uuid) {
        if (!isActive(uuid, CollapseEffect.DARK_VISION)) return;
        Player player = Bukkit.getPlayer(uuid);
        if (player == null || !player.isOnline()) return;
        var config = plugin.getIdeologyConfig();
        String path = "mood.collapse.effects.darkVision.";
        float volume = config == null ? 1.0F
                : (float) Math.max(0.0, Math.min(4.0, config.getDouble(path + "soundVolume", 1.0)));
        float pitch = config == null ? 0.8F
                : (float) Math.max(0.5, Math.min(2.0, config.getDouble(path + "soundPitch", 0.8)));
        player.playSound(player.getLocation(), Sound.ENTITY_GHAST_AMBIENT, volume, pitch);
    }

    private void restoreWanderMovement(UUID uuid, Player player) {
        Float previousWalkSpeed = previousWalkSpeeds.remove(uuid);
        wanderStates.remove(uuid);
        if (player != null && previousWalkSpeed != null) {
            player.setWalkSpeed(previousWalkSpeed);
            stopHorizontalMovement(player);
        }
    }

    private boolean isActive(UUID uuid, CollapseEffect effect) {
        return active.get(uuid) == effect;
    }

    private boolean isEnabled(CollapseEffect effect) {
        var config = plugin.getIdeologyConfig();
        String path = "mood.collapse.effects." + effect.configKey + ".enabled";
        return config == null || config.getBoolean(path, true);
    }

    private boolean hasActiveCollapse(UUID uuid) {
        return active.containsKey(uuid);
    }

    private boolean isCatatonic(Player player) {
        return isActive(player.getUniqueId(), CollapseEffect.CATATONIC_STUPOR);
    }

    private boolean isMovementLocked(Player player) {
        CollapseEffect effect = active.get(player.getUniqueId());
        return effect == CollapseEffect.SAD_WANDER || effect == CollapseEffect.CATATONIC_STUPOR
                || effect == CollapseEffect.ARSON && arsonTntTargets.containsKey(player.getUniqueId());
    }

    private boolean hasPositionChanged(PlayerMoveEvent event) {
        return event.getFrom().getX() != event.getTo().getX()
                || event.getFrom().getY() != event.getTo().getY()
                || event.getFrom().getZ() != event.getTo().getZ()
                || event.getFrom().getYaw() != event.getTo().getYaw()
                || event.getFrom().getPitch() != event.getTo().getPitch();
    }
}
