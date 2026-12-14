package com.thatguycy.worlddynamicsengine;

import java.io.File;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import java.util.logging.Logger;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import com.thatguycy.worlddynamicsengine.manager.economy.EconomyBridge;
import com.thatguycy.worlddynamicsengine.tools.ToolsConfiguration;
import com.thatguycy.worlddynamicsengine.tools.ToolsLegacyXmlMigrator;

/** 负责配置文件管理、磁盘重载、默认值修复及旧版配置迁移。 */
final class PluginConfiguration {
    private final ConfigurationFiles files;
    private final Supplier<FileConfiguration> rootConfig;
    private final Runnable saveRoot;
    private final Supplier<Logger> logger;
    private ToolsConfiguration toolsConfiguration;
    private boolean toolsYamlConfigExistedBeforeLoad;
    private boolean townSpawnSettingExistedInToolsYaml;
    private boolean resourcesEnsured;
    private boolean toolsYamlWasPresentBeforeResourceExport;

    PluginConfiguration(JavaPlugin plugin) {
        this(plugin::getDataFolder, plugin::getConfig, plugin::saveConfig, plugin::saveResource, plugin::getLogger);
    }

    PluginConfiguration(Supplier<File> dataFolder, Supplier<FileConfiguration> rootConfig, Runnable saveRoot,
                        BiConsumer<String, Boolean> exportResource, Supplier<Logger> logger) {
        this.files = new ConfigurationFiles(dataFolder, exportResource, logger);
        this.rootConfig = rootConfig;
        this.saveRoot = saveRoot;
        this.logger = logger;
    }

    /**
     * 保存插件运行期间使用的功能开关和运行时配置状态。
     */
    record RuntimeFlags(boolean govEnabled, boolean orgEnabled, boolean armyEnabled,
                        boolean religionEnabled, int nationOrgLimit, String userLang) {}

    void loadAndMigrate() {
        loadModuleConfigs();
        migrateLegacyToolsXml();
        migrateLegacyTownSpawnRequirement();
        ensureToolsYamlDefaults();
        toolsConfiguration = ToolsConfiguration.load(toolsYamlConfig);
        toolsYamlConfigExistedBeforeLoad = true;
        townSpawnSettingExistedInToolsYaml = true;
        toolsYamlWasPresentBeforeResourceExport = true;
        migrateLegacyConfigIfNeeded();
        if (getConfig().contains("framework")) {
            getConfig().set("framework", null);
            saveConfig();
        }
        ensureNationGovernmentDefaults();
        migrateDefaultPrices();
    }

    private FileConfiguration getConfig() { return rootConfig.get(); }
    private Logger getLogger() { return logger.get(); }
    private void saveConfig() { saveRoot.run(); }

    private void migrateLegacyTownSpawnRequirement() {
        String legacyPath = "townSpawn.requirePriorVisit";
        if (townConfig == null || !townConfig.contains(legacyPath)) return;
        boolean required = townConfig.getBoolean(legacyPath, true);
        String toolsPath = "town-spawn.require-prior-visit";
        if (!toolsYamlConfigExistedBeforeLoad || !townSpawnSettingExistedInToolsYaml) {
            toolsYamlConfig.set(toolsPath, required);
            files.save(toolsYamlConfig, toolsYamlConfigFile);
        }
        townConfig.set(legacyPath, null);
        ConfigurationSection townSpawn = townConfig.getConfigurationSection("townSpawn");
        if (townSpawn != null && townSpawn.getKeys(false).isEmpty()) {
            townConfig.set("townSpawn", null);
        }
        files.save(townConfig, townConfigFile);
    }

    private void migrateLegacyToolsXml() {
        boolean changed = ToolsLegacyXmlMigrator.migrate(
                files.resolve("config/tools.xml"),
                toolsYamlConfig,
                !toolsYamlConfigExistedBeforeLoad,
                getLogger());
        if (changed) files.save(toolsYamlConfig, toolsYamlConfigFile);
    }

    ToolsConfiguration getToolsConfiguration() {
        return toolsConfiguration == null ? ToolsConfiguration.load(null)
                : toolsConfiguration;
    }

    private String defaultEconomyCurrency;
    private Map<String, BigDecimal> currencyExchangeRates = new LinkedHashMap<>();
    private EconomyBridge.Charge diplomacyVisitCostNeutralNoneCharge;
    private EconomyBridge.Charge diplomacyVisitCostFriendlyCharge;
    private EconomyBridge.Charge diplomacyFormCostTradeCharge;
    private EconomyBridge.Charge orgFormationCostCharge;
    private EconomyBridge.Charge orgMaintenanceCostCharge;
    private EconomyBridge.Charge religionCreationCostCharge;
    private EconomyBridge.Charge religionPlayerConversionCostCharge;
    private EconomyBridge.Charge religionTownConversionCostCharge;
    private EconomyBridge.Charge religionNationConversionCostCharge;
    private EconomyBridge.Charge religionForcedPlayerConversionCostCharge;
    private EconomyBridge.Charge religionForcedTownConversionCostCharge;

    private File townConfigFile;
    private File nationConfigFile;
    private File organizationConfigFile;
    private File warConfigFile;
    private File ideologyConfigFile;
    private File backgroundConfigFile;
    private File backgroundStagesConfigFile;
    private File dropsConfigFile;
    private File honorsConfigFile;
    private File toolsYamlConfigFile;
    private FileConfiguration townConfig;
    private FileConfiguration nationConfig;
    private FileConfiguration organizationConfig;
    private FileConfiguration warConfig;
    private FileConfiguration ideologyConfig;
    private FileConfiguration backgroundConfig;
    private FileConfiguration backgroundStagesConfig;
    private FileConfiguration dropsConfig;
    private FileConfiguration honorsConfig;
    private FileConfiguration toolsYamlConfig;
    private long organizationMaintenanceIntervalHours;
    void ensureResources() {
        toolsYamlWasPresentBeforeResourceExport =
                files.resolve("config/tools.yml").isFile();
        resourcesEnsured = true;
        files.ensureResources();
    }

