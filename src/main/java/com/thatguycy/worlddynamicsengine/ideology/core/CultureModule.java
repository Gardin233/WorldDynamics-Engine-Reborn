package com.thatguycy.worlddynamicsengine.ideology.core;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.listener.ideology.AnimalKillingDoctrineListener;
import com.thatguycy.worlddynamicsengine.listener.ideology.ArmorDoctrineListener;
import com.thatguycy.worlddynamicsengine.listener.ideology.DoctrineBuffListener;
import com.thatguycy.worlddynamicsengine.listener.ideology.FoodDoctrineListener;
import com.thatguycy.worlddynamicsengine.listener.ideology.IdeologyRitualListener;
import com.thatguycy.worlddynamicsengine.listener.ideology.IdeologyTreasuryListener;
import com.thatguycy.worlddynamicsengine.manager.history.IdeologyHistoryManager;
import java.util.UUID;
import org.bukkit.event.Listener;
import com.thatguycy.worlddynamicsengine.manager.ideology.alchemy.PotionDoctrineManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.doctrine.AnimalKillingDoctrineManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.doctrine.AnimalPersonhoodLeashManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.doctrine.AnimalResonanceDoctrineManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.doctrine.BondingPainDoctrineManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.doctrine.ComfortDoctrineManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.doctrine.DimensionTravelDoctrineManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.doctrine.DisplayOfHeadsDoctrineManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.doctrine.FieldBattleDoctrineManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.doctrine.FoodDoctrineManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.doctrine.IndoorsDoctrineManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.doctrine.LightingDoctrineManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.doctrine.LoggingTreesDoctrineManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.doctrine.MiningDoctrineManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.doctrine.MulticulturalismDoctrineManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.doctrine.RanchingDoctrineManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.doctrine.RoughingItDoctrineManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.doctrine.WarMoodDoctrineManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.governance.IdeologyChurchManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.governance.IdeologyTreasuryManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.governance.GoldenBullManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.governance.IdeologyActionManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.inspiration.InspirationManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.mood.MentalCollapseManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.mood.MoodManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.mood.NonhumanizationMoodManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.effect.PersistentEffectManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.ritual.IdeologyRitualManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.ritual.RitualMoodDoctrineManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.religion.FaithConflictManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.religion.ReligionManager;

/** 管理文化服务及其生命周期；具体业务规则由各管理器负责。 */
public final class CultureModule {
    private final WorldDynamicsEngine plugin;
    private ReligionManager religionManager;
    private IdeologyChurchManager ideologyChurchManager;
    private IdeologyTreasuryManager ideologyTreasuryManager;
    private GoldenBullManager goldenBullManager;
    private IdeologyRitualManager ideologyRitualManager;
    private RitualMoodDoctrineManager ritualMoodDoctrineManager;
    private FoodDoctrineManager foodDoctrineManager;
    private IdeologyActionManager actionManager;
    private AnimalKillingDoctrineManager animalKillingDoctrineManager;
    private AnimalResonanceDoctrineManager animalResonanceDoctrineManager;
    private AnimalPersonhoodLeashManager animalPersonhoodLeashManager;
    private PersistentEffectManager persistentEffectManager;
    private MoodManager moodManager;
    private BondingPainDoctrineManager bondingPainDoctrineManager;
    private ComfortDoctrineManager comfortDoctrineManager;
    private DimensionTravelDoctrineManager dimensionTravelDoctrineManager;
    private RoughingItDoctrineManager roughingItDoctrineManager;
    private LightingDoctrineManager lightingDoctrineManager;
    private IndoorsDoctrineManager indoorsDoctrineManager;
    private MiningDoctrineManager miningDoctrineManager;
    private LoggingTreesDoctrineManager loggingTreesDoctrineManager;
    private PotionDoctrineManager potionDoctrineManager;
    private DisplayOfHeadsDoctrineManager displayOfHeadsDoctrineManager;
    private FieldBattleDoctrineManager fieldBattleDoctrineManager;
    private MulticulturalismDoctrineManager multiculturalismDoctrineManager;
    private WarMoodDoctrineManager warMoodDoctrineManager;
    private RanchingDoctrineManager ranchingDoctrineManager;
    private FaithConflictManager faithConflictManager;
    private MentalCollapseManager mentalCollapseManager;
    private NonhumanizationMoodManager nonhumanizationMoodManager;
    private InspirationManager inspirationManager;
    private ArmorDoctrineListener armorDoctrineListener;
    private IdeologyHistoryManager ideologyHistoryManager;

    // 构造期间不得调用插件的 getter：模块会先发布，再初始化各项服务。
    public CultureModule(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
    }

    public void initializeDefinitions() {
        foodDoctrineManager = new FoodDoctrineManager(plugin);
    }

