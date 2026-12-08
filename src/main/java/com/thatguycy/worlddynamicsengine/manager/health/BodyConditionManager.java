package com.thatguycy.worlddynamicsengine.manager.health;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.api.health.DiseaseBehavior;
import com.thatguycy.worlddynamicsengine.api.health.DiseaseBehaviorRegistry;
import com.thatguycy.worlddynamicsengine.api.health.DiseaseContext;
import com.thatguycy.worlddynamicsengine.model.DiseaseStatus;
import com.thatguycy.worlddynamicsengine.model.WDEresident;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

/** 管理玩家身体状况、疾病定义和周期性疾病数值更新。 */
public final class BodyConditionManager implements Listener, DiseaseBehaviorRegistry {
    private static final long MINUTE_TICKS = 20L * 60L;
    private static final long BEHAVIOR_TICKS = 20L;
    private static final int STAGE_EFFECT_DURATION_TICKS = 40;
    private static final Pattern DISEASE_ID_PATTERN = Pattern.compile("[a-z0-9_-]+");
    private static final String SCAR_DISEASE_ID = "scar";
    private static final String SCAR_MAX_HEALTH_MODIFIER = "scar_max_health_reduction";

    private final WorldDynamicsEngine plugin;
    private final Set<UUID> diseaseResidents = new HashSet<>();
    private final Set<String> unknownPotionEffects = new HashSet<>();
    private final Map<String, Map<Plugin, DiseaseBehavior>> registeredBehaviors = new LinkedHashMap<>();
    private Map<String, DiseaseDefinition> definitions = Map.of();
    private double foodBonusPerPoint = 2.5D;
    private double saturationBonusPerPoint = 2.5D;
    private double armorPenaltyPerPoint = 2.5D;
    private BukkitTask updateTask;
    private BukkitTask behaviorTask;

    public BodyConditionManager(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        reloadDefinitions();
        rebuildDiseaseResidents();
        for (Player player : Bukkit.getOnlinePlayers()) refreshScarHealthModifier(player);
        updateTask = Bukkit.getScheduler().runTaskTimer(
                plugin, this::advanceDiseaseResidents, MINUTE_TICKS, MINUTE_TICKS);
        behaviorTask = Bukkit.getScheduler().runTaskTimer(
                plugin, this::updateActiveDiseaseBehaviors, BEHAVIOR_TICKS, BEHAVIOR_TICKS);
    }

    public void stop() {
        if (updateTask != null) {
            updateTask.cancel();
            updateTask = null;
        }
        if (behaviorTask != null) {
            behaviorTask.cancel();
            behaviorTask = null;
        }
        for (Player player : Bukkit.getOnlinePlayers()) removeScarHealthModifier(player);
    }

    @Override
    public boolean registerBehavior(Plugin owner, String diseaseId, DiseaseBehavior behavior) {
        requireMainThread();
        String normalizedId = normalizeDiseaseId(diseaseId);
        if (owner == null || behavior == null || normalizedId.isBlank()) return false;
        Map<Plugin, DiseaseBehavior> owners = registeredBehaviors.computeIfAbsent(
                normalizedId, ignored -> new LinkedHashMap<>());
        if (owners.containsKey(owner)) return false;
        owners.put(owner, behavior);
        return true;
    }

    @Override
    public boolean unregisterBehavior(Plugin owner, String diseaseId) {
        requireMainThread();
        String normalizedId = normalizeDiseaseId(diseaseId);
        if (owner == null || normalizedId.isBlank()) return false;
        Map<Plugin, DiseaseBehavior> owners = registeredBehaviors.get(normalizedId);
        if (owners == null || owners.remove(owner) == null) return false;
        if (owners.isEmpty()) registeredBehaviors.remove(normalizedId);
        return true;
    }

    @Override
    public List<String> registeredDiseaseIds() {
        requireMainThread();
        return registeredBehaviors.keySet().stream().sorted().toList();
    }