    RuntimeFlags readConfigSettings() {
        boolean govEnabled = getConfig().getBoolean("govEnabled", true);
        boolean orgEnabled = getConfig().getBoolean("orgEnabled", true);
        boolean armyEnabled = getConfig().getBoolean("armyEnabled", true);
        boolean religionEnabled = ideologyConfig != null && ideologyConfig.getBoolean("religionEnabled", true);
        currencyExchangeRates = loadExchangeRates();
        defaultEconomyCurrency = resolveDefaultEconomyCurrency();
diplomacyVisitCostNeutralNoneCharge = readCharge(getConfig(), "economy.charges.diplomacyVisitNeutralNone", "diplomacyVisitCostNeutralNone", "default", "250.00");
        diplomacyVisitCostFriendlyCharge = readCharge(getConfig(), "economy.charges.diplomacyVisitFriendly", "diplomacyVisitCostFriendly", "default", "187.50");
        diplomacyFormCostTradeCharge = readCharge(getConfig(), "economy.charges.diplomacyFormTrade", "diplomacyFormCostTrade", "default", "250.00");
        religionCreationCostCharge = readCharge(ideologyConfig, "economy.charges.religionCreation", "religionCreationCost", "default", "1250.00");
        religionPlayerConversionCostCharge = readCharge(ideologyConfig, "economy.charges.religionPlayerConversion", "religionPlayerConversionCost", "default", "750.00");
        religionTownConversionCostCharge = readCharge(ideologyConfig, "economy.charges.religionTownConversion", "religionTownConversionCost", "default", "500.00");
        religionNationConversionCostCharge = readCharge(ideologyConfig, "economy.charges.religionNationConversion", "religionNationConversionCost", "default", "750.00");
        religionForcedPlayerConversionCostCharge = readCharge(ideologyConfig, "economy.charges.religionForcedPlayerConversion", "religionForcedPlayerConversionCost", "default", "1250.00");
        religionForcedTownConversionCostCharge = readCharge(ideologyConfig, "economy.charges.religionForcedTownConversion", "religionForcedTownConversionCost", "default", "500.00");
        orgFormationCostCharge = readCharge(organizationConfig, "economy.charges.orgFormation", "orgFormationCost", "default", "6250.00");
        orgMaintenanceCostCharge = readCharge(organizationConfig, "economy.charges.orgMaintenance", "orgMaintenanceCost", "default", "0.00");
        int nationOrgLimit;
        if (organizationConfig != null) {
            boolean organizationConfigChanged = false;
            if (!organizationConfig.contains("economy.maintenance.intervalHours")
                    && organizationConfig.contains("economy.maintenance.intervalMinutes")) {
                long legacyMinutes = Math.max(0L, organizationConfig.getLong("economy.maintenance.intervalMinutes", 1440L));
                long migratedHours = legacyMinutes <= 0L ? 0L : Math.max(1L, (legacyMinutes + 59L) / 60L);
                organizationConfig.set("economy.maintenance.intervalHours", migratedHours);
                organizationConfig.set("economy.maintenance.intervalMinutes", null);
                organizationConfigChanged = true;
            }
            organizationMaintenanceIntervalHours = Math.max(0L, organizationConfig.getLong("economy.maintenance.intervalHours", 24L));
            if (!organizationConfig.contains("nationOrgLimit") && organizationConfig.contains("residentOrgLimit")) {
                organizationConfig.set("nationOrgLimit", organizationConfig.getInt("residentOrgLimit", -1));
                organizationConfig.set("residentOrgLimit", null);
                organizationConfigChanged = true;
            }
            if (!organizationConfig.contains("sovereignEmpire.subjectControl.intervalHours")) {
                organizationConfig.set("sovereignEmpire.subjectControl.intervalHours", 24L);
                organizationConfigChanged = true;
            }
            if (!organizationConfig.contains("sovereignEmpire.subjectControl.defaultSuppression")) {
                organizationConfig.set("sovereignEmpire.subjectControl.defaultSuppression", 50);
                organizationConfigChanged = true;
            }
            if (!organizationConfig.contains("sovereignEmpire.subjectControl.suppressionDecrease")) {
                organizationConfig.set("sovereignEmpire.subjectControl.suppressionDecrease", 10);
                organizationConfigChanged = true;
            }
            if (!organizationConfig.contains("sovereignEmpire.subjectControl.suppressionIncrease")) {
                organizationConfig.set("sovereignEmpire.subjectControl.suppressionIncrease", 10);
                organizationConfigChanged = true;
            }
            if (!organizationConfig.contains("sovereignEmpire.subjectControl.forcedLeaderChangeSuppressionReduction")) {
                organizationConfig.set("sovereignEmpire.subjectControl.forcedLeaderChangeSuppressionReduction", 50);
                organizationConfigChanged = true;
            }
            if (!organizationConfig.contains("sovereignEmpire.subjectControl.forcedTributeSuppressionReduction")) {
                organizationConfig.set("sovereignEmpire.subjectControl.forcedTributeSuppressionReduction", 30);
                organizationConfigChanged = true;
            }
            if (!organizationConfig.contains("sovereignEmpire.subjectControl.autonomyPromotionResetSuppression")) {
                organizationConfig.set("sovereignEmpire.subjectControl.autonomyPromotionResetSuppression", 90);
                organizationConfigChanged = true;
            }
            if (!organizationConfig.contains("sovereignEmpire.subjectControl.autonomyDemotionResetSuppression")) {
                organizationConfig.set("sovereignEmpire.subjectControl.autonomyDemotionResetSuppression", 10);
                organizationConfigChanged = true;
            }
            if (!organizationConfig.contains("sovereignEmpire.subjectControl.taxCaps.dominion.fixed")) {
                organizationConfig.set("sovereignEmpire.subjectControl.taxCaps.dominion.fixed", 5000.0D);
                organizationConfigChanged = true;
            }
            if (!organizationConfig.contains("sovereignEmpire.subjectControl.taxCaps.protectorate.fixed")) {
                organizationConfig.set("sovereignEmpire.subjectControl.taxCaps.protectorate.fixed", 3000.0D);
                organizationConfigChanged = true;
            }
            if (!organizationConfig.contains("sovereignEmpire.subjectControl.taxCaps.puppet.fixed")) {
                organizationConfig.set("sovereignEmpire.subjectControl.taxCaps.puppet.fixed", 1500.0D);
                organizationConfigChanged = true;
            }
            for (String tier : List.of("dominion", "protectorate", "puppet")) {
                String obsoletePath = "sovereignEmpire.subjectControl.taxCaps." + tier + ".wealthPercentage";
                if (organizationConfig.contains(obsoletePath)) {
                    organizationConfig.set(obsoletePath, null);
                    organizationConfigChanged = true;
                }
            }
            if (!organizationConfig.contains("sovereignEmpire.subjectControl.autonomyUpgradeCost.amount")) {
                organizationConfig.set("sovereignEmpire.subjectControl.autonomyUpgradeCost.amount", "2500.00");
                organizationConfigChanged = true;
            }
            if (!organizationConfig.contains("sovereignEmpire.subjectControl.autonomyUpgradeCost.currency")) {
                organizationConfig.set("sovereignEmpire.subjectControl.autonomyUpgradeCost.currency", "default");
                organizationConfigChanged = true;
            }
            if (!organizationConfig.contains("sovereignEmpire.tribute.enabled")) {
                organizationConfig.set("sovereignEmpire.tribute.enabled", true);
                organizationConfigChanged = true;
            }
            if (!organizationConfig.contains("sovereignEmpire.tribute.intervalHours")) {
                organizationConfig.set("sovereignEmpire.tribute.intervalHours", 24L);
                organizationConfigChanged = true;
            }
            if (!organizationConfig.contains("sovereignEmpire.tribute.amount")) {
                organizationConfig.set("sovereignEmpire.tribute.amount", "0.00");
                organizationConfigChanged = true;
            }
            if (!organizationConfig.contains("sovereignEmpire.tribute.currency")) {
                organizationConfig.set("sovereignEmpire.tribute.currency", "default");
                organizationConfigChanged = true;
            }
            if (!organizationConfig.contains("sovereignEmpire.warParticipation.checkIntervalSeconds")) {
                organizationConfig.set("sovereignEmpire.warParticipation.checkIntervalSeconds", 180L);
                organizationConfigChanged = true;
            }
            if (!organizationConfig.contains("sovereignEmpire.warParticipation.commanderRadius")) {
                organizationConfig.set("sovereignEmpire.warParticipation.commanderRadius", 200.0D);
                organizationConfigChanged = true;
            }
            if (!organizationConfig.contains("sovereignEmpire.forcedTribute.byTier.dominion.amount")) {
                organizationConfig.set("sovereignEmpire.forcedTribute.byTier.dominion.amount", "1000.00");
                organizationConfigChanged = true;
            }
            if (!organizationConfig.contains("sovereignEmpire.forcedTribute.byTier.dominion.currency")) {
                organizationConfig.set("sovereignEmpire.forcedTribute.byTier.dominion.currency", "default");
                organizationConfigChanged = true;
            }
            if (!organizationConfig.contains("sovereignEmpire.forcedTribute.byTier.protectorate.amount")) {
                organizationConfig.set("sovereignEmpire.forcedTribute.byTier.protectorate.amount", "2000.00");
                organizationConfigChanged = true;
            }
            if (!organizationConfig.contains("sovereignEmpire.forcedTribute.byTier.protectorate.currency")) {
                organizationConfig.set("sovereignEmpire.forcedTribute.byTier.protectorate.currency", "default");
                organizationConfigChanged = true;
            }
            if (!organizationConfig.contains("sovereignEmpire.forcedTribute.byTier.puppet.amount")) {
                organizationConfig.set("sovereignEmpire.forcedTribute.byTier.puppet.amount", "3000.00");
                organizationConfigChanged = true;
            }
            if (!organizationConfig.contains("sovereignEmpire.forcedTribute.byTier.puppet.currency")) {
                organizationConfig.set("sovereignEmpire.forcedTribute.byTier.puppet.currency", "default");
                organizationConfigChanged = true;
            }
            if (!organizationConfig.contains("ideologicalAlliance.peaceTreaty.sameReligionClauseCostMultiplier")) {
                organizationConfig.set("ideologicalAlliance.peaceTreaty.sameReligionClauseCostMultiplier", 1.50D);
                organizationConfigChanged = true;
            }
            if (!organizationConfig.contains("ideologicalAlliance.peaceTreaty.hereticClauseCostMultiplier")) {
                organizationConfig.set("ideologicalAlliance.peaceTreaty.hereticClauseCostMultiplier", 0.75D);
                organizationConfigChanged = true;
            }
            if (organizationConfigChanged) {
                files.save(organizationConfig, organizationConfigFile);
            }
            nationOrgLimit = organizationConfig.getInt("nationOrgLimit", -1);
        } else {
            organizationMaintenanceIntervalHours = 24L;
            nationOrgLimit = -1;
        }
        if (warConfig != null) {
            boolean warConfigChanged = false;
            if (organizationConfig != null && organizationConfig.contains("peaceTreaty")) {
                if (!warConfig.contains("peaceTreaty")) {
                    warConfig.set("peaceTreaty", organizationConfig.get("peaceTreaty"));
                    warConfigChanged = true;
                }
                organizationConfig.set("peaceTreaty", null);
                files.save(organizationConfig, organizationConfigFile);
            }
            if (!warConfig.contains("peaceTreaty.maxProposalPoints")) {
                warConfig.set("peaceTreaty.maxProposalPoints", 100);
                warConfigChanged = true;
            }
            if (!warConfig.contains("peaceTreaty.clauses.reparations.pointsPerPercent")) {
                warConfig.set("peaceTreaty.clauses.reparations.pointsPerPercent", 1);
                warConfigChanged = true;
            }
            if (!warConfig.contains("peaceTreaty.clauses.reparations.maxPercent")) {
                warConfig.set("peaceTreaty.clauses.reparations.maxPercent", 20);
                warConfigChanged = true;
            }
            if (!warConfig.contains("peaceTreaty.clauses.forceConversionPoints")) {
                warConfig.set("peaceTreaty.clauses.forceConversionPoints", 15);
                warConfigChanged = true;
            }
            if (!warConfig.contains("peaceTreaty.clauses.transferTownPoints")) {
                warConfig.set("peaceTreaty.clauses.transferTownPoints", 20);
                warConfigChanged = true;
            }
            if (!warConfig.contains("peaceTreaty.clauses.dissolveAlliancePoints")) {
                warConfig.set("peaceTreaty.clauses.dissolveAlliancePoints", 30);
                warConfigChanged = true;
            }
            if (!warConfig.contains("peaceTreaty.clauses.expelFromAlliancePoints")) {
                warConfig.set("peaceTreaty.clauses.expelFromAlliancePoints", 15);
                warConfigChanged = true;
            }
            if (!warConfig.contains("peaceTreaty.clauses.liberateSubjectPoints")) {
                warConfig.set("peaceTreaty.clauses.liberateSubjectPoints", 25);
                warConfigChanged = true;
            }
            if (!warConfig.contains("peaceTreaty.clauses.unconditionalPassagePoints")) {
                warConfig.set("peaceTreaty.clauses.unconditionalPassagePoints", 10);
                warConfigChanged = true;
            }
            if (!warConfig.contains("peaceTreaty.clauses.humiliatePoints")) {
                warConfig.set("peaceTreaty.clauses.humiliatePoints", 5);
                warConfigChanged = true;
            }
            if (!warConfig.contains("peaceTreaty.clauses.lootCapitalPoints")) {
                warConfig.set("peaceTreaty.clauses.lootCapitalPoints", 20);
                warConfigChanged = true;
            }
            if (!warConfig.contains("peaceTreaty.clauses.tributePoints")) {
                warConfig.set("peaceTreaty.clauses.tributePoints", 25);
                warConfigChanged = true;
            }
            if (!warConfig.contains("peaceTreaty.clauses.allowIndependencePoints")) {
                warConfig.set("peaceTreaty.clauses.allowIndependencePoints", 40);
                warConfigChanged = true;
            }
            if (!warConfig.contains("peaceTreaty.clauses.forceVassalizePoints")) {
                warConfig.set("peaceTreaty.clauses.forceVassalizePoints", 60);
                warConfigChanged = true;
            }
            for (var entry : java.util.Map.<String, Object>of(
                    "reasons.reconquest.minimumDays", 7,
                    "reasons.reconquest.clock", "REAL_TIME",
                    "reasons.reconquest.world", "world").entrySet()) {
                if (!warConfig.contains(entry.getKey())) {
                    warConfig.set(entry.getKey(), entry.getValue());
                    warConfigChanged = true;
                }
            }
            for (var entry : java.util.Map.<String, Object>of(
                    "warGoals.controlThresholdPercent", 75.0D,
                    "warGoals.holdSeconds", 1800L,
                    "warGoals.progressCheckSeconds", 5L,
                    "warGoals.dominancePopulationMultiplier", 1.0D,
                    "warGoals.defenderIndependenceScoreDifference", 40.0D,
                    "warGoals.clauses.forceDemocracyPoints", 60,
                    "warGoals.clauses.dissolveThreatOrganizationPoints", 70,
                    "warGoals.regimeLock.durationDays", 100L,
                    "warGoals.regimeLock.clock", "REAL_TIME",
                    "warGoals.regimeLock.world", "world").entrySet()) {
                if (!warConfig.contains(entry.getKey())) {
                    warConfig.set(entry.getKey(), entry.getValue());
                    warConfigChanged = true;
                }
            }
            if (warConfig.contains("peaceTreaty.tribute.taxRatePercent")) {
                warConfig.set("peaceTreaty.tribute.taxRatePercent", null);
                warConfigChanged = true;
            }
            if (!warConfig.contains("scoring.killPoints")) {
                warConfig.set("scoring.killPoints", warConfig.get("scoring.military.killPoints", 1.0D));
                warConfigChanged = true;
            }
            if (warConfig.contains("scoring.military")) {
                warConfig.set("scoring.military", null);
                warConfigChanged = true;
            }
            if (!warConfig.contains("scoring.cycleSeconds")) {
                warConfig.set("scoring.cycleSeconds", organizationConfig.getLong("sovereignEmpire.independenceWar.cycleSeconds", 300L));
                warConfigChanged = true;
            }
            if (!warConfig.contains("scoring.defenderRespawnLockSeconds")) {
                warConfig.set("scoring.defenderRespawnLockSeconds",
                        organizationConfig.getInt("sovereignEmpire.independenceWar.respawnLockSeconds", 30));
                warConfigChanged = true;
            }
            for (String old : List.of("cycleSeconds", "rebelKillPoints", "empireKillPoints",
                    "rebelCyclePoints", "empireCyclePoints", "respawnLockSeconds")) {
                String path = "sovereignEmpire.independenceWar." + old;
                if (organizationConfig.contains(path)) {
                    organizationConfig.set(path, null);
                    files.save(organizationConfig, organizationConfigFile);
                }
            }
            if (organizationConfig.contains("sovereignEmpire.independenceWar")) {
                organizationConfig.set("sovereignEmpire.independenceWar", null);
                files.save(organizationConfig, organizationConfigFile);
            }
            if (!warConfig.contains("truce.baseHours")) {
                warConfig.set("truce.baseHours", 24L);
                warConfigChanged = true;
            }
            if (!warConfig.contains("truce.maxAdditionalHours")) {
                warConfig.set("truce.maxAdditionalHours", 168L);
                warConfigChanged = true;
            }
            Map<String, Object> seasonsDefaults = Map.of(
                    "enabled", false, "world", "world", "baseDays", 1L, "maxAdditionalDays", 7L);
            for (var entry : seasonsDefaults.entrySet()) {
                String path = "truce.realisticSeasons." + entry.getKey();
                if (!warConfig.contains(path)) {
                    warConfig.set(path, entry.getValue());
                    warConfigChanged = true;
                }
            }
            if (warConfigChanged) {
                files.save(warConfig, warConfigFile);
            }
        }
        if (townConfig != null) {
            boolean townConfigChanged = false;
            if (!townConfig.contains("allowRegularWarParticipation")) {
                townConfig.set("allowRegularWarParticipation", false);
                townConfigChanged = true;
            }
            if (townConfigChanged) files.save(townConfig, townConfigFile);
        }
        boolean historyChanged = false;
        for (var entry : Map.<String, Object>of("history.enabled", false, "history.clock", "REAL_TIME",
                "history.world", "world").entrySet()) {
            if (!nationConfig.contains(entry.getKey())) {
                nationConfig.set(entry.getKey(), entry.getValue());
                historyChanged = true;
            }
        }
        if (historyChanged) files.save(nationConfig, nationConfigFile);
        boolean lettersChanged = false;
        for (var entry : Map.<String, Object>of("diplomacy.letters.cost.amount", "25.00",
                "diplomacy.letters.cost.currency", "default").entrySet()) {
            if (!getConfig().contains(entry.getKey())) {
                getConfig().set(entry.getKey(), entry.getValue());
                lettersChanged = true;
            }
        }
        if (lettersChanged) saveConfig();
        String userLang = getConfig().getString("locale", "zh_cn");
        return new RuntimeFlags(govEnabled, orgEnabled, armyEnabled, religionEnabled, nationOrgLimit, userLang);
    }

