package com.thatguycy.worlddynamicsengine.manager.health;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.model.DiseaseStatus;
import com.thatguycy.worlddynamicsengine.model.WDEresident;
import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;

/** 管理玩家身体状况、疾病定义和周期性疾病数值更新。 */
public final class BodyConditionManager implements Listener {
    private static final long MINUTE_TICKS = 20L * 60L;

    private final WorldDynamicsEngine plugin;
    private final Set<UUID> diseaseResidents = new HashSet<>();
    private Map<String, DiseaseDefinition> definitions = Map.of();
    private BukkitTask updateTask;

    public BodyConditionManager(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        reloadDefinitions();
        rebuildDiseaseResidents();
        updateTask = Bukkit.getScheduler().runTaskTimer(
                plugin, this::advanceDiseaseResidents, MINUTE_TICKS, MINUTE_TICKS);
    }

    public void stop() {
        if (updateTask != null) {
            updateTask.cancel();
            updateTask = null;
        }
    }

    public void reloadDefinitions() {
        File directory = new File(plugin.getDataFolder(), "config/health/diseases");
        if (!directory.exists() && !directory.mkdirs()) {
            plugin.getLogger().warning("Could not create disease configuration directory: " + directory);
        }
        File malariaFile = new File(directory, "malaria.yml");
        if (!malariaFile.exists()) {
            plugin.saveResource("config/health/diseases/malaria.yml", false);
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
    }

    private DiseaseDefinition loadDefinition(String diseaseId, File file) {
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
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
                        minimum, maximum));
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
                config.getDouble("treatment.maximumEfficiency", 50.0D),
                true,
                stages);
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
        return true;
    }

    public boolean removeDisease(UUID residentUuid, String diseaseId) {
        if (residentUuid == null || diseaseId == null || plugin.getResidentManager() == null) {
            return false;
        }
        WDEresident resident = plugin.getResidentManager().getResident(residentUuid);
        if (resident == null || !resident.removeDiseaseStatus(diseaseId)) return false;
        if (resident.getDiseases().isEmpty()) diseaseResidents.remove(residentUuid);
        plugin.getResidentManager().saveResident(resident);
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
                    efficiency));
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
                        definition.immunityGrowthPerMinute(), efficiency);
                changed |= resident.updateDiseaseStatus(
                        entry.getKey(), next.severity(), next.immunity(),
                        next.treatmentEfficiency());
            }
            if (changed) plugin.getResidentManager().saveResident(resident);
        }
    }

    private double treatmentEfficiency(Player player, DiseaseDefinition definition) {
        return DiseaseProgression.treatmentEfficiency(
                player.getHealth(), player.getMaxHealth(), definition.maximumTreatmentEfficiency());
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
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        refreshTreatmentEfficiency(event.getPlayer());
    }

    /** 玩家当前一项疾病的本地化展示数据。 */
    public record DiseaseDisplay(String diseaseId, String diseaseName, String stageName,
                                 double severity, double immunity, double treatmentEfficiency) {
    }

    /** 身体状况页面中与常规疾病分开展示的特殊状态。 */
    public record SpecialStatusDisplay(String type, String stageId,
                                       double primaryValue, double secondaryValue) {
    }
}