    private static String normalizeDiseaseId(String diseaseId) {
        if (diseaseId == null) return "";
        String normalized = diseaseId.trim().toLowerCase(Locale.ROOT);
        return DISEASE_ID_PATTERN.matcher(normalized).matches() ? normalized : "";
    }

    private static void requireMainThread() {
        if (!Bukkit.isPrimaryThread()) {
            throw new IllegalStateException("Disease behaviors must be registered on the server thread.");
        }
    }

    public void reloadDefinitions() {
        loadHealthSettings();
        File directory = new File(plugin.getDataFolder(), "config/health/diseases");
        if (!directory.exists() && !directory.mkdirs()) {
            plugin.getLogger().warning("Could not create disease configuration directory: " + directory);
        }
        for (String diseaseFile : List.of("malaria.yml", "scar.yml")) {
            File bundledFile = new File(directory, diseaseFile);
            if (!bundledFile.exists()) {
                plugin.saveResource("config/health/diseases/" + diseaseFile, false);
            }
        }

        File[] files = directory.listFiles(file -> file.isFile()
                && file.getName().toLowerCase(Locale.ROOT).endsWith(".yml"));
        if (files == null) {
            definitions = Map.of();
            return;
        }
        java.util.Arrays.sort(files, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
        Map<String, DiseaseDefinition> loaded = new LinkedHashMap<>();
        for (File file : files) {
            String diseaseId = file.getName().substring(0, file.getName().length() - 4)
                    .trim().toLowerCase(Locale.ROOT);
            DiseaseDefinition definition = loadDefinition(diseaseId, file);
            if (definition != null) loaded.put(diseaseId, definition);
        }
        definitions = Map.copyOf(loaded);
        for (Player player : Bukkit.getOnlinePlayers()) refreshScarHealthModifier(player);
    }

    private void loadHealthSettings() {
        File directory = new File(plugin.getDataFolder(), "config/health");
        if (!directory.exists() && !directory.mkdirs()) {
            plugin.getLogger().warning("Could not create health configuration directory: " + directory);
        }
        File settingsFile = new File(directory, "settings.yml");
        if (!settingsFile.exists()) {
            plugin.saveResource("config/health/settings.yml", false);
        }
        YamlConfiguration config = YamlConfiguration.loadConfiguration(settingsFile);
        foodBonusPerPoint = configuredNonNegative(
                config.getDouble("treatmentEfficiency.foodBonusPerHungerPoint", 2.5D), 2.5D);
        saturationBonusPerPoint = configuredNonNegative(
                config.getDouble("treatmentEfficiency.saturationBonusPerPoint", 2.5D), 2.5D);
        armorPenaltyPerPoint = configuredNonNegative(
                config.getDouble("treatmentEfficiency.armorPenaltyPerPoint", 2.5D), 2.5D);
    }

    private static double configuredNonNegative(double value, double fallback) {
        return Double.isFinite(value) ? Math.max(0.0D, value) : fallback;
    }

    private DiseaseDefinition loadDefinition(String diseaseId, File file) {
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        if (diseaseId.equals("malaria")) {
            mergeMissingMalariaDefaults(config);
        }
        if (!config.getBoolean("enabled", true)) return null;

        Map<String, String> names = Map.of(
                "zh_cn", configuredText(config, "name.zh_cn", diseaseId),
                "en", configuredText(config, "name.en", diseaseId));
        List<DiseaseDefinition.Stage> stages = new ArrayList<>();
        ConfigurationSection stageSection = config.getConfigurationSection("stages");
        if (stageSection != null) {
            for (String stageId : stageSection.getKeys(false)) {
                String path = "stages." + stageId + ".";
                double minimum = finite(config.getDouble(path + "minimumSeverity", Double.NaN));
                double maximum = finite(config.getDouble(path + "maximumSeverity", Double.NaN));
                if (Double.isNaN(minimum) || Double.isNaN(maximum) || minimum > maximum) {
                    plugin.getLogger().warning("Invalid disease stage range for "
                            + diseaseId + ":" + stageId);
                    continue;
                }
                stages.add(new DiseaseDefinition.Stage(stageId, Map.of(
                        "zh_cn", configuredText(config, path + "name.zh_cn", stageId),
                        "en", configuredText(config, path + "name.en", stageId)),
                        minimum, maximum, loadStageEffects(config, path)));
            }
        }
        if (stages.isEmpty()) {
            plugin.getLogger().warning("Disease " + diseaseId + " has no valid severity stages.");
        }

        return new DiseaseDefinition(
                diseaseId,
                names,
                config.getDouble("initial.severity", 1.0D),
                config.getDouble("initial.immunity", 0.0D),
                config.getDouble("progression.severityPerMinute", 0.14D),
                config.getDouble("progression.immunityPerMinute", 0.1D),
                config.getDouble("progression.severityRecoveryPerMinute", 2.0D),
                config.getDouble("treatment.maximumEfficiency", 50.0D),
                configuredNonNegative(config.getDouble(
                        "treatment.foodBonusPerHungerPoint", foodBonusPerPoint), foodBonusPerPoint),
                configuredNonNegative(config.getDouble(
                        "treatment.saturationBonusPerPoint", saturationBonusPerPoint),
                        saturationBonusPerPoint),
                configuredNonNegative(config.getDouble(
                        "treatment.armorPenaltyPerPoint", armorPenaltyPerPoint), armorPenaltyPerPoint),
                config.getDouble("healthEffects.maximumHealthReductionPercentAt100Severity", 0.0D),
                true,
                stages);
    }

    private void mergeMissingMalariaDefaults(YamlConfiguration config) {
        try (InputStream resource = plugin.getResource("config/health/diseases/malaria.yml")) {
            if (resource == null) return;
            YamlConfiguration defaults = YamlConfiguration.loadConfiguration(
                    new InputStreamReader(resource, StandardCharsets.UTF_8));
            String recoveryPath = "progression.severityRecoveryPerMinute";
            if (!config.contains(recoveryPath)) {
                config.set(recoveryPath, defaults.getDouble(recoveryPath, 2.0D));
            }
            ConfigurationSection defaultStages = defaults.getConfigurationSection("stages");
            if (defaultStages == null) return;
            for (String stageId : defaultStages.getKeys(false)) {
                String effectsPath = "stages." + stageId + ".effects";
                if (!config.contains(effectsPath) && defaults.contains(effectsPath)) {
                    config.set(effectsPath, defaults.get(effectsPath));
                }
            }
        } catch (java.io.IOException exception) {
            plugin.getLogger().warning("Could not load bundled malaria defaults: "
                    + exception.getMessage());
        }
    }

    private List<DiseaseDefinition.StageEffect> loadStageEffects(
            YamlConfiguration config, String stagePath) {
        List<DiseaseDefinition.StageEffect> effects = new ArrayList<>();
        for (Map<?, ?> entry : config.getMapList(stagePath + "effects")) {
            Object rawType = entry.get("type");
            if (rawType == null || rawType.toString().isBlank()) continue;
            Object rawAmplifier = entry.get("amplifier");
            int amplifier = rawAmplifier instanceof Number number
                    ? number.intValue() : 0;
            effects.add(new DiseaseDefinition.StageEffect(rawType.toString(), amplifier));
        }
        return List.copyOf(effects);
    }

    private static String configuredText(YamlConfiguration config, String path, String fallback) {
        String value = config.getString(path);
        return value == null || value.isBlank() ? fallback : value;
    }

    private static double finite(double value) {
        return Double.isFinite(value) ? value : Double.NaN;
    }

    private void rebuildDiseaseResidents() {
        diseaseResidents.clear();
        if (plugin.getResidentManager() == null) return;
        for (WDEresident resident : plugin.getResidentManager().getAllResidents()) {
            if (!resident.getDiseases().isEmpty()) diseaseResidents.add(resident.getUserUUID());
        }
    }

    public List<String> getDiseaseIds() {
        return definitions.keySet().stream().sorted().toList();
    }

    public DiseaseDefinition getDefinition(String diseaseId) {
        if (diseaseId == null) return null;
        return definitions.get(diseaseId.trim().toLowerCase(Locale.ROOT));
    }

    public boolean addDisease(UUID residentUuid, String diseaseId) {
        DiseaseDefinition definition = getDefinition(diseaseId);
        if (residentUuid == null || definition == null || plugin.getResidentManager() == null) return false;
        WDEresident resident = plugin.getResidentManager().getResident(residentUuid);
        Player player = Bukkit.getPlayer(residentUuid);
        if (resident == null) {
            if (player == null) return false;
            resident = plugin.getResidentManager().getOrCreateResident(
                    residentUuid, player.getName());
        }
        double treatmentEfficiency = player == null ? definition.maximumTreatmentEfficiency()
                : treatmentEfficiency(player, definition);
        if (!resident.addDiseaseStatus(definition.id(), definition.initialSeverity(),
                definition.initialImmunity(), treatmentEfficiency)) {
            return false;
        }
        diseaseResidents.add(residentUuid);
        plugin.getResidentManager().saveResident(resident);
        if (player != null) refreshScarHealthModifier(player, resident);
        return true;
    }

    public boolean addScarSeverity(UUID residentUuid, double severityIncrease) {
        if (residentUuid == null || !Double.isFinite(severityIncrease) || severityIncrease <= 0.0D
                || plugin.getResidentManager() == null) {
            return false;
        }
        DiseaseDefinition definition = getDefinition(SCAR_DISEASE_ID);
        if (definition == null) return false;

        WDEresident resident = plugin.getResidentManager().getResident(residentUuid);
        Player player = Bukkit.getPlayer(residentUuid);
        if (resident == null) {
            if (player == null) return false;
            resident = plugin.getResidentManager().getOrCreateResident(
                    residentUuid, player.getName());
        }

        DiseaseStatus current = resident.getDiseaseStatus(SCAR_DISEASE_ID);
        double currentSeverity = current == null ? 0.0D : current.severity();
        double nextSeverity = DiseaseProgression.increaseSeverity(currentSeverity, severityIncrease);
        if (nextSeverity <= currentSeverity) return false;

        boolean updated;
        if (current == null) {
            updated = resident.addDiseaseStatus(SCAR_DISEASE_ID, nextSeverity, 0.0D,
                    definition.maximumTreatmentEfficiency());
        } else {
            updated = resident.updateDiseaseStatus(SCAR_DISEASE_ID, nextSeverity,
                    current.immunity(), current.treatmentEfficiency());
        }
        if (!updated) return false;

        diseaseResidents.add(residentUuid);
        plugin.getResidentManager().saveResident(resident);
        if (player != null) refreshScarHealthModifier(player, resident);
        return true;
    }

    public boolean removeDisease(UUID residentUuid, String diseaseId) {
        if (residentUuid == null || diseaseId == null || plugin.getResidentManager() == null) {
            return false;
        }
        WDEresident resident = plugin.getResidentManager().getResident(residentUuid);
        if (resident == null) return false;
        DiseaseStatus previous = resident.getDiseaseStatus(diseaseId);
        if (previous == null || !resident.removeDiseaseStatus(diseaseId)) return false;
        if (resident.getDiseases().isEmpty()) diseaseResidents.remove(residentUuid);
        plugin.getResidentManager().saveResident(resident);
        refreshScarHealthModifier(Bukkit.getPlayer(residentUuid), resident);
        notifyDiseaseCured(residentUuid, Bukkit.getPlayer(residentUuid),
                diseaseId.trim().toLowerCase(Locale.ROOT), previous);
        return true;
    }

    public List<DiseaseDisplay> getDiseaseDisplay(Player player) {
        if (player == null || plugin.getResidentManager() == null) return List.of();
        WDEresident resident = plugin.getResidentManager().getResident(player.getUniqueId());
        if (resident == null) return List.of();

        List<DiseaseDisplay> result = new ArrayList<>();
        for (Map.Entry<String, DiseaseStatus> entry : resident.getDiseases().entrySet()) {
            DiseaseDefinition definition = definitions.get(entry.getKey());
            if (definition == null) continue;
            DiseaseStatus status = entry.getValue();
            double efficiency = treatmentEfficiency(player, definition);
            result.add(new DiseaseDisplay(
                    definition.id(),
                    definition.displayName(player.getLocale()),
                    definition.stageName(status.severity(), player.getLocale()),
                    status.severity(),
                    status.immunity(),
                    efficiency,
                    definition.maximumHealthReductionPercent(status.severity())));
        }
        result.sort(Comparator.comparing(DiseaseDisplay::diseaseId));
        return List.copyOf(result);
    }

    public List<SpecialStatusDisplay> getSpecialStatusDisplay(Player player) {
        if (player == null || plugin.getResidentManager() == null) return List.of();
        WDEresident resident = plugin.getResidentManager().getResident(player.getUniqueId());
        if (resident == null) return List.of();

        List<SpecialStatusDisplay> result = new ArrayList<>();
        if (resident.isDehumanized()) {
            result.add(new SpecialStatusDisplay("dehumanized", "", 0.0D, 0.0D));
        }
        var potionManager = plugin.getPotionDoctrineManager();
        var alchemy = potionManager == null ? null
                : potionManager.getDependencyStatus(resident, System.currentTimeMillis());
        if (alchemy != null) {
            result.add(new SpecialStatusDisplay("alchemy_dependency", alchemy.stageId(),
                    alchemy.dependencyPercent(), alchemy.satisfaction()));
        }
        return List.copyOf(result);
    }

    private void advanceDiseaseResidents() {
        if (plugin.getResidentManager() == null) return;
        for (UUID residentUuid : List.copyOf(diseaseResidents)) {
            WDEresident resident = plugin.getResidentManager().getResident(residentUuid);
            if (resident == null || resident.getDiseases().isEmpty()) {
                diseaseResidents.remove(residentUuid);
                continue;
            }
            Player player = Bukkit.getPlayer(residentUuid);
            boolean changed = false;
            for (Map.Entry<String, DiseaseStatus> entry : resident.getDiseases().entrySet()) {
                DiseaseDefinition definition = definitions.get(entry.getKey());
                if (definition == null) continue;
                double efficiency = player == null ? entry.getValue().treatmentEfficiency()
                        : treatmentEfficiency(player, definition);
                DiseaseStatus next = DiseaseProgression.advance(entry.getValue(),
                        definition.severityGrowthPerMinute(),
                        definition.immunityGrowthPerMinute(), efficiency,
                        definition.severityRecoveryPerMinute());
                if (next.severity() <= 0.0D && next.immunity() >= 100.0D) {
                    resident.removeDiseaseStatus(entry.getKey());
                    notifyDiseaseCured(residentUuid, player, entry.getKey(), next);
                    changed = true;
                } else {
                    changed |= resident.updateDiseaseStatus(
                            entry.getKey(), next.severity(), next.immunity(),
                            next.treatmentEfficiency());
                }
            }
            if (changed) plugin.getResidentManager().saveResident(resident);
            if (resident.getDiseases().isEmpty()) diseaseResidents.remove(residentUuid);
        }
    }

    private void updateActiveDiseaseBehaviors() {
        if (plugin.getResidentManager() == null) return;
        for (UUID residentUuid : List.copyOf(diseaseResidents)) {
            Player player = Bukkit.getPlayer(residentUuid);
            if (player == null) continue;
            WDEresident resident = plugin.getResidentManager().getResident(residentUuid);
            if (resident == null) continue;
            refreshScarHealthModifier(player, resident);

            for (Map.Entry<String, DiseaseStatus> entry : resident.getDiseases().entrySet()) {
                DiseaseDefinition definition = definitions.get(entry.getKey());
                if (definition == null) continue;
                DiseaseStatus status = entry.getValue();
                String stageId = definition.stageId(status.severity());
                applyConfiguredEffects(player, definition, status.severity());
                DiseaseContext context = new DiseaseContext(
                        residentUuid, player, definition.id(), status.severity(), status.immunity(),
                        treatmentEfficiency(player, definition), stageId);
                Map<Plugin, DiseaseBehavior> behaviors = registeredBehaviors.get(entry.getKey());
                if (behaviors == null) continue;
                for (Map.Entry<Plugin, DiseaseBehavior> behaviorEntry
                        : Map.copyOf(behaviors).entrySet()) {
                    Plugin owner = behaviorEntry.getKey();
                    if (!owner.isEnabled()) continue;
                    try {
                        behaviorEntry.getValue().onUpdate(context);
                    } catch (RuntimeException exception) {
                        plugin.getLogger().warning("Disease behavior from "
                                + owner.getName() + " failed for " + definition.id()
                                + ": " + exception.getMessage());
                        unregisterBehavior(owner, definition.id());
                    }
                }
            }
        }
    }

    private void applyConfiguredEffects(Player player, DiseaseDefinition definition, double severity) {
        for (DiseaseDefinition.StageEffect configuredEffect : definition.effectsAt(severity)) {
            PotionEffectType type = resolvePotionEffectType(configuredEffect.type());
            if (type == null) {
                String key = definition.id() + ":" + configuredEffect.type();
                if (unknownPotionEffects.add(key)) {
                    plugin.getLogger().warning("Unknown potion effect " + configuredEffect.type()
                            + " in disease " + definition.id());
                }
                continue;
            }
            player.addPotionEffect(new PotionEffect(type, STAGE_EFFECT_DURATION_TICKS,
                    configuredEffect.amplifier(), false, true, true));
        }
    }

    private void refreshScarHealthModifier(Player player) {
        if (player == null) return;
        WDEresident resident = plugin.getResidentManager() == null ? null
                : plugin.getResidentManager().getResident(player.getUniqueId());
        if (resident == null) removeScarHealthModifier(player);
        else refreshScarHealthModifier(player, resident);
    }

    private void refreshScarHealthModifier(Player player, WDEresident resident) {
        if (player == null) return;
        AttributeInstance maximumHealth = player.getAttribute(Attribute.MAX_HEALTH);
        if (maximumHealth == null) return;

        NamespacedKey key = new NamespacedKey(plugin, SCAR_MAX_HEALTH_MODIFIER);
        DiseaseStatus scar = resident.getDiseaseStatus(SCAR_DISEASE_ID);
        DiseaseDefinition definition = definitions.get(SCAR_DISEASE_ID);
        double reductionPercent = scar == null || definition == null
                ? 0.0D : definition.maximumHealthReductionPercent(scar.severity());
        double modifierAmount = -reductionPercent / 100.0D;
        AttributeModifier current = maximumHealth.getModifier(key);
        if (current != null
                && current.getOperation() == AttributeModifier.Operation.MULTIPLY_SCALAR_1
                && Math.abs(current.getAmount() - modifierAmount) < 1.0e-9D) {
            return;
        }

        if (current != null) maximumHealth.removeModifier(current);
        if (modifierAmount < 0.0D) {
            maximumHealth.addTransientModifier(new AttributeModifier(
                    key, modifierAmount, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        }
        if (player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
    }

    private void removeScarHealthModifier(Player player) {
        if (player == null) return;
        AttributeInstance maximumHealth = player.getAttribute(Attribute.MAX_HEALTH);
        if (maximumHealth == null) return;
        NamespacedKey key = new NamespacedKey(plugin, SCAR_MAX_HEALTH_MODIFIER);
        AttributeModifier modifier = maximumHealth.getModifier(key);
        if (modifier != null) maximumHealth.removeModifier(modifier);
        if (player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
    }

    private static PotionEffectType resolvePotionEffectType(String configuredType) {
        if (configuredType == null || configuredType.isBlank()) return null;
        String normalized = configuredType.trim().toLowerCase(Locale.ROOT);
        NamespacedKey key = normalized.contains(":")
                ? NamespacedKey.fromString(normalized) : NamespacedKey.minecraft(normalized);
        return key == null ? null : Registry.EFFECT.get(key);
    }

    private void notifyDiseaseCured(UUID residentUuid, Player player,
                                    String diseaseId, DiseaseStatus previous) {
        if (previous == null) return;
        String normalizedId = normalizeDiseaseId(diseaseId);
        Map<Plugin, DiseaseBehavior> behaviors = registeredBehaviors.get(normalizedId);
        if (behaviors == null) return;
        DiseaseStatus curedStatus = new DiseaseStatus(
                0.0D, previous.immunity(), previous.treatmentEfficiency());
        DiseaseContext context = new DiseaseContext(residentUuid, player, normalizedId,
                curedStatus.severity(), curedStatus.immunity(),
                curedStatus.treatmentEfficiency(), "cured");
        for (Map.Entry<Plugin, DiseaseBehavior> entry : Map.copyOf(behaviors).entrySet()) {
            if (!entry.getKey().isEnabled()) continue;
            try {
                entry.getValue().onCure(context);
            } catch (RuntimeException exception) {
                plugin.getLogger().warning("Disease cure behavior from "
                        + entry.getKey().getName() + " failed for " + normalizedId
                        + ": " + exception.getMessage());
            }
        }
    }

    private double treatmentEfficiency(Player player, DiseaseDefinition definition) {
        var armorAttribute = player.getAttribute(Attribute.ARMOR);
        double armor = armorAttribute == null ? 0.0D : armorAttribute.getValue();
        return DiseaseProgression.treatmentEfficiency(
                player.getHealth(), player.getMaxHealth(), definition.maximumTreatmentEfficiency(),
                player.getFoodLevel(), player.getSaturation(), armor,
                definition.foodBonusPerHungerPoint(),
                definition.saturationBonusPerPoint(),
                definition.armorPenaltyPerPoint());
    }

    private void refreshTreatmentEfficiency(Player player) {
        if (player == null || plugin.getResidentManager() == null) return;
        WDEresident resident = plugin.getResidentManager().getResident(player.getUniqueId());
        if (resident == null) return;
        boolean changed = false;
        for (Map.Entry<String, DiseaseStatus> entry : resident.getDiseases().entrySet()) {
            DiseaseDefinition definition = definitions.get(entry.getKey());
            if (definition == null) continue;
            DiseaseStatus status = entry.getValue();
            double efficiency = treatmentEfficiency(player, definition);
            changed |= resident.updateDiseaseStatus(entry.getKey(),
                    status.severity(), status.immunity(), efficiency);
        }
        if (changed) plugin.getResidentManager().saveResident(resident);
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        refreshTreatmentEfficiency(event.getPlayer());
        refreshScarHealthModifier(event.getPlayer());
    }

    @EventHandler
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        Bukkit.getScheduler().runTask(plugin,
                () -> refreshScarHealthModifier(event.getPlayer()));
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        removeScarHealthModifier(event.getPlayer());
        refreshTreatmentEfficiency(event.getPlayer());
    }

    @EventHandler
    public void onPluginDisable(PluginDisableEvent event) {
        Plugin owner = event.getPlugin();
        registeredBehaviors.values().forEach(behaviors -> behaviors.remove(owner));
        registeredBehaviors.entrySet().removeIf(entry -> entry.getValue().isEmpty());
    }

    /** 玩家当前一项疾病的本地化展示数据。 */
    public record DiseaseDisplay(String diseaseId, String diseaseName, String stageName,
                                 double severity, double immunity, double treatmentEfficiency,
                                 double maximumHealthReductionPercent) {
        public DiseaseDisplay(String diseaseId, String diseaseName, String stageName,
                              double severity, double immunity, double treatmentEfficiency) {
            this(diseaseId, diseaseName, stageName, severity, immunity, treatmentEfficiency, 0.0D);
        }
    }

    /** 身体状况页面中与常规疾病分开展示的特殊状态。 */
    public record SpecialStatusDisplay(String type, String stageId,
                                       double primaryValue, double secondaryValue) {
    }
}