    void migrateLegacyDataFolderIfNeeded() {
        files.migrateLegacyDataFolderIfNeeded();
    }

    String buildStorageSignature() {
        return String.join("|",
                getConfig().getString("storage.type", "sqlite"),
                getConfig().getString("storage.sqlite.file", "data/worlddynamics-engine.db"),
                getConfig().getString("storage.mysql.host", "127.0.0.1"),
                String.valueOf(getConfig().getInt("storage.mysql.port", 3306)),
                getConfig().getString("storage.mysql.database", "worlddynamics_engine"),
                getConfig().getString("storage.mysql.username", "root"),
                getConfig().getString("storage.mysql.parameters", "useSSL=false&characterEncoding=utf8&serverTimezone=UTC"));
    }

    private void loadModuleConfigs() {
        nationConfigFile = files.resolve("config/political/nation.yml");
        townConfigFile = files.resolve("config/political/town.yml");
        organizationConfigFile = files.resolve("config/political/organization.yml");
        warConfigFile = files.resolve("config/political/war.yml");
        ideologyConfigFile = files.resolve("config/culture/settings.yml");
        backgroundConfigFile = files.resolve("config/background/definitions.yml");
        backgroundStagesConfigFile = files.resolve("config/background/stages.yml");
        dropsConfigFile = files.resolve("config/gameplay/drops.yml");
        honorsConfigFile = files.resolve("config/gameplay/honors.yml");
        toolsYamlConfigFile = files.resolve("config/tools.yml");
        toolsYamlConfigExistedBeforeLoad = resourcesEnsured
                ? toolsYamlWasPresentBeforeResourceExport
                : toolsYamlConfigFile.isFile();
        nationConfig = files.load(nationConfigFile);
        townConfig = files.load(townConfigFile);
        ensureRallyDefaults(nationConfig, nationConfigFile, "250.00", "62.50");
        ensureRallyDefaults(townConfig, townConfigFile, "100.00", "25.00");
        ensureTownHistoryDefaults();
        ensureTownWealthDefaults();
        organizationConfig = files.load(organizationConfigFile);
        warConfig = files.load(warConfigFile);
        ideologyConfig = files.loadCultureConfig(ideologyConfigFile);
        backgroundConfig = files.load(backgroundConfigFile);
        backgroundStagesConfig = files.load(backgroundStagesConfigFile);
        dropsConfig = files.load(dropsConfigFile);
        honorsConfig = files.load(honorsConfigFile);
        toolsYamlConfig = files.load(toolsYamlConfigFile);
        townSpawnSettingExistedInToolsYaml =
                toolsYamlConfigExistedBeforeLoad
                        && toolsYamlConfig.contains("town-spawn.require-prior-visit");
    }