    public void initializeCore() {
        religionManager = new ReligionManager(plugin);
        ideologyChurchManager = new IdeologyChurchManager(plugin);
        ideologyRitualManager = new IdeologyRitualManager(plugin);
        persistentEffectManager = new PersistentEffectManager(plugin);
        moodManager = new MoodManager(plugin);
        ritualMoodDoctrineManager = new RitualMoodDoctrineManager(plugin);
        actionManager = new IdeologyActionManager(plugin);
        religionManager.reconcileAllExcommunicationMoodEffects();
    }

    public void initializeActions() {
        warMoodDoctrineManager = new WarMoodDoctrineManager(plugin);
        bondingPainDoctrineManager = new BondingPainDoctrineManager(plugin);
        comfortDoctrineManager = new ComfortDoctrineManager(plugin);
        dimensionTravelDoctrineManager = new DimensionTravelDoctrineManager(plugin);
        roughingItDoctrineManager = new RoughingItDoctrineManager(plugin);
        lightingDoctrineManager = new LightingDoctrineManager(plugin);
        indoorsDoctrineManager = new IndoorsDoctrineManager(plugin);
        miningDoctrineManager = new MiningDoctrineManager(plugin);
        loggingTreesDoctrineManager = new LoggingTreesDoctrineManager(plugin);
        potionDoctrineManager = new PotionDoctrineManager(plugin);
        displayOfHeadsDoctrineManager = new DisplayOfHeadsDoctrineManager(plugin);
        fieldBattleDoctrineManager = new FieldBattleDoctrineManager(plugin);
        multiculturalismDoctrineManager = new MulticulturalismDoctrineManager(plugin);
        ranchingDoctrineManager = new RanchingDoctrineManager(plugin);
        faithConflictManager = new FaithConflictManager(plugin);
    }

    public void initializeEffects() {
        mentalCollapseManager = new MentalCollapseManager(plugin);
        nonhumanizationMoodManager = new NonhumanizationMoodManager(plugin);
        animalKillingDoctrineManager = new AnimalKillingDoctrineManager(plugin);
        animalResonanceDoctrineManager = new AnimalResonanceDoctrineManager(plugin);
        animalPersonhoodLeashManager = new AnimalPersonhoodLeashManager(plugin);
    }

    public void initializeTreasury() {
        ideologyTreasuryManager = new IdeologyTreasuryManager(plugin);
        goldenBullManager = new GoldenBullManager(plugin);
    }

    public void initializeHistory() {
        ideologyHistoryManager = new IdeologyHistoryManager(plugin);
        ideologyHistoryManager.initialize();
    }

    public void registerListeners() {
        register(faithConflictManager);
        register(bondingPainDoctrineManager);
        register(comfortDoctrineManager);
        register(dimensionTravelDoctrineManager);
        register(roughingItDoctrineManager);
        register(lightingDoctrineManager);
        register(indoorsDoctrineManager);
        register(miningDoctrineManager);
        register(loggingTreesDoctrineManager);
        register(potionDoctrineManager);
        register(displayOfHeadsDoctrineManager);
        register(fieldBattleDoctrineManager);
        register(multiculturalismDoctrineManager);
        register(ranchingDoctrineManager);
        register(new IdeologyTreasuryListener(plugin));
        register(new IdeologyRitualListener(ideologyRitualManager));
        register(actionManager);
        register(new DoctrineBuffListener(persistentEffectManager));
        register(new AnimalKillingDoctrineListener(animalKillingDoctrineManager));
        register(animalResonanceDoctrineManager);
        register(animalPersonhoodLeashManager);
        animalPersonhoodLeashManager.start();
        inspirationManager = new InspirationManager(plugin);
        register(inspirationManager);
        inspirationManager.initializeOnlinePlayers();
        armorDoctrineListener = new ArmorDoctrineListener(
                plugin, plugin.getResidentManager(), religionManager, moodManager);
        register(armorDoctrineListener);
        armorDoctrineListener.initializeOnlinePlayers();
        register(mentalCollapseManager);
        mentalCollapseManager.initializeOnlinePlayers();
        register(nonhumanizationMoodManager);
        register(new FoodDoctrineListener(plugin));
    }

    private void register(Listener listener) {
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
    }

    public void startActionTasks() {
        if (persistentEffectManager != null) persistentEffectManager.start();
        if (goldenBullManager != null) goldenBullManager.start();
        if (moodManager != null) moodManager.start();
        if (potionDoctrineManager != null) potionDoctrineManager.start();
        if (ritualMoodDoctrineManager != null) ritualMoodDoctrineManager.start();
        if (bondingPainDoctrineManager != null) bondingPainDoctrineManager.start();
        if (comfortDoctrineManager != null) comfortDoctrineManager.start();
        if (dimensionTravelDoctrineManager != null) dimensionTravelDoctrineManager.start();
        if (warMoodDoctrineManager != null) warMoodDoctrineManager.start();
        if (lightingDoctrineManager != null) lightingDoctrineManager.start();
        if (indoorsDoctrineManager != null) indoorsDoctrineManager.start();
        if (displayOfHeadsDoctrineManager != null) displayOfHeadsDoctrineManager.start();
        if (multiculturalismDoctrineManager != null) multiculturalismDoctrineManager.start();
    }

