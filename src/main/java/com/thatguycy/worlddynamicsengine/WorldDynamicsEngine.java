package com.thatguycy.worlddynamicsengine;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.milkbowl.vault2.economy.Economy;
import org.bstats.bukkit.Metrics;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.serialization.ConfigurationSerialization;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.scheduler.BukkitRunnable;
import com.thatguycy.worlddynamicsengine.ideology.core.CultureModule;
import com.thatguycy.worlddynamicsengine.manager.ideology.doctrine.AnimalKillingDoctrineManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.doctrine.AnimalResonanceDoctrineManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.doctrine.BondingPainDoctrineManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.doctrine.RanchingDoctrineManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.doctrine.WarMoodDoctrineManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.alchemy.PotionDoctrineManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.governance.IdeologyTreasuryManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.inspiration.InspirationManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.mood.MentalCollapseManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.mood.MoodManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.mood.NonhumanizationMoodManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.effect.PersistentEffectManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.governance.IdeologyActionManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.religion.ReligionManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.ritual.IdeologyRitualManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.ritual.RitualMoodDoctrineManager;
import com.thatguycy.worlddynamicsengine.api.event.RandomEventRegistry;
import com.thatguycy.worlddynamicsengine.api.health.DiseaseBehaviorRegistry;
import com.thatguycy.worlddynamicsengine.api.background.BackgroundEditor;
import com.thatguycy.worlddynamicsengine.api.background.BackgroundSystem;
import com.thatguycy.worlddynamicsengine.api.government.GovernmentPositionRegistry;
import com.thatguycy.worlddynamicsengine.api.government.NationGovernmentRegistry;
import com.thatguycy.worlddynamicsengine.api.war.WarScoringRegistry;
import com.thatguycy.worlddynamicsengine.command.CommandRegistration;
import com.thatguycy.worlddynamicsengine.events.EventManager;
import com.thatguycy.worlddynamicsengine.integration.craftengine.CraftEngineIntegration;
import com.thatguycy.worlddynamicsengine.integration.papi.MoodPlaceholderIntegration;
import com.thatguycy.worlddynamicsengine.integration.quickshop.QuickShopTradeAllianceDiscountListener;
import com.thatguycy.worlddynamicsengine.listener.background.PlayerBackgroundListener;
import com.thatguycy.worlddynamicsengine.listener.drop.PlayerDropListener;
import com.thatguycy.worlddynamicsengine.listener.ideology.ArmorDoctrineListener;
import com.thatguycy.worlddynamicsengine.listener.inn.InnListener;
import com.thatguycy.worlddynamicsengine.listener.towny.NeutralityListener;
import com.thatguycy.worlddynamicsengine.listener.towny.TownyEventListener;
import com.thatguycy.worlddynamicsengine.listener.towny.TownyLifecycleListener;
import com.thatguycy.worlddynamicsengine.tools.ToolsConfiguration;
import com.thatguycy.worlddynamicsengine.tools.listener.EnchantmentBookFilterListener;
import com.thatguycy.worlddynamicsengine.tools.listener.SpearDamageListener;
import com.thatguycy.worlddynamicsengine.tools.listener.TownSpawnVisitListener;
import com.thatguycy.worlddynamicsengine.tools.listener.VillagerEnchantmentTradeListener;
import com.thatguycy.worlddynamicsengine.manager.background.BackgroundManager;
import com.thatguycy.worlddynamicsengine.manager.diplomacy.ContractManager;
import com.thatguycy.worlddynamicsengine.manager.drop.PlayerDropManager;
import com.thatguycy.worlddynamicsengine.manager.economy.EconomyBridge;
import com.thatguycy.worlddynamicsengine.manager.economy.PlayerGiftManager;
import com.thatguycy.worlddynamicsengine.manager.economy.TownWealthManager;
import com.thatguycy.worlddynamicsengine.manager.governance.NationManager;
import com.thatguycy.worlddynamicsengine.manager.governance.GovernmentPositionRegistryImpl;
import com.thatguycy.worlddynamicsengine.manager.governance.NationGovernmentRegistryImpl;
import com.thatguycy.worlddynamicsengine.manager.governance.ResidentManager;
import com.thatguycy.worlddynamicsengine.manager.health.BodyConditionManager;
import com.thatguycy.worlddynamicsengine.manager.governance.TownManager;
import com.thatguycy.worlddynamicsengine.manager.history.IdeologyHistoryManager;
import com.thatguycy.worlddynamicsengine.manager.history.TownHistoryManager;
import com.thatguycy.worlddynamicsengine.manager.HonorsManager;
import com.thatguycy.worlddynamicsengine.manager.menu.GuildSkillTreeFontPack;
import com.thatguycy.worlddynamicsengine.manager.GuildManager;
import com.thatguycy.worlddynamicsengine.manager.inn.InnManager;
import com.thatguycy.worlddynamicsengine.manager.menu.PlayerMenuManager;
import com.thatguycy.worlddynamicsengine.manager.organization.OrgManager;
import com.thatguycy.worlddynamicsengine.manager.organization.WarApplication;
import com.thatguycy.worlddynamicsengine.manager.organization.WarManager;
import com.thatguycy.worlddynamicsengine.manager.organization.WarStartJudge;
import com.thatguycy.worlddynamicsengine.manager.storage.DataStorageManager;
import com.thatguycy.worlddynamicsengine.manager.text.TynanTextCompositionManager;
import com.thatguycy.worlddynamicsengine.manager.war.WarScoreboardManager;
import com.thatguycy.worlddynamicsengine.manager.war.WarScoringRegistryImpl;
import com.thatguycy.worlddynamicsengine.manager.war.WarTruceClock;
import com.thatguycy.worlddynamicsengine.model.ChurchChronicle;
import com.thatguycy.worlddynamicsengine.model.ContractRecord;
import com.thatguycy.worlddynamicsengine.model.IdeologyChronicle;
import com.thatguycy.worlddynamicsengine.model.HonorsLedger;
import com.thatguycy.worlddynamicsengine.model.WDEGuild;
import com.thatguycy.worlddynamicsengine.model.WDEGuildOrder;
import com.thatguycy.worlddynamicsengine.model.InnBed;
import com.thatguycy.worlddynamicsengine.model.PlayerGiftLedger;
import com.thatguycy.worlddynamicsengine.model.TownChronicle;
import com.thatguycy.worlddynamicsengine.model.WDEnation;
import com.thatguycy.worlddynamicsengine.model.WDEorg;
import com.thatguycy.worlddynamicsengine.model.WDEreligion;
import com.thatguycy.worlddynamicsengine.model.WDEresident;
import com.thatguycy.worlddynamicsengine.model.WDEtown;