    void saveModuleConfigs() {
        files.save(nationConfig, nationConfigFile);
        files.save(townConfig, townConfigFile);
        files.save(organizationConfig, organizationConfigFile);
        files.save(warConfig, warConfigFile);
        files.saveCultureConfig(ideologyConfig, ideologyConfigFile);
        files.save(backgroundConfig, backgroundConfigFile);
        files.save(backgroundStagesConfig, backgroundStagesConfigFile);
        files.save(dropsConfig, dropsConfigFile);
        files.save(honorsConfig, honorsConfigFile);
        files.save(toolsYamlConfig, toolsYamlConfigFile);
    }

    private void ensureToolsYamlDefaults() {
        if (toolsYamlConfig == null) return;
        boolean changed = false;
        if (!toolsYamlConfig.contains("town-spawn.require-prior-visit")) {
            toolsYamlConfig.set("town-spawn.require-prior-visit", true);
            changed = true;
        }
        if (!toolsYamlConfig.contains("enchantment-book-filter.enabled")) {
            toolsYamlConfig.set("enchantment-book-filter.enabled", false);
            changed = true;
        }
        if (!toolsYamlConfig.contains("enchantment-book-filter.blocked-enchantments")) {
            toolsYamlConfig.set("enchantment-book-filter.blocked-enchantments",
                    List.of("minecraft:mending"));
            changed = true;
        }
        if (!toolsYamlConfig.contains("villager-enchantment-trades.enabled")) {
            toolsYamlConfig.set("villager-enchantment-trades.enabled", true);
            changed = true;
        }
        if (!toolsYamlConfig.contains("villager-enchantment-trades.blocked-enchantments")) {
            toolsYamlConfig.set("villager-enchantment-trades.blocked-enchantments",
                    List.of("minecraft:mending"));
            changed = true;
        }
        Map<String, Double> defaultSpearMultipliers = Map.of(
                "HORSE", 1.5D,
                "MULE", 1.5D,
                "DONKEY", 1.5D,
                "PHANTOM", 1.5D,
                "PLAYER", 0.8D);
        if (!toolsYamlConfig.contains("spear-damage.enabled")) {
            toolsYamlConfig.set("spear-damage.enabled", true);
            changed = true;
        }
        for (var entry : defaultSpearMultipliers.entrySet()) {
            String path = "spear-damage.multipliers." + entry.getKey();
            if (toolsYamlConfig.contains(path)) continue;
            toolsYamlConfig.set(path, entry.getValue());
            changed = true;
        }
        if (changed) files.save(toolsYamlConfig, toolsYamlConfigFile);
    }

    private void ensureNationGovernmentDefaults() {
        boolean changed = false;
        if (nationConfig.contains("validGovernmentTypes")) {
            nationConfig.set("validGovernmentTypes", null);
            changed = true;
        }
        Map<String, Object> defaults = new java.util.LinkedHashMap<>();
        defaults.put("government.parliament.minimumMembers", 3);
        defaults.put("government.parliament.maximumPopulationRatio", 0.2D);
        for (Map.Entry<String, Object> entry : defaults.entrySet()) {
            if (!nationConfig.contains(entry.getKey())) {
                nationConfig.set(entry.getKey(), entry.getValue());
                changed = true;
            }
        }
        if (changed) {
            files.save(nationConfig, nationConfigFile);
        }
    }

    /**
     * 移除已迁入政体文件的内置职位席位旧配置。
     */
    void clearMigratedBuiltInGovernmentPositionLimits() {
        List<String> governments = List.of(
                "dictatorship", "democracy", "noble_council", "monarchic_parliament");
        for (String government : governments) {
            File governmentFile = files.resolve(
                    "config/political/governments/" + government + ".yml");
            if (!governmentFile.isFile()
                    || files.load(governmentFile).getInt("seatMigrationVersion", 0) < 1) {
                return;
            }
        }

        boolean changed = false;
        for (String government : governments) {
            changed |= clearLegacyGovernmentPositionLimitPath(government);
        }
        ConfigurationSection positions = nationConfig.getConfigurationSection("government.positions");
        if (positions != null && positions.getKeys(false).isEmpty()) {
            nationConfig.set("government.positions", null);
            changed = true;
        }
        if (changed) {
            files.save(nationConfig, nationConfigFile);
        }
    }

    /**
     * 移除已迁移至政体文件的单个政体旧席位配置。
     *
     * @param governmentId 政体 ID
     */
    void clearMigratedGovernmentPositionLimits(String governmentId) {
        if (governmentId == null
                || !governmentId.trim().matches("(?i)[a-z][a-z0-9_]{1,47}")) {
            return;
        }
        String normalizedId = governmentId.trim().toLowerCase(Locale.ROOT);
        File governmentFile = files.resolve(
                "config/political/governments/" + normalizedId + ".yml");
        if (!governmentFile.isFile()
                || files.load(governmentFile).getInt("seatMigrationVersion", 0) < 1) {
            return;
        }
        if (clearLegacyGovernmentPositionLimitPath(normalizedId)) {
            ConfigurationSection positions = nationConfig.getConfigurationSection("government.positions");
            if (positions != null && positions.getKeys(false).isEmpty()) {
                nationConfig.set("government.positions", null);
            }
            files.save(nationConfig, nationConfigFile);
        }
    }

    private boolean clearLegacyGovernmentPositionLimitPath(String governmentId) {
        String path = "government.positions." + governmentId;
        if (!nationConfig.contains(path)) {
            return false;
        }
        nationConfig.set(path, null);
        return true;
    }

    private void ensureRallyDefaults(FileConfiguration config, File file,
                                    String previousCost, String cost) {
        boolean changed = false;
        if (!config.contains("rally.enabled")) {
            config.set("rally.enabled", true);
            changed = true;
        }
        if (!config.contains("rally.cost")) {
            config.set("rally.cost", cost);
            changed = true;
        } else if (isAmount(config.getString("rally.cost"), previousCost)) {
            config.set("rally.cost", cost);
            changed = true;
        }
        if (changed) files.save(config, file);
    }

    private void ensureTownHistoryDefaults() {
        boolean changed = false;
        if (!townConfig.contains("history.enabled")) {
            townConfig.set("history.enabled", false);
            changed = true;
        }
        if (!townConfig.contains("history.clock")) {
            townConfig.set("history.clock", "REAL_TIME");
            changed = true;
        }
        if (!townConfig.contains("history.world")) {
            townConfig.set("history.world", "world");
            changed = true;
        }
        if (changed) files.save(townConfig, townConfigFile);
    }