    public void startResidentTasks() {
        if (nonhumanizationMoodManager != null) nonhumanizationMoodManager.start();
    }

    public void startGovernanceTasks() {
        religionManager.enableAutoSave();
        if (ideologyChurchManager != null) ideologyChurchManager.startTasks();
    }

    public void scheduleRegistryReloads() {
        if (religionManager == null) return;
        plugin.getServer().getScheduler().runTask(plugin, () -> religionManager.reloadMemeRegistry());
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            religionManager.reloadDoctrineRegistry();
            if (dimensionTravelDoctrineManager != null) {
                dimensionTravelDoctrineManager.onRegistryReload();
            }
        });
    }

    public void prepareReload() {
        if (persistentEffectManager != null) persistentEffectManager.clearAll();
        if (mentalCollapseManager != null) mentalCollapseManager.stopTasks();
        if (ideologyRitualManager != null) ideologyRitualManager.cancelAll();
    }

    public void reloadHistory() {
        if (ideologyHistoryManager != null) {
            ideologyHistoryManager.reload();
            ideologyHistoryManager.initialize();
        }
    }

    public void reloadDefinitions() {
        if (foodDoctrineManager != null) foodDoctrineManager.reload();
        if (animalKillingDoctrineManager != null) animalKillingDoctrineManager.reload();
        if (miningDoctrineManager != null) miningDoctrineManager.reload();
        if (loggingTreesDoctrineManager != null) loggingTreesDoctrineManager.reload();
        if (potionDoctrineManager != null) potionDoctrineManager.reload();
        if (ideologyRitualManager != null) ideologyRitualManager.reload();
        if (goldenBullManager != null) goldenBullManager.reload();
        if (religionManager != null) religionManager.reconcileAllExcommunicationMoodEffects();
        if (dimensionTravelDoctrineManager != null) {
            dimensionTravelDoctrineManager.onRegistryReload();
        }
    }

    public void evaluateOnlinePlayersNow() {
        if (moodManager != null) moodManager.evaluateOnlinePlayersNow();
    }

    public void stop() {
        if (nonhumanizationMoodManager != null) nonhumanizationMoodManager.stop();
        if (dimensionTravelDoctrineManager != null) dimensionTravelDoctrineManager.stop();
        if (inspirationManager != null) inspirationManager.stopTasks();
        if (potionDoctrineManager != null) potionDoctrineManager.stop();
        prepareReload();
    }

    public void save() {
        if (religionManager != null) religionManager.saveReligions();
        if (ideologyChurchManager != null) ideologyChurchManager.saveAll();
    }

    public void refreshArmorForPlayer(UUID residentUuid) {
        if (armorDoctrineListener == null || residentUuid == null) return;
        var player = plugin.getServer().getPlayer(residentUuid);
        if (player != null) armorDoctrineListener.refreshPlayer(player);
    }

    public void refreshArmorForReligion(String religionName) {
        if (armorDoctrineListener != null) armorDoctrineListener.refreshReligion(religionName);
    }

    public ReligionManager getReligionManager() { return religionManager; }
    public IdeologyChurchManager getIdeologyChurchManager() { return ideologyChurchManager; }
    public IdeologyRitualManager getIdeologyRitualManager() { return ideologyRitualManager; }
    public RitualMoodDoctrineManager getRitualMoodDoctrineManager() { return ritualMoodDoctrineManager; }
    public IdeologyTreasuryManager getIdeologyTreasuryManager() { return ideologyTreasuryManager; }
    public GoldenBullManager getGoldenBullManager() { return goldenBullManager; }
    public FoodDoctrineManager getFoodDoctrineManager() { return foodDoctrineManager; }
    public PotionDoctrineManager getPotionDoctrineManager() { return potionDoctrineManager; }
    public IdeologyActionManager getIdeologyActionManager() { return actionManager; }
    public PersistentEffectManager getPersistentEffectManager() { return persistentEffectManager; }
    public MoodManager getMoodManager() { return moodManager; }
    public WarMoodDoctrineManager getWarMoodDoctrineManager() { return warMoodDoctrineManager; }
    public BondingPainDoctrineManager getBondingPainDoctrineManager() { return bondingPainDoctrineManager; }
    public FaithConflictManager getFaithConflictManager() { return faithConflictManager; }
    public MentalCollapseManager getMentalCollapseManager() { return mentalCollapseManager; }
    public NonhumanizationMoodManager getNonhumanizationMoodManager() { return nonhumanizationMoodManager; }
    public InspirationManager getInspirationManager() { return inspirationManager; }
    public RanchingDoctrineManager getRanchingDoctrineManager() { return ranchingDoctrineManager; }
    public ArmorDoctrineListener getArmorDoctrineListener() { return armorDoctrineListener; }
    public AnimalKillingDoctrineManager getAnimalKillingDoctrineManager() { return animalKillingDoctrineManager; }
    public AnimalResonanceDoctrineManager getAnimalResonanceDoctrineManager() { return animalResonanceDoctrineManager; }
    public IdeologyHistoryManager getIdeologyHistoryManager() { return ideologyHistoryManager; }
}