/**
 * 插件生命周期入口，协调依赖接入、配置迁移、管理器初始化、命令注册和停服保存。
 */
public class WorldDynamicsEngine extends JavaPlugin {
    private static final String PLUGIN_BRAND_EN = "WorldDynamicsEngine:Reborn";
    private static final String PLUGIN_BRAND_ZH = "万邦演进引擎:重生";
    private static final Pattern RELEASE_TAG_PATTERN = Pattern.compile("\"tag_name\"\\s*:\\s*\"([^\"]+)\"");
    private static WorldDynamicsEngine instance;

    private Economy economy;
    private Object legacyEconomyProvider;
    private EconomyBridge economyBridge;
    private DataStorageManager dataStorageManager;
    private TownManager townManager;
    private TownWealthManager townWealthManager;
    private EventManager eventManager;
    private TynanTextCompositionManager tynanTextCompositionManager;
    private WarTruceClock warTruceClock;
    private NationManager nationManager;
    private GovernmentPositionRegistryImpl governmentPositionRegistry;
    private NationGovernmentRegistryImpl nationGovernmentRegistry;
    private ResidentManager residentManager;
    private BodyConditionManager bodyConditionManager;
    private BackgroundManager backgroundManager;
    private BackgroundEditor builtInBackgroundEditor;
    private PlayerMenuManager playerMenuManager;
    private OrgManager orgManager;
    private WarManager warManager;
    private WarStartJudge warStartJudge;
    private WarApplication warApplication;
    private final CultureModule cultureModule = new CultureModule(this);
    private CraftEngineIntegration craftEngineIntegration;
    private PlayerDropManager playerDropManager;
    private PlayerGiftManager playerGiftManager;
    private HonorsManager honorsManager;
    private GuildManager guildManager;
    private GuildSkillTreeFontPack guildSkillTreeFontPack;
    private MoodPlaceholderIntegration moodPlaceholderIntegration;
    private WarScoreboardManager warScoreboardManager;
    private WarScoringRegistryImpl warScoringRegistry;
    private InnManager innManager;
    private com.thatguycy.worlddynamicsengine.manager.history.NationHistoryManager nationHistoryManager;
    private TownHistoryManager townHistoryManager;
    private ContractManager contractManager;

    public boolean govEnabled;
    public boolean orgEnabled;
    public boolean armyEnabled;
    public boolean religionEnabled;
    public int nationOrgLimit;
    public String userLang;
    private final PluginConfiguration configuration = new PluginConfiguration(this);
    private final LocaleMessages messages = new LocaleMessages(this::getResource, message -> getLogger().warning(message));