    private void ensureTownWealthDefaults() {
        boolean changed = false;
        boolean upgradingWealthFormula = !townConfig.contains("wealth.population-value");
        if (!townConfig.contains("wealth.enabled")) {
            townConfig.set("wealth.enabled", true);
            changed = true;
        }
        if (!townConfig.contains("wealth.plot-value")) {
            townConfig.set("wealth.plot-value", "50.00");
            changed = true;
        } else {
            String plotValue = townConfig.getString("wealth.plot-value");
            if (isAmount(plotValue, "100.00")
                    || upgradingWealthFormula && isAmount(plotValue, "0.00")) {
                townConfig.set("wealth.plot-value", "50.00");
                changed = true;
            }
        }
        if (!townConfig.contains("wealth.population-value")) {
            townConfig.set("wealth.population-value", "1000.00");
            changed = true;
        }
        if (!townConfig.contains("wealth.refresh-interval-ticks")) {
            townConfig.set("wealth.refresh-interval-ticks", 6000L);
            changed = true;
        }
        if (changed) files.save(townConfig, townConfigFile);
    }

    private void migrateDefaultPrices() {
        boolean rootChanged = false;
        rootChanged |= migrateDefaultCharge(getConfig(),
                "economy.charges.diplomacyVisitNeutralNone.amount",
                "economy.charges.diplomacyVisitNeutralNone.currency", "250.00", "1000.00");
        rootChanged |= migrateDefaultCharge(getConfig(),
                "economy.charges.diplomacyVisitFriendly.amount",
                "economy.charges.diplomacyVisitFriendly.currency", "187.50", "750.00");
        rootChanged |= migrateDefaultCharge(getConfig(),
                "economy.charges.diplomacyFormTrade.amount",
                "economy.charges.diplomacyFormTrade.currency", "250.00", "1000.00", "10000.00");
        rootChanged |= migrateDefaultCharge(getConfig(),
                "diplomacy.letters.cost.amount",
                "diplomacy.letters.cost.currency", "25.00", "100.00");
        if (rootChanged) {
            saveConfig();
        }

        boolean organizationChanged = false;
        organizationChanged |= migrateDefaultCharge(organizationConfig,
                "economy.charges.orgFormation.amount", "economy.charges.orgFormation.currency",
                "6250.00", "25000.00");
        organizationChanged |= migrateDefaultCharge(organizationConfig,
                "economy.charges.orgMaintenance.amount", "economy.charges.orgMaintenance.currency",
                "125.00", "500.00");
        organizationChanged |= migrateDefaultCharge(organizationConfig,
                "sovereignEmpire.subjectControl.autonomyUpgradeCost.amount",
                "sovereignEmpire.subjectControl.autonomyUpgradeCost.currency", "2500.00", "10000.00");
        organizationChanged |= migrateDefaultCharge(organizationConfig,
                "sovereignEmpire.forcedTribute.byTier.dominion.amount",
                "sovereignEmpire.forcedTribute.byTier.dominion.currency", "1000.00", "4000.00");
        organizationChanged |= migrateDefaultCharge(organizationConfig,
                "sovereignEmpire.forcedTribute.byTier.protectorate.amount",
                "sovereignEmpire.forcedTribute.byTier.protectorate.currency", "2000.00", "8000.00");
        organizationChanged |= migrateDefaultCharge(organizationConfig,
                "sovereignEmpire.forcedTribute.byTier.puppet.amount",
                "sovereignEmpire.forcedTribute.byTier.puppet.currency", "3000.00", "12000.00");
        if (organizationChanged) {
            files.save(organizationConfig, organizationConfigFile);
        }

        boolean ideologyChanged = false;
        ideologyChanged |= migrateDefaultCharge(ideologyConfig,
                "rituals.creationCost", null, "2500.00", "10000.00");
        ideologyChanged |= migrateDefaultCharge(ideologyConfig,
                "economy.governance.appointCardinalCost", null, "125.00", "500.00");
        ideologyChanged |= migrateDefaultCharge(ideologyConfig,
                "economy.governance.revokeCardinalCost", null, "62.50", "250.00");
        ideologyChanged |= migrateDefaultCharge(ideologyConfig,
                "economy.governance.churchCreation.amount", "economy.governance.churchCreation.currency",
                "1250.00", "5000.00");
        ideologyChanged |= migrateDefaultCharge(ideologyConfig,
                "economy.charges.religionCreation.amount", "economy.charges.religionCreation.currency",
                "1250.00", "5000.00", "15000.00");
        ideologyChanged |= migrateDefaultCharge(ideologyConfig,
                "economy.charges.religionPlayerConversion.amount",
                "economy.charges.religionPlayerConversion.currency", "750.00", "3000.00");
        ideologyChanged |= migrateDefaultCharge(ideologyConfig,
                "economy.charges.religionTownConversion.amount",
                "economy.charges.religionTownConversion.currency", "500.00", "2000.00", "12000.00");
        ideologyChanged |= migrateDefaultCharge(ideologyConfig,
                "economy.charges.religionNationConversion.amount",
                "economy.charges.religionNationConversion.currency", "750.00", "3000.00", "30000.00");
        ideologyChanged |= migrateDefaultCharge(ideologyConfig,
                "economy.charges.religionForcedPlayerConversion.amount",
                "economy.charges.religionForcedPlayerConversion.currency", "1250.00", "5000.00");
        ideologyChanged |= migrateDefaultCharge(ideologyConfig,
                "economy.charges.religionForcedTownConversion.amount",
                "economy.charges.religionForcedTownConversion.currency", "500.00", "2000.00", "20000.00");
        if (ideologyChanged) {
            files.saveCultureConfig(ideologyConfig, ideologyConfigFile);
        }
    }

    private boolean migrateDefaultCharge(FileConfiguration config, String amountPath, String currencyPath,
                                         String updatedAmount, String... previousAmounts) {
        if (config == null || !config.contains(amountPath)) {
            return false;
        }
        String currency = currencyPath == null ? "default" : config.getString(currencyPath, "default");
        String primaryCurrency = primaryCurrency();
        boolean changed = false;
        if (currency != null && !currency.isBlank()
                && !"default".equalsIgnoreCase(currency)
                && !primaryCurrency.equals(currency)) {
            String amountText = config.getString(amountPath);
            if (amountText != null) {
                try {
                    BigDecimal amount = new BigDecimal(amountText);
                    Map<String, BigDecimal> rates = loadExchangeRates();
                    BigDecimal primaryRate = rates.getOrDefault(primaryCurrency, BigDecimal.ONE);
                    BigDecimal sourceRate = rates.getOrDefault(currency, primaryRate);
                    BigDecimal converted = amount.multiply(sourceRate)
                            .divide(primaryRate, 8, java.math.RoundingMode.HALF_UP)
                            .multiply(new BigDecimal("0.25"))
                            .setScale(2, java.math.RoundingMode.HALF_UP);
                    config.set(amountPath, converted.toPlainString());
                } catch (NumberFormatException exception) {
                    getLogger().warning("Could not convert invalid configured fee " + amountPath + ".");
                }
            } else {
                getLogger().warning("Could not convert invalid configured fee " + amountPath + ".");
            }
            changed = true;
        } else {
            String currentAmount = config.getString(amountPath);
            for (String previousAmount : previousAmounts) {
                if (isAmount(currentAmount, previousAmount)) {
                    config.set(amountPath, updatedAmount);
                    changed = true;
                    break;
                }
            }
        }
        if (currencyPath != null && !"default".equalsIgnoreCase(currency)) {
            config.set(currencyPath, "default");
            changed = true;
        }
        return changed;
    }

    private String primaryCurrency() {
        return loadExchangeRates().keySet().iterator().next();
    }

    private static boolean isAmount(String value, String expected) {
        if (value == null || expected == null) {
            return false;
        }
        try {
            return new BigDecimal(value.trim()).compareTo(new BigDecimal(expected)) == 0;
        } catch (NumberFormatException exception) {
            return false;
        }
    }

    private Map<String, BigDecimal> loadExchangeRates() {
        Map<String, BigDecimal> rates = new LinkedHashMap<>();
        String configuredDefaultCurrency = getConfig().getString("economy.defaultCurrency", "default");

        if (getConfig().isConfigurationSection("economy.exchangeRates")) {
            for (String key : getConfig().getConfigurationSection("economy.exchangeRates").getKeys(false)) {
                BigDecimal value = parseBigDecimal(String.valueOf(getConfig().get("economy.exchangeRates." + key, "1.0")), BigDecimal.ONE);
                if (value.compareTo(BigDecimal.ZERO) > 0) {
                    rates.put(key, value);
                }
            }
        }

        if (rates.isEmpty()) {
            rates.put(configuredDefaultCurrency, BigDecimal.ONE);
        } else {
            rates.putIfAbsent(configuredDefaultCurrency, BigDecimal.ONE);
        }
        return rates;
    }

    private String resolveDefaultEconomyCurrency() {
        String configuredDefaultCurrency = getConfig().getString("economy.defaultCurrency", "default");
        if (currencyExchangeRates.isEmpty()) {
            return configuredDefaultCurrency;
        }

        String firstConfiguredCurrency = currencyExchangeRates.keySet().iterator().next();
        if (!firstConfiguredCurrency.equals(configuredDefaultCurrency)) {
            getLogger().warning("economy.defaultCurrency (" + configuredDefaultCurrency + ") does not match the first economy.exchangeRates entry (" + firstConfiguredCurrency + "). Due to Towny/Vault compatibility, the first exchangeRates entry will be used as the runtime default currency.");
        }
        return firstConfiguredCurrency;
    }

    private EconomyBridge.Charge readCharge(FileConfiguration configuration, String sectionPath, String legacyAmountPath, String fallbackCurrency, String fallbackAmount) {
        if (configuration == null) {
            return new EconomyBridge.Charge(parseBigDecimal(fallbackAmount, BigDecimal.ZERO), fallbackCurrency);
        }

        String amountValue = configuration.isSet(sectionPath + ".amount")
                ? String.valueOf(configuration.get(sectionPath + ".amount"))
                : String.valueOf(configuration.get(legacyAmountPath, fallbackAmount));
        String currencyValue = configuration.getString(sectionPath + ".currency", getConfig().getString("economy.defaultCurrency", fallbackCurrency));
        return new EconomyBridge.Charge(parseBigDecimal(amountValue, parseBigDecimal(fallbackAmount, BigDecimal.ZERO)), currencyValue);
    }

    private BigDecimal parseBigDecimal(String rawValue, BigDecimal fallback) {
        try {
            return new BigDecimal(rawValue);
        } catch (Exception ignored) {
            return fallback;
        }
    }

    void validateConfiguredChargeCurrencies(EconomyBridge economyBridge) {
        if (economyBridge == null || !economyBridge.supportsMultiCurrency()) {
            return;
        }

        validateChargeCurrency(economyBridge, "economy.charges.diplomacyVisitNeutralNone.currency", diplomacyVisitCostNeutralNoneCharge);
        validateChargeCurrency(economyBridge, "economy.charges.diplomacyVisitFriendly.currency", diplomacyVisitCostFriendlyCharge);
        validateChargeCurrency(economyBridge, "economy.charges.diplomacyFormTrade.currency", diplomacyFormCostTradeCharge);
        validateChargeCurrency(economyBridge, "ideology.economy.charges.religionCreation.currency", religionCreationCostCharge);
        validateChargeCurrency(economyBridge, "ideology.economy.charges.religionPlayerConversion.currency", religionPlayerConversionCostCharge);
        validateChargeCurrency(economyBridge, "ideology.economy.charges.religionTownConversion.currency", religionTownConversionCostCharge);
        validateChargeCurrency(economyBridge, "ideology.economy.charges.religionNationConversion.currency", religionNationConversionCostCharge);
        validateChargeCurrency(economyBridge, "ideology.economy.charges.religionForcedPlayerConversion.currency", religionForcedPlayerConversionCostCharge);
        validateChargeCurrency(economyBridge, "ideology.economy.charges.religionForcedTownConversion.currency", religionForcedTownConversionCostCharge);
        validateChargeCurrency(economyBridge, "organization.economy.charges.orgFormation.currency", orgFormationCostCharge);
        validateChargeCurrency(economyBridge, "organization.economy.charges.orgMaintenance.currency", orgMaintenanceCostCharge);
    }

    private void validateChargeCurrency(EconomyBridge economyBridge, String configPath, EconomyBridge.Charge charge) {
        if (charge == null || charge.currency() == null || charge.currency().isBlank()) {
            return;
        }
        if (!economyBridge.hasCurrency(charge.currency())) {
            getLogger().warning("Configured currency id not found for " + configPath + ": " + charge.currency());
        }
    }

    private void migrateLegacyConfigIfNeeded() {
        new LegacyConfigMigration(getConfig(), getLogger()).migrate(nationConfig, townConfig, organizationConfig, ideologyConfig);

        ensureStorageDefaults();
        ensureIdeologyDefaults();
        ensureBackgroundDefaults();
        ensureDropDefaults();

        saveModuleConfigs();
        saveConfig();
    }

    private void ensureDropDefaults() {
        if (dropsConfig == null) {
            return;
        }
        if (!dropsConfig.contains("playerDrops.enabled")) {
            dropsConfig.set("playerDrops.enabled", false);
        }
        if (!dropsConfig.contains("playerDrops.rolls")) {
            dropsConfig.set("playerDrops.rolls", 3);
        }
        if (!dropsConfig.isList("playerDrops.pool")) {
            Map<String, Object> defaultEntry = new LinkedHashMap<>();
            defaultEntry.put("type", "vanilla");
            defaultEntry.put("material", "DIAMOND");
            defaultEntry.put("amount", 1);
            defaultEntry.put("dropChance", 0.10D);
            dropsConfig.set("playerDrops.pool", List.of(defaultEntry));
        }
    }

    private void ensureStorageDefaults() {
        boolean changed = false;

        if (!getConfig().isString("storage.type")) {
            getConfig().set("storage.type", "sqlite");
            changed = true;
        }
        if (!getConfig().isString("storage.sqlite.file")) {
            getConfig().set("storage.sqlite.file", "data/worlddynamics-engine.db");
            changed = true;
        }
        if (!getConfig().isString("storage.mysql.host")) {
            getConfig().set("storage.mysql.host", "127.0.0.1");
            changed = true;
        }
        if (!getConfig().contains("storage.mysql.port")) {
            getConfig().set("storage.mysql.port", 3306);
            changed = true;
        }
        if (!getConfig().isString("storage.mysql.database")) {
            getConfig().set("storage.mysql.database", "worlddynamics_engine");
            changed = true;
        }
        if (!getConfig().isString("storage.mysql.username")) {
            getConfig().set("storage.mysql.username", "root");
            changed = true;
        }
        if (!getConfig().contains("storage.mysql.password")) {
            getConfig().set("storage.mysql.password", "");
            changed = true;
        }
        if (!getConfig().isString("storage.mysql.parameters")) {
            getConfig().set("storage.mysql.parameters", "useSSL=false&characterEncoding=utf8&serverTimezone=UTC");
            changed = true;
        }
        if (!getConfig().contains("economy.townyResidentTaxOverride.enabled")) {
            getConfig().set("economy.townyResidentTaxOverride.enabled", true);
            changed = true;
        }
        if (!getConfig().contains("economy.townyResidentTaxOverride.logPartialCollection")) {
            getConfig().set("economy.townyResidentTaxOverride.logPartialCollection", true);
            changed = true;
        }
        if (!getConfig().contains("economy.playerGifts.enabled")) {
            getConfig().set("economy.playerGifts.enabled", true);
            changed = true;
        }
        if (!getConfig().contains("economy.playerGifts.requestCooldownMinutes")) {
            getConfig().set("economy.playerGifts.requestCooldownMinutes", 10);
            changed = true;
        }
        if (!getConfig().contains("economy.playerGifts.requestExpiryMinutes")) {
            getConfig().set("economy.playerGifts.requestExpiryMinutes", 5);
            changed = true;
        }
        if (getConfig().getInt("config-version", 0) < 9) {
            getConfig().set("config-version", 9);
            changed = true;
        }

        if (changed) {
            saveConfig();
        }
    }

    private void ensureIdeologyDefaults() {
        var repair = new CultureConfigRepair(ideologyConfig, getConfig().getString("economy.defaultCurrency", "default"));
        if (repair.apply()) files.saveCultureConfig(ideologyConfig, ideologyConfigFile);
    }