    @Override
    public void onEnable() {
        instance = this;
        configuration.migrateLegacyDataFolderIfNeeded();
        registerSerializers();
        configuration.ensureResources();
        reloadConfig();
        configuration.loadAndMigrate();
        loadLocales();
        tynanTextCompositionManager = new TynanTextCompositionManager(this);
        readConfigSettings();
        initializeDataStorage();

        if (!checkDependencies()) {
            getLogger().severe("Missing Towny or a Vault/VaultUnlocked economy provider. Disabling " + PLUGIN_BRAND_EN + ".");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        craftEngineIntegration = CraftEngineIntegration.load(this);
        if (craftEngineIntegration != null) {
            getLogger().info("CraftEngine API connected (version " + craftEngineIntegration.getVersion() + ").");
        } else {
            getLogger().info("CraftEngine not detected; optional custom item/block integration is inactive.");
        }

        playerDropManager = new PlayerDropManager(this);
        playerDropManager.reloadDefinitions();
        cultureModule.initializeDefinitions();
        warTruceClock = new WarTruceClock(this);
        townManager = new TownManager(this);
        townWealthManager = new TownWealthManager(this, townManager);
        eventManager = new EventManager(this);
        getServer().getServicesManager().register(
                RandomEventRegistry.class, eventManager, this, ServicePriority.Normal);
        nationManager = new NationManager(this, townManager);
        governmentPositionRegistry = new GovernmentPositionRegistryImpl(this, nationManager);
        getServer().getServicesManager().register(
                GovernmentPositionRegistry.class, governmentPositionRegistry, this, ServicePriority.Normal);
        nationGovernmentRegistry = new NationGovernmentRegistryImpl(this, nationManager);
        getServer().getServicesManager().register(
                NationGovernmentRegistry.class, nationGovernmentRegistry, this, ServicePriority.Normal);
        residentManager = new ResidentManager(this);
        bodyConditionManager = new BodyConditionManager(this);
        getServer().getServicesManager().register(
                DiseaseBehaviorRegistry.class, bodyConditionManager, this, ServicePriority.Normal);
        contractManager = new ContractManager(this);
        backgroundManager = new BackgroundManager(this, residentManager);
        getServer().getServicesManager().register(
                BackgroundSystem.class, backgroundManager, this, ServicePriority.Normal);
        orgManager = new OrgManager(this, townManager);
        guildManager = new GuildManager(this);
        if (getServer().getPluginManager().isPluginEnabled("CraftEngine")) {
            guildSkillTreeFontPack = new GuildSkillTreeFontPack(this, guildManager);
            if (registerGuildTreeShaderPatch(guildSkillTreeFontPack)) {
                guildSkillTreeFontPack.initialize();
            } else {
                guildSkillTreeFontPack = null;
            }
        }
        honorsManager = new HonorsManager(this);
        warManager = new WarManager(this, townManager, orgManager, dataStorageManager);
        warStartJudge = new WarStartJudge(this, townManager, orgManager, warManager);
        warApplication = new WarApplication(orgManager, warManager, warStartJudge);
        warApplication.migrateLegacyState();
        warScoringRegistry = new WarScoringRegistryImpl(this, warManager);
        getServer().getServicesManager().register(
                WarScoringRegistry.class, warScoringRegistry, this, ServicePriority.Normal);
        cultureModule.initializeCore();
        playerGiftManager = new PlayerGiftManager(this);
        cultureModule.initializeActions();
        registerPlaceholders();
        cultureModule.initializeEffects();
        warScoreboardManager = new WarScoreboardManager(this, warManager);
        cultureModule.initializeTreasury();
        innManager = new InnManager(this);
        playerMenuManager = new PlayerMenuManager(this);
        builtInBackgroundEditor = playerMenuManager.getBuiltInBackgroundEditor();
        getServer().getServicesManager().register(
                BackgroundEditor.class, builtInBackgroundEditor, this, ServicePriority.Normal);

        loadTownyDataOnStartup();
        if (governmentPositionRegistry != null) {
            governmentPositionRegistry.refreshAllOnlinePermissions();
        }
        nationHistoryManager = new com.thatguycy.worlddynamicsengine.manager.history.NationHistoryManager(this);
        nationHistoryManager.initialize();
        townHistoryManager = new TownHistoryManager(this);
        townHistoryManager.initialize();
        cultureModule.initializeHistory();
        registerCommands();
        registerListeners();
        startBackgroundTasks();
        getServer().getScheduler().runTask(this, () -> {
            if (governmentPositionRegistry != null) {
                governmentPositionRegistry.reconcileMissingDefinitions();
            }
            if (nationGovernmentRegistry != null) {
                nationGovernmentRegistry.reconcileMissingDefinitions();
            }
        });
        logStartupBanner();

        new Metrics(this, 20763);
    }

    @Override
    public void onDisable() {
        if (moodPlaceholderIntegration != null) {
            moodPlaceholderIntegration.unregister();
            moodPlaceholderIntegration = null;
        }
        cultureModule.stop();
        if (guildManager != null) guildManager.stop();
        if (bodyConditionManager != null) bodyConditionManager.stop();
        if (bodyConditionManager != null) {
            getServer().getServicesManager().unregister(
                    DiseaseBehaviorRegistry.class, bodyConditionManager);
        }
        if (eventManager != null) {
            eventManager.stop();
            getServer().getServicesManager().unregister(RandomEventRegistry.class, eventManager);
        }
        if (warScoringRegistry != null) {
            getServer().getServicesManager().unregister(WarScoringRegistry.class, warScoringRegistry);
            HandlerList.unregisterAll(warScoringRegistry);
        }
        if (governmentPositionRegistry != null) {
            getServer().getServicesManager().unregister(GovernmentPositionRegistry.class, governmentPositionRegistry);
        }
        if (nationGovernmentRegistry != null) {
            getServer().getServicesManager().unregister(NationGovernmentRegistry.class, nationGovernmentRegistry);
        }
        if (backgroundManager != null) {
            getServer().getServicesManager().unregister(BackgroundSystem.class, backgroundManager);
        }
        if (builtInBackgroundEditor != null) {
            getServer().getServicesManager().unregister(BackgroundEditor.class, builtInBackgroundEditor);
        }
        if (warScoreboardManager != null) warScoreboardManager.clearAll();
        if (playerMenuManager != null) playerMenuManager.closeMenus();
        if (innManager != null) innManager.refundPending();
        saveConfig();
        configuration.saveModuleConfigs();

        if (townManager == null || nationManager == null || residentManager == null || orgManager == null || getReligionManager() == null) {
            if (governmentPositionRegistry != null) {
                governmentPositionRegistry.clearAllPermissionAttachments();
            }
            return;
        }

        try {
            if (isTownyAvailable()) {
                residentManager.syncWithTowny();
            }
        } catch (Exception e) {
            getLogger().warning("Failed to sync with Towny during shutdown: " + e.getMessage());
        }

        townManager.saveTowns();
        nationManager.saveNations();
        residentManager.saveResidents();
        orgManager.saveOrganizations();
        warManager.saveLedger();
        cultureModule.save();
        if (governmentPositionRegistry != null) {
            governmentPositionRegistry.clearAllPermissionAttachments();
        }
    }

    private boolean registerGuildTreeShaderPatch(GuildSkillTreeFontPack fontPack) {
        String className = "com.thatguycy.worlddynamicsengine.manager.menu.GuildSkillTreeShaderPatch";
        try {
            Class<?> patchType = Class.forName(className, true, getClass().getClassLoader());
            Object listener = patchType
                    .getConstructor(WorldDynamicsEngine.class, GuildSkillTreeFontPack.class)
                    .newInstance(this, fontPack);
            if (!(listener instanceof Listener bukkitListener)) {
                throw new IllegalStateException("Guild tree shader patch is not a Bukkit listener.");
            }
            getServer().getPluginManager().registerEvents(bukkitListener, this);
            return true;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException exception) {
            getLogger().warning("CraftEngine shader patch unavailable; guild trees will use text fallback: "
                    + exception.getMessage());
            return false;
        }
    }

    public static WorldDynamicsEngine getInstance() {
        return instance;
    }

    public Economy getEconomy() {
        return economy;
    }

    public EconomyBridge getEconomyBridge() {
        return economyBridge;
    }

    public HonorsManager getHonorsManager() {
        return honorsManager;
    }

    public GuildManager getGuildManager() {
        return guildManager;
    }

    public GuildSkillTreeFontPack getGuildSkillTreeFontPack() {
        return guildSkillTreeFontPack;
    }

    public FileConfiguration getHonorsConfig() {
        return configuration.getHonorsConfig();
    }

    public TownManager getTownManager() {
        return townManager;
    }

    public TownWealthManager getTownWealthManager() {
        return townWealthManager;
    }

    public EventManager getEventManager() {
        return eventManager;
    }

    public TynanTextCompositionManager getTynanTextCompositionManager() {
        return tynanTextCompositionManager;
    }

    public RandomEventRegistry getRandomEventRegistry() {
        return eventManager;
    }

    public NationManager getNationManager() {
        return nationManager;
    }

    /**
     * 获取国家政府职位扩展服务。
     *
     * @return 职位注册服务
     */
    public GovernmentPositionRegistry getGovernmentPositionRegistry() {
        return governmentPositionRegistry;
    }

    /**
     * 获取国家政体扩展服务。
     *
     * @return 国家政体注册服务
     */
    public NationGovernmentRegistry getNationGovernmentRegistry() {
        return nationGovernmentRegistry;
    }

    public com.thatguycy.worlddynamicsengine.manager.history.NationHistoryManager getNationHistoryManager() {
        return nationHistoryManager;
    }

    public TownHistoryManager getTownHistoryManager() {
        return townHistoryManager;
    }

    public IdeologyHistoryManager getIdeologyHistoryManager() {
        return cultureModule.getIdeologyHistoryManager();
    }

    public ContractManager getContractManager() {
        return contractManager;
    }

    public ResidentManager getResidentManager() {
        return residentManager;
    }

    public BodyConditionManager getBodyConditionManager() {
        return bodyConditionManager;
    }

    public DiseaseBehaviorRegistry getDiseaseBehaviorRegistry() {
        return bodyConditionManager;
    }

    public OrgManager getOrgManager() {
        return orgManager;
    }

    public WarManager getWarManager() {
        return warManager;
    }

    public WarStartJudge getWarStartJudge() {
        return warStartJudge;
    }

    public WarApplication getWarApplication() {
        return warApplication;
    }

    public BackgroundManager getBackgroundManager() {
        return backgroundManager;
    }

    /**
     * 获取背景系统服务，保留 `getBackgroundManager()` 作为内置实现兼容入口。
     *
     * @return 当前注册的背景系统实现
     */
    public BackgroundSystem getBackgroundSystem() {
        BackgroundSystem service = getServer().getServicesManager().load(BackgroundSystem.class);
        return service == null ? backgroundManager : service;
    }

    /**
     * 获取当前注册的背景编辑器实现。
     *
     * @return 当前编辑器；服务尚未注册时返回内置实现
     */
    public BackgroundEditor getBackgroundEditor() {
        BackgroundEditor service = getServer().getServicesManager().load(BackgroundEditor.class);
        return service == null ? builtInBackgroundEditor : service;
    }

    public PlayerMenuManager getPlayerMenuManager() {
        return playerMenuManager;
    }

    public PlayerGiftManager getPlayerGiftManager() {
        return playerGiftManager;
    }

    public ReligionManager getReligionManager() {
        return cultureModule.getReligionManager();
    }

    public com.thatguycy.worlddynamicsengine.manager.ideology.governance.IdeologyChurchManager getIdeologyChurchManager() {
        return cultureModule.getIdeologyChurchManager();
    }

    public IdeologyRitualManager getIdeologyRitualManager() {
        return cultureModule.getIdeologyRitualManager();
    }

    public RitualMoodDoctrineManager getRitualMoodDoctrineManager() {
        return cultureModule.getRitualMoodDoctrineManager();
    }

    public IdeologyTreasuryManager getIdeologyTreasuryManager() {
        return cultureModule.getIdeologyTreasuryManager();
    }

    public com.thatguycy.worlddynamicsengine.manager.ideology.governance.GoldenBullManager
            getGoldenBullManager() {
        return cultureModule.getGoldenBullManager();
    }

    public CraftEngineIntegration getCraftEngineIntegration() {
        return craftEngineIntegration;
    }

    public PlayerDropManager getPlayerDropManager() {
        return playerDropManager;
    }

    public DataStorageManager getDataStorageManager() {
        return dataStorageManager;
    }

    public FileConfiguration getTownConfig() {
        return configuration.getTownConfig();
    }

    public ToolsConfiguration getToolsConfiguration() {
        return configuration.getToolsConfiguration();
    }

    public FileConfiguration getToolsYamlConfig() {
        return configuration.getToolsYamlConfig();
    }

    public FileConfiguration getNationConfig() {
        return configuration.getNationConfig();
    }

    /**
     * 清理已经迁移至政体独立文件的旧席位配置。
     */
    public void clearMigratedBuiltInGovernmentPositionLimits() {
        configuration.clearMigratedBuiltInGovernmentPositionLimits();
    }

    /**
     * 清理已迁移至政体独立文件的指定政体旧席位配置。
     *
     * @param governmentId 政体 ID
     */
    public void clearMigratedGovernmentPositionLimits(String governmentId) {
        configuration.clearMigratedGovernmentPositionLimits(governmentId);
    }

    public FileConfiguration getOrganizationConfig() {
        return configuration.getOrganizationConfig();
    }

    public FileConfiguration getWarConfig() {
        return configuration.getWarConfig();
    }

    public WarTruceClock getWarTruceClock() {
        return warTruceClock;
    }

    public FileConfiguration getIdeologyConfig() {
        return configuration.getIdeologyConfig();
    }

    public synchronized boolean reloadMoodExpectationSettingsFromDisk() {
        return configuration.reloadMoodExpectationSettingsFromDisk();
    }

    public com.thatguycy.worlddynamicsengine.manager.ideology.doctrine.FoodDoctrineManager getFoodDoctrineManager() {
        return cultureModule.getFoodDoctrineManager();
    }

    public PotionDoctrineManager getPotionDoctrineManager() {
        return cultureModule.getPotionDoctrineManager();
    }

    public IdeologyActionManager getIdeologyActionManager() {
        return cultureModule.getIdeologyActionManager();
    }

    public PersistentEffectManager getPersistentEffectManager() {
        return cultureModule.getPersistentEffectManager();
    }

    public MoodManager getMoodManager() {
        return cultureModule.getMoodManager();
    }

    public WarMoodDoctrineManager getWarMoodDoctrineManager() {
        return cultureModule.getWarMoodDoctrineManager();
    }

    public BondingPainDoctrineManager getBondingPainDoctrineManager() {
        return cultureModule.getBondingPainDoctrineManager();
    }

    public com.thatguycy.worlddynamicsengine.manager.ideology.religion.FaithConflictManager getFaithConflictManager() {
        return cultureModule.getFaithConflictManager();
    }

    public MentalCollapseManager getMentalCollapseManager() {
        return cultureModule.getMentalCollapseManager();
    }

    public NonhumanizationMoodManager getNonhumanizationMoodManager() {
        return cultureModule.getNonhumanizationMoodManager();
    }

    public InspirationManager getInspirationManager() {
        return cultureModule.getInspirationManager();
    }

    public RanchingDoctrineManager getRanchingDoctrineManager() {
        return cultureModule.getRanchingDoctrineManager();
    }

    public ArmorDoctrineListener getArmorDoctrineListener() {
        return cultureModule.getArmorDoctrineListener();
    }

    public void refreshArmorDoctrineForPlayer(java.util.UUID residentUuid) {
        cultureModule.refreshArmorForPlayer(residentUuid);
    }

    public void refreshArmorDoctrineForReligion(String religionName) {
        cultureModule.refreshArmorForReligion(religionName);
    }

    public WarScoreboardManager getWarScoreboardManager() {
        return warScoreboardManager;
    }

    /** Returns the service that exposes built-in and external war score formats. */
    public WarScoringRegistry getWarScoringRegistry() {
        return warScoringRegistry;
    }

    public AnimalKillingDoctrineManager getAnimalKillingDoctrineManager() {
        return cultureModule.getAnimalKillingDoctrineManager();
    }

    public AnimalResonanceDoctrineManager getAnimalResonanceDoctrineManager() {
        return cultureModule.getAnimalResonanceDoctrineManager();
    }

    public FileConfiguration getBackgroundConfig() {
        return configuration.getBackgroundConfig();
    }

    public FileConfiguration getBackgroundStagesConfig() {
        return configuration.getBackgroundStagesConfig();
    }

    public boolean saveBackgroundConfig() {
        return configuration.saveBackgroundConfig();
    }

    public boolean saveBackgroundStagesConfig() {
        return configuration.saveBackgroundStagesConfig();
    }

    public FileConfiguration getDropsConfig() {
        return configuration.getDropsConfig();
    }

    public boolean isRegularTownWarParticipationAllowed() {
        return configuration.isRegularTownWarParticipationAllowed();
    }

    public String getDefaultEconomyCurrency() {
        return configuration.getDefaultEconomyCurrency();
    }

    public Map<String, BigDecimal> getCurrencyExchangeRates() {
        return configuration.getCurrencyExchangeRates();
    }

    public EconomyBridge.Charge getDiplomacyVisitCostNeutralNoneCharge() {
        return configuration.getDiplomacyVisitCostNeutralNoneCharge();
    }

    public EconomyBridge.Charge getDiplomacyVisitCostFriendlyCharge() {
        return configuration.getDiplomacyVisitCostFriendlyCharge();
    }

    public EconomyBridge.Charge getDiplomacyFormCostTradeCharge() {
        return configuration.getDiplomacyFormCostTradeCharge();
    }

    public EconomyBridge.Charge getOrgFormationCostCharge() {
        return configuration.getOrgFormationCostCharge();
    }

    public EconomyBridge.Charge getOrgMaintenanceCostCharge() {
        return configuration.getOrgMaintenanceCostCharge();
    }

    public long getOrganizationMaintenanceIntervalHours() {
        return configuration.getOrganizationMaintenanceIntervalHours();
    }

    public EconomyBridge.Charge getReligionCreationCostCharge() {
        return configuration.getReligionCreationCostCharge();
    }

    public EconomyBridge.Charge getReligionPlayerConversionCostCharge() {
        return configuration.getReligionPlayerConversionCostCharge();
    }

    public EconomyBridge.Charge getReligionTownConversionCostCharge() {
        return configuration.getReligionTownConversionCostCharge();
    }

    public EconomyBridge.Charge getReligionNationConversionCostCharge() {
        return configuration.getReligionNationConversionCostCharge();
    }

    public EconomyBridge.Charge getReligionForcedPlayerConversionCostCharge() {
        return configuration.getReligionForcedPlayerConversionCostCharge();
    }

    public EconomyBridge.Charge getReligionForcedTownConversionCostCharge() {
        return configuration.getReligionForcedTownConversionCostCharge();
    }

    public List<String> getValidGovernmentTypes() {
        if (nationGovernmentRegistry == null) {
            return configuration.getValidGovernmentTypes();
        }
        return nationGovernmentRegistry.getGovernments().stream()
                .map(government -> government.id())
                .toList();
    }

    public List<String> getValidTownGovernmentTypes() {
        return configuration.getValidTownGovernmentTypes();
    }

    public List<String> getValidOrganizationTypes() {
        return configuration.getValidOrganizationTypes();
    }

    public int getDefaultTownElectionIntervalDays() {
        return configuration.getDefaultTownElectionIntervalDays();
    }

    public int getTownElectionDurationDays() {
        return configuration.getTownElectionDurationDays();
    }

    private void registerSerializers() {
        ConfigurationSerialization.registerClass(com.thatguycy.worlddynamicsengine.model.WarLedger.class);
        ConfigurationSerialization.registerClass(HonorsLedger.class, "HonorsLedger");
        ConfigurationSerialization.registerClass(WDEGuild.class, "WDEGuild");
        ConfigurationSerialization.registerClass(WDEGuildOrder.class, "WDEGuildOrder");
        ConfigurationSerialization.registerClass(PlayerGiftLedger.class, "PlayerGiftLedger");
        ConfigurationSerialization.registerClass(InnBed.class, "InnBed");
        ConfigurationSerialization.registerClass(WDEtown.class, "WDEtown");
        ConfigurationSerialization.registerClass(WDEnation.class);
        ConfigurationSerialization.registerClass(com.thatguycy.worlddynamicsengine.model.DiplomaticLetter.class);
        ConfigurationSerialization.registerClass(com.thatguycy.worlddynamicsengine.model.NationChronicle.class);
        ConfigurationSerialization.registerClass(TownChronicle.class, "TownChronicle");
        ConfigurationSerialization.registerClass(IdeologyChronicle.class, "IdeologyChronicle");
        ConfigurationSerialization.registerClass(ChurchChronicle.class, "ChurchChronicle");
        ConfigurationSerialization.registerClass(WDEresident.class, "WDEresident");
        ConfigurationSerialization.registerClass(
                com.thatguycy.worlddynamicsengine.model.background.BackgroundStageSnapshot.class,
                "BackgroundStageSnapshot");
        ConfigurationSerialization.registerClass(WDEorg.class, "WDEorg");
        ConfigurationSerialization.registerClass(WDEreligion.class, "WDEreligion");
        ConfigurationSerialization.registerClass(com.thatguycy.worlddynamicsengine.model.WDEChurch.class, "WDEChurch");
        ConfigurationSerialization.registerClass(com.thatguycy.worlddynamicsengine.model.IdeologyCouncilProposal.class, "IdeologyCouncilProposal");
        ConfigurationSerialization.registerClass(com.thatguycy.worlddynamicsengine.model.IdeologyRitualDefinition.class, "IdeologyRitualDefinition");
        ConfigurationSerialization.registerClass(ContractRecord.class, "ContractRecord");
        ConfigurationSerialization.registerClass(
                com.thatguycy.worlddynamicsengine.model.DiplomacyDraft.class, "DiplomacyDraft");
    }

    private void readConfigSettings() {
        var flags = configuration.readConfigSettings();
        govEnabled = flags.govEnabled();
        orgEnabled = flags.orgEnabled();
        armyEnabled = flags.armyEnabled();
        religionEnabled = flags.religionEnabled();
        nationOrgLimit = flags.nationOrgLimit();
        userLang = flags.userLang();
    }

    private void initializeDataStorage() {
        dataStorageManager = new DataStorageManager(this);
        dataStorageManager.initialize();
    }

    private boolean checkDependencies() {
        return isTownyAvailable() && setupEconomy();
    }

    private boolean isTownyAvailable() {
        return getServer().getPluginManager().getPlugin("Towny") != null;
    }

    private boolean setupEconomy() {
        RegisteredServiceProvider<Economy> modernProvider =
                getServer().getServicesManager().getRegistration(Economy.class);
        economy = modernProvider == null ? null : modernProvider.getProvider();
        legacyEconomyProvider = economy == null ? findLegacyEconomyProvider() : null;
        if (economy == null && legacyEconomyProvider == null) {
            economyBridge = null;
            return false;
        }

        economyBridge = new EconomyBridge(this, economy, legacyEconomyProvider,
                getDefaultEconomyCurrency(), getCurrencyExchangeRates());
        if (economyBridge != null) {
            economyBridge.logConfiguredCurrencyStatus();
            configuration.validateConfiguredChargeCurrencies(economyBridge);
        }
        return economyBridge.hasProvider();
    }

    private Object findLegacyEconomyProvider() {
        try {
            Class<?> legacyEconomyType = Class.forName("net.milkbowl.vault.economy.Economy");
            RegisteredServiceProvider<?> provider =
                    getServer().getServicesManager().getRegistration(legacyEconomyType);
            return provider == null ? null : provider.getProvider();
        } catch (ClassNotFoundException | LinkageError ignored) {
            return null;
        }
    }

    private void registerCommands() {
        CommandRegistration.register(this, innManager);
    }

    private void registerListeners() {
        if (warScoringRegistry != null) {
            getServer().getPluginManager().registerEvents(warScoringRegistry, this);
        }
        if (bodyConditionManager != null) {
            getServer().getPluginManager().registerEvents(bodyConditionManager, this);
        }
        if (eventManager != null) {
            getServer().getPluginManager().registerEvents(eventManager, this);
        }
        if (playerMenuManager != null) {
            getServer().getPluginManager().registerEvents(playerMenuManager, this);
        }
        if (innManager != null) {
            getServer().getPluginManager().registerEvents(new InnListener(innManager), this);
        }
        getServer().getPluginManager().registerEvents(new TownyEventListener(this, orgManager, economyBridge), this);
        getServer().getPluginManager().registerEvents(new TownSpawnVisitListener(this), this);
        getServer().getPluginManager().registerEvents(new EnchantmentBookFilterListener(this), this);
        getServer().getPluginManager().registerEvents(new VillagerEnchantmentTradeListener(this), this);
        getServer().getPluginManager().registerEvents(new SpearDamageListener(this), this);
        if (guildManager != null) {
            getServer().getPluginManager().registerEvents(
                    new com.thatguycy.worlddynamicsengine.tools.listener.GuildFertilizerListener(
                            this, guildManager), this);
        }
        cultureModule.registerListeners();
        getServer().getPluginManager().registerEvents(new TownyLifecycleListener(this), this);
        getServer().getPluginManager().registerEvents(new NeutralityListener(this), this);
        getServer().getPluginManager().registerEvents(new com.thatguycy.worlddynamicsengine.listener.diplomacy.TradeSanctionListener(this, orgManager), this);
        if (getServer().getPluginManager().isPluginEnabled("QuickShop-Hikari")) {
            getServer().getPluginManager().registerEvents(
                    new QuickShopTradeAllianceDiscountListener(this), this);
            getLogger().info("QuickShop-Hikari trade-alliance discounts enabled.");
        }
        if (backgroundManager != null) {
            getServer().getPluginManager().registerEvents(
                    new PlayerBackgroundListener(this, getBackgroundSystem(), residentManager), this);
        }
        if (playerDropManager != null) {
            getServer().getPluginManager().registerEvents(new PlayerDropListener(playerDropManager), this);
        }
    }

    private void loadTownyDataOnStartup() {
        townManager.importExistingTownyTowns();
        nationManager.importExistingTownyNations();
        getLogger().info("Towny startup data loaded; runtime town and nation records are event-managed.");
    }

    private void registerPlaceholders() {
        if (!getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            getLogger().info("PlaceholderAPI not detected; WDER placeholders are inactive.");
            return;
        }
        moodPlaceholderIntegration = new MoodPlaceholderIntegration(this);
        if (moodPlaceholderIntegration.register()) {
            getLogger().info("PlaceholderAPI WDER expansion registered.");
        } else {
            getLogger().warning("Failed to register the PlaceholderAPI WDER expansion.");
            moodPlaceholderIntegration = null;
        }
    }

    private void startBackgroundTasks() {
        if (guildManager != null) guildManager.start();
        cultureModule.startActionTasks();
        if (bodyConditionManager != null) bodyConditionManager.start();
        if (warScoreboardManager != null) warScoreboardManager.start();
        if (innManager != null) innManager.start();
        residentManager.syncWithTowny();
        cultureModule.startResidentTasks();
        warApplication.enforceNeutralityOnStartup();
        townManager.enableAutoSave();
        if (townWealthManager != null) townWealthManager.start();
        if (eventManager != null) eventManager.start();
        nationManager.enableAutoSave();
        residentManager.enableAutoSave();
        orgManager.enableAutoSave();
        warApplication.startCycles(this);
        cultureModule.startGovernanceTasks();
        if (backgroundManager != null) {
            getServer().getScheduler().runTask(this, () -> getServer().getOnlinePlayers().forEach(player -> {
                getBackgroundSystem().applyPendingBonuses(player);
                getBackgroundSystem().promptSelectionIfNeeded(player);
            }));
        }
        cultureModule.scheduleRegistryReloads();
    }

    private void logStartupBanner() {
        getLogger().info("gov=" + govEnabled + ", org=" + orgEnabled + ", army=" + armyEnabled + ", locale=" + userLang);

        new BukkitRunnable() {
            @Override
            public void run() {
                getLogger().info("================ " + PLUGIN_BRAND_EN + " ================");
                getLogger().info(PLUGIN_BRAND_ZH);
                getLogger().info("Upstream: https://github.com/stoleyourharvs/WorldDynamics-Engine");
                getLogger().info("Version: " + getDescription().getVersion());
                getLogger().info("Latest Release: " + fetchLatestVersion());
                getLogger().info("Crafting Complex Worlds, Shaping Geopolitical Adventures.");
                getLogger().info("===========================================================");
            }
        }.runTaskAsynchronously(this);
    }

    public synchronized ReloadResult reloadPluginState() {
        String storageSignatureBeforeReload = configuration.buildStorageSignature();

        cultureModule.prepareReload();
        if (eventManager != null) eventManager.stop();
        if (warScoreboardManager != null) warScoreboardManager.clearAll();
        if (innManager != null) innManager.refundPending();
        saveRuntimeState();
        reloadConfig();
        configuration.loadAndMigrate();
        loadLocales();
        if (tynanTextCompositionManager != null) {
            tynanTextCompositionManager.reload();
        }
        readConfigSettings();
        if (governmentPositionRegistry != null) {
            governmentPositionRegistry.reloadBuiltInDefinitions();
        }
        if (nationGovernmentRegistry != null) {
            nationGovernmentRegistry.reloadBuiltInGovernments();
            nationGovernmentRegistry.reconcileMissingDefinitions();
        }
        if (warTruceClock != null) warTruceClock.reload();
        if (nationHistoryManager != null) {
            nationHistoryManager.reload();
            nationHistoryManager.initialize();
        }
        if (townHistoryManager != null) {
            townHistoryManager.reload();
            townHistoryManager.initialize();
        }
        cultureModule.reloadHistory();
        if (playerDropManager != null) {
            playerDropManager.reloadDefinitions();
        }
        if (eventManager != null) {
            eventManager.reload();
        }
        cultureModule.reloadDefinitions();
        if (guildManager != null) guildManager.reloadConfiguration();
        if (guildSkillTreeFontPack != null) guildSkillTreeFontPack.reload();
        if (backgroundManager == null && residentManager != null) {
            backgroundManager = new BackgroundManager(this, residentManager);
            getServer().getServicesManager().register(
                    BackgroundSystem.class, backgroundManager, this, ServicePriority.Normal);
        } else if (backgroundManager != null) {
            backgroundManager.reloadDefinitions();
        }
        BackgroundSystem activeBackgroundSystem = getBackgroundSystem();
        if (activeBackgroundSystem != null && activeBackgroundSystem != backgroundManager) {
            activeBackgroundSystem.reload();
        }

        if (!checkDependencies()) {
            throw new IllegalStateException("Missing Towny or a Vault/VaultUnlocked economy provider after reload.");
        }

        if (innManager != null) {
            innManager.refundPending();
            innManager.reload();
        }
        getServer().getScheduler().cancelTasks(this);
        HandlerList.unregisterAll(this);

        if (governmentPositionRegistry != null) {
            governmentPositionRegistry.registerLifecycleEvents();
            governmentPositionRegistry.refreshAllOnlinePermissions();
        }
        if (playerMenuManager != null) playerMenuManager.reload();
        registerCommands();
        registerListeners();
        startBackgroundTasks();
        cultureModule.evaluateOnlinePlayersNow();

        boolean storageChanged = !storageSignatureBeforeReload.equals(configuration.buildStorageSignature());
        return new ReloadResult(storageChanged);
    }

    private void saveRuntimeState() {
        if (townManager != null) {
            townManager.saveTowns();
        }
        if (nationManager != null) {
            nationManager.saveNations();
        }
        if (residentManager != null) {
            residentManager.saveResidents();
        }
        if (orgManager != null) {
            orgManager.saveOrganizations();
        }
        if (warManager != null) {
            warManager.saveLedger();
        }
        cultureModule.save();
    }

    private String fetchLatestVersion() {
        HttpURLConnection connection = null;
        try {
            URL url = new URL("https://api.github.com/repos/stoleyourharvs/WorldDynamics-Engine/releases/latest");
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(3000);
            connection.setReadTimeout(3000);
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            connection.setRequestProperty("User-Agent", PLUGIN_BRAND_EN);

            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                return "Unavailable";
            }
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8))) {
                StringBuilder response = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    response.append(line);
                }
                Matcher matcher = RELEASE_TAG_PATTERN.matcher(response);
                return matcher.find() ? matcher.group(1) : "Unknown";
            }
        } catch (Exception e) {
            getLogger().warning("Failed to fetch the latest version: " + e.getMessage());
            return "Unknown";
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private void loadLocales() {
        messages.reload(getDataFolder());
    }

    public String getLocaleMessage(String locale, String key) {
        return messages.get(locale, key);
    }

    public String getLocaleMessage(String key) {
        return getLocaleMessage(userLang, key);
    }

    public String formatLocaleMessage(String locale, String key, Object... args) {
        return messages.format(locale, key, args);
    }

    public String formatLocaleMessage(String key, Object... args) {
        return formatLocaleMessage(userLang, key, args);
    }

    /**
     * 返回热重载结果，标明存储配置是否变化以提示服务器重启。
     */
    public record ReloadResult(boolean storageChanged) {
    }

}