    private void ensureBackgroundDefaults() {
        if (backgroundConfig == null || backgroundStagesConfig == null) {
            return;
        }

        boolean backgroundChanged = false;
        if (!backgroundConfig.isString("storage.type")) {
            String globalType = getConfig().getString("storage.type", "sqlite");
            String defaultType = "mysql".equalsIgnoreCase(globalType) ? "mysql" : "sqlite";
            backgroundConfig.set("storage.type", defaultType);
            backgroundChanged = true;
        }
        if (!backgroundConfig.isString("storage.sqlite.file")) {
            backgroundConfig.set("storage.sqlite.file", "data/background-stages.db");
            backgroundChanged = true;
        }
        if (!backgroundConfig.isString("storage.yaml.file")) {
            backgroundConfig.set("storage.yaml.file", "data/background-stages.yml");
            backgroundChanged = true;
        }
        if (!backgroundConfig.contains("storage.internal.active-type")) {
            backgroundConfig.set("storage.internal.active-type", "");
            backgroundChanged = true;
        }
        if (!backgroundConfig.contains("enabled")) {
            backgroundConfig.set("enabled", false);
            backgroundChanged = true;
        }
        if (!backgroundConfig.contains("forceSelectionOnFirstJoin")) {
            backgroundConfig.set("forceSelectionOnFirstJoin", false);
            backgroundChanged = true;
        }
        if (!backgroundConfig.contains("content-filter.enabled")) {
            backgroundConfig.set("content-filter.enabled", true);
            backgroundChanged = true;
        }
        if (!backgroundConfig.contains("content-filter.blocked-words")) {
            backgroundConfig.set("content-filter.blocked-words",
                    List.of("女权", "男权", "性别对立", "纳粹", "皇汉",
                            "傻逼", "他妈的", "操你妈", "fuck", "shit", "bitch"));
            backgroundChanged = true;
        }
        boolean hasLegacyStageFields = backgroundConfig.isConfigurationSection("stages")
                || backgroundConfig.isConfigurationSection("backgrounds");
        boolean stagesChanged = migrateFlatBackgroundDefinitions();
        stagesChanged |= migrateLegacyStageDefinitions();
        stagesChanged |= ensureBackgroundDefaults(List.of(
                createBackgroundDefault("childhood", "farm_child", "农家孩子",
                        List.of("%player_name%从小在田埂与作物之间长大，对土地与耕作十分熟悉。"),
                        Map.of("auraskills/farming", 5)),
                createBackgroundDefault("childhood", "mine_child", "矿镇少年",
                        List.of("%player_name%在矿道边缘长大，儿时便熟悉石头、矿脉与洞穴。"),
                        Map.of("auraskills/mining", 5)),
                createBackgroundDefault("childhood", "river_child", "河湾渔童",
                        List.of("%player_name%在河湾边长大，抛竿、收线与辨认鱼群是日常。"),
                        Map.of("auraskills/fishing", 5)),
                createBackgroundDefault("adulthood", "frontier_farmer", "边境垦殖者",
                        List.of("%player_name%选择在边境开垦荒地，劳作与野外采集都磨练得十分扎实。"),
                        Map.of("auraskills/farming", 3, "auraskills/foraging", 2)),
                createBackgroundDefault("adulthood", "militia_veteran", "民兵老兵",
                        List.of("%player_name%曾在地方民兵中服役，在战斗与防守训练中积累经验。"),
                        Map.of("auraskills/fighting", 3, "auraskills/defense", 2)),
                createBackgroundDefault("adulthood", "guild_craftsman", "行会匠人",
                        List.of("%player_name%从行会学徒一步步成长，既善于采掘材料，也熟悉炼制工艺。"),
                        Map.of("auraskills/excavation", 3, "auraskills/alchemy", 2))
        ));

        boolean stagesSaved = !stagesChanged || saveBackgroundStagesConfig();
        if (hasLegacyStageFields && stagesSaved) {
            backgroundConfig.set("stages", null);
            backgroundConfig.set("backgrounds", null);
            backgroundChanged = true;
        }
        if (backgroundChanged) {
            files.save(backgroundConfig, backgroundConfigFile);
        }
    }

    private boolean migrateLegacyStageDefinitions() {
        ConfigurationSection legacyStages = backgroundConfig.getConfigurationSection("stages");
        if (legacyStages == null) {
            return false;
        }
        boolean changed = false;
        for (String stage : legacyStages.getKeys(false)) {
            String targetPath = stage;
            if (legacyStages.isConfigurationSection(stage)) {
                changed |= mergeBackgroundSection(
                        legacyStages.getConfigurationSection(stage), backgroundStagesConfig, targetPath);
            } else if (!java.util.Objects.equals(backgroundStagesConfig.get(targetPath),
                    legacyStages.get(stage))) {
                backgroundStagesConfig.set(targetPath, legacyStages.get(stage));
                changed = true;
            }
        }
        return changed;
    }

    private boolean mergeBackgroundSection(ConfigurationSection source,
                                           FileConfiguration target, String targetPath) {
        boolean changed = false;
        for (String key : source.getKeys(false)) {
            String path = targetPath + "." + key;
            if (source.isConfigurationSection(key)) {
                if (targetPath.matches("[^.]+\\.backgrounds")) {
                    Map<String, Object> values = backgroundSectionValues(
                            source.getConfigurationSection(key));
                    changed |= replaceBackgroundDefinition(path, values);
                    continue;
                }
                if (!target.isConfigurationSection(path)) {
                    target.createSection(path);
                    changed = true;
                }
                changed |= mergeBackgroundSection(source.getConfigurationSection(key), target, path);
                continue;
            }
            Object value = source.get(key);
            if (!java.util.Objects.equals(target.get(path), value)) {
                target.set(path, value);
                changed = true;
            }
        }
        return changed;
    }

    private Map<String, Object> backgroundSectionValues(ConfigurationSection section) {
        Map<String, Object> values = new LinkedHashMap<>();
        for (String key : section.getKeys(false)) {
            if (section.isConfigurationSection(key)) {
                values.put(key, backgroundSectionValues(section.getConfigurationSection(key)));
            } else {
                values.put(key, section.get(key));
            }
        }
        return values;
    }

    private boolean migrateFlatBackgroundDefinitions() {
        ConfigurationSection flatBackgrounds = backgroundConfig.getConfigurationSection("backgrounds");
        if (flatBackgrounds == null) {
            return false;
        }
        boolean changed = false;
        for (String backgroundId : flatBackgrounds.getKeys(false)) {
            String source = "backgrounds." + backgroundId;
            Map<String, Object> migrated = new LinkedHashMap<>();
            for (String field : List.of("title", "lore")) {
                String sourcePath = source + "." + field;
                if (backgroundConfig.contains(sourcePath)) {
                    migrated.put(field, backgroundConfig.get(sourcePath));
                }
            }
            String sourcePoints = source + ".skillPoints";
            ConfigurationSection points = backgroundConfig.getConfigurationSection(sourcePoints);
            if (points != null) {
                migrated.put("skillPoints", backgroundSectionValues(points));
            } else {
                ConfigurationSection legacyBonuses =
                        backgroundConfig.getConfigurationSection(source + ".skillLevelBonuses");
                Map<String, Integer> migratedPoints = distributeFivePoints(legacyBonuses);
                if (!migratedPoints.isEmpty()) {
                    migrated.put("skillPoints", migratedPoints);
                }
            }
            for (String stage : stagesForBackground(backgroundId)) {
                changed |= replaceBackgroundDefinition(
                        stage + ".backgrounds." + backgroundId, migrated);
            }
        }
        return changed;
    }

    private boolean replaceBackgroundDefinition(String path, Map<String, Object> values) {
        if (java.util.Objects.equals(backgroundStagesConfig.get(path), values)) {
            return false;
        }
        backgroundStagesConfig.set(path, null);
        ConfigurationSection section = backgroundStagesConfig.createSection(path);
        copyBackgroundValues(section, values);
        return true;
    }

    private void copyBackgroundValues(ConfigurationSection target, Map<?, ?> values) {
        for (Map.Entry<?, ?> entry : values.entrySet()) {
            String key = String.valueOf(entry.getKey());
            Object value = entry.getValue();
            if (value instanceof Map<?, ?> nestedValues) {
                ConfigurationSection nested = target.createSection(key);
                copyBackgroundValues(nested, nestedValues);
            } else {
                target.set(key, value);
            }
        }
    }

    private List<String> stagesForBackground(String rawId) {
        String id = rawId == null ? "" : rawId.trim().toLowerCase(java.util.Locale.ROOT);
        return switch (id) {
            case "farm_child", "mine_child", "river_child" -> List.of("childhood");
            case "frontier_farmer", "militia_veteran", "guild_craftsman" -> List.of("adulthood");
            default -> List.of("childhood", "adulthood");
        };
    }

    private Map<String, Integer> distributeFivePoints(ConfigurationSection legacyBonuses) {
        if (legacyBonuses == null) {
            return Map.of();
        }
        List<String> skills = legacyBonuses.getKeys(false).stream()
                .filter(skill -> legacyBonuses.getInt(skill, 0) > 0)
                .sorted()
                .toList();
        if (skills.isEmpty()) {
            return Map.of();
        }
        Map<String, Integer> points = new LinkedHashMap<>();
        int base = 5 / skills.size();
        int remainder = 5 % skills.size();
        for (int index = 0; index < skills.size(); index++) {
            int allocation = base + (index < remainder ? 1 : 0);
            if (allocation > 0) {
                points.put(skills.get(index), allocation);
            }
        }
        return points;
    }

    private boolean ensureBackgroundDefaults(List<BackgroundDefaultDefinition> defaults) {
        boolean changed = false;
        for (BackgroundDefaultDefinition definition : defaults) {
            String stagePath = definition.stage();
            if (!backgroundStagesConfig.isConfigurationSection(stagePath)) {
                backgroundStagesConfig.createSection(stagePath);
                changed = true;
            }
            String backgroundsPath = stagePath + ".backgrounds";
            if (!backgroundStagesConfig.isConfigurationSection(backgroundsPath)) {
                backgroundStagesConfig.createSection(backgroundsPath);
                changed = true;
            }
            String basePath = backgroundsPath + "." + definition.id();
            if (!backgroundStagesConfig.isConfigurationSection(basePath)) {
                backgroundStagesConfig.createSection(basePath);
                changed = true;
            }
            if (!backgroundStagesConfig.contains(basePath + ".title")) {
                backgroundStagesConfig.set(basePath + ".title", definition.title());
                changed = true;
            }
            if (!backgroundStagesConfig.contains(basePath + ".lore")) {
                backgroundStagesConfig.set(basePath + ".lore", definition.lore());
                changed = true;
            }
            String pointsPath = basePath + ".skillPoints";
            if (!backgroundStagesConfig.isConfigurationSection(pointsPath)) {
                ConfigurationSection legacyPoints =
                        backgroundStagesConfig.getConfigurationSection(basePath + ".skillLevelBonuses");
                Map<String, Integer> points = distributeFivePoints(legacyPoints);
                backgroundStagesConfig.set(pointsPath,
                        points.isEmpty() ? definition.skillPoints() : points);
                changed = true;
            }
        }
        return changed;
    }

    private BackgroundDefaultDefinition createBackgroundDefault(String stage, String id, String title,
                                                                 List<String> lore,
                                                                 Map<String, Integer> skillPoints) {
        return new BackgroundDefaultDefinition(stage, id, title, lore, skillPoints);
    }


    /**
     * 封装内置背景默认配置，供首次生成和缺失字段补全使用。
     */
    private record BackgroundDefaultDefinition(String stage,
                                               String id,
                                               String title,
                                               List<String> lore,
                                               Map<String, Integer> skillPoints) {
    }
    FileConfiguration getTownConfig() {
        return townConfig;
    }

    FileConfiguration getToolsYamlConfig() {
        return toolsYamlConfig;
    }

    FileConfiguration getNationConfig() {
        return nationConfig;
    }

    FileConfiguration getOrganizationConfig() {
        return organizationConfig;
    }

    FileConfiguration getWarConfig() {
        return warConfig;
    }

    FileConfiguration getIdeologyConfig() {
        return ideologyConfig;
    }

    boolean reloadMoodExpectationSettingsFromDisk() {
        if (ideologyConfig == null || ideologyConfigFile == null || !ideologyConfigFile.isFile()) {
            return false;
        }

        FileConfiguration diskConfig;
        try {
            diskConfig = files.loadStrict(ideologyConfigFile);
        } catch (Exception exception) {
            getLogger().warning("Could not hot-reload mood expectations from config/culture/settings.yml: "
                    + exception.getMessage());
            return false;
        }
        boolean changed = false;
        String obsoleteStepHours = "mood.expectations.newPlayer.stepHours";
        if (ideologyConfig.contains(obsoleteStepHours)) {
            ideologyConfig.set(obsoleteStepHours, null);
            changed = true;
        }
        Map<String, Object> defaults = Map.of(
                "mood.expectations.newPlayer.wealthThresholds",
                        List.of(0, 10000, 25000, 50000, 100000, 250000),
                "mood.expectations.newPlayer.moodBonuses", List.of(30, 24, 18, 12, 6, 0),
                "mood.expectations.roles.townMayor", -8,
                "mood.expectations.roles.nationKing", -12);
        for (Map.Entry<String, Object> entry : defaults.entrySet()) {
            String path = entry.getKey();
            Object value = diskConfig.contains(path) ? diskConfig.get(path) : entry.getValue();
            if (!java.util.Objects.equals(ideologyConfig.get(path), value)) {
                ideologyConfig.set(path, value);
                changed = true;
            }
        }
        return changed;
    }

    FileConfiguration getBackgroundConfig() {
        return backgroundConfig;
    }

    FileConfiguration getBackgroundStagesConfig() {
        return backgroundStagesConfig;
    }

    boolean saveBackgroundConfig() {
        if (backgroundConfig == null || backgroundConfigFile == null) {
            return false;
        }
        try {
            backgroundConfig.save(backgroundConfigFile);
            return true;
        } catch (Exception exception) {
            getLogger().warning("Could not save config/background/definitions.yml: " + exception.getMessage());
            return false;
        }
    }

    boolean saveBackgroundStagesConfig() {
        if (backgroundStagesConfig == null || backgroundStagesConfigFile == null) {
            return false;
        }
        try {
            backgroundStagesConfig.save(backgroundStagesConfigFile);
            return true;
        } catch (Exception exception) {
            getLogger().warning("Could not save config/background/stages.yml: " + exception.getMessage());
            return false;
        }
    }

    FileConfiguration getDropsConfig() {
        return dropsConfig;
    }

    FileConfiguration getHonorsConfig() {
        return honorsConfig;
    }

    boolean isRegularTownWarParticipationAllowed() {
        return townConfig != null && townConfig.getBoolean("allowRegularWarParticipation", false);
    }

    String getDefaultEconomyCurrency() {
        return defaultEconomyCurrency;
    }

    Map<String, BigDecimal> getCurrencyExchangeRates() {
        return java.util.Collections.unmodifiableMap(currencyExchangeRates);
    }

    EconomyBridge.Charge getDiplomacyVisitCostNeutralNoneCharge() {
        return diplomacyVisitCostNeutralNoneCharge;
    }

    EconomyBridge.Charge getDiplomacyVisitCostFriendlyCharge() {
        return diplomacyVisitCostFriendlyCharge;
    }

    EconomyBridge.Charge getDiplomacyFormCostTradeCharge() {
        return diplomacyFormCostTradeCharge;
    }

    EconomyBridge.Charge getOrgFormationCostCharge() {
        return orgFormationCostCharge;
    }

    EconomyBridge.Charge getOrgMaintenanceCostCharge() {
        return orgMaintenanceCostCharge;
    }

    long getOrganizationMaintenanceIntervalHours() {
        return organizationMaintenanceIntervalHours;
    }

    EconomyBridge.Charge getReligionCreationCostCharge() {
        return religionCreationCostCharge;
    }

    EconomyBridge.Charge getReligionPlayerConversionCostCharge() {
        return religionPlayerConversionCostCharge;
    }

    EconomyBridge.Charge getReligionTownConversionCostCharge() {
        return religionTownConversionCostCharge;
    }

    EconomyBridge.Charge getReligionNationConversionCostCharge() {
        return religionNationConversionCostCharge;
    }

    EconomyBridge.Charge getReligionForcedPlayerConversionCostCharge() {
        return religionForcedPlayerConversionCostCharge;
    }

    EconomyBridge.Charge getReligionForcedTownConversionCostCharge() {
        return religionForcedTownConversionCostCharge;
    }

    List<String> getValidGovernmentTypes() {
        return nationConfig != null ? nationConfig.getStringList("validGovernmentTypes") : java.util.Collections.emptyList();
    }

    List<String> getValidTownGovernmentTypes() {
        return townConfig != null ? townConfig.getStringList("validTownGovernmentTypes") : java.util.Collections.emptyList();
    }

    List<String> getValidOrganizationTypes() {
        return organizationConfig != null ? organizationConfig.getStringList("validOrganizationTypes") : java.util.Collections.emptyList();
    }

    int getDefaultTownElectionIntervalDays() {
        return townConfig != null ? Math.max(1, townConfig.getInt("townElectionIntervalDays", 7)) : 7;
    }

    int getTownElectionDurationDays() {
        return townConfig != null ? Math.max(1, townConfig.getInt("townElectionDurationDays", 2)) : 2;
    }

}
