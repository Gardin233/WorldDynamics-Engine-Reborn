package com.thatguycy.worlddynamicsengine.manager.ideology.doctrine;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.model.WDEresident;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.ToIntBiFunction;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.Material;
import com.thatguycy.worlddynamicsengine.ideology.mood.DoctrineMoodEntry;
import com.thatguycy.worlddynamicsengine.ideology.mood.MoodChangeResolver;

/**
 * 加载原版及 CE 食物映射，并根据个人饮食戒律调整心情。
 */
public final class FoodDoctrineManager {
    /**
     * 定义素食、肉食、人肉和血食四类映射标签；标签本身不会使物品变得可食用。
     */
    public enum FoodCategory { VEGETARIAN, MEAT, HUMAN_MEAT, BLOOD }
    /** 独立于食物类型的品质等级；品质清单不会改变素食、肉食等分类。 */
    public enum FoodTier { FINE, LUXURY, DISGUSTING }
    /** 保存饮食规则是否适用、心情增减值及所有违规项。 */
    public record Assessment(boolean applicable, int compliantCount, int compliantMoodWeight,
                             int violationMoodWeight, int compliantMoodChange, int violationMoodChange,
                             List<String> violations, List<DoctrineMoodEntry> moodEntries) {
        public Assessment(boolean applicable, int compliantCount, int compliantMoodWeight,
                          int violationMoodWeight, int compliantMoodChange, int violationMoodChange,
                          List<String> violations) {
            this(applicable, compliantCount, compliantMoodWeight, violationMoodWeight,
                    compliantMoodChange, violationMoodChange, violations, List.of());
        }

        public boolean compliant() { return applicable && violations.isEmpty(); }
        public int violationCount() { return violations.size(); }
    }
    private final WorldDynamicsEngine plugin;
    private Map<Material, FoodCategory> vanilla = Map.of();
    private Map<String, FoodCategory> craftengine = Map.of();
    private Map<Material, FoodTier> vanillaTiers = Map.of();
    private Map<String, FoodTier> craftengineTiers = Map.of();
    private boolean enabled;
    private boolean qualityEnabled;
    private int fineMoodBonus;
    private int luxuryMoodBonus;
    private int disgustingMoodPenalty;
    private long qualityDurationMillis;

    public FoodDoctrineManager(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        File file = new File(plugin.getDataFolder(), "config/culture/foods.yml");
        if (!file.exists()) plugin.saveResource("config/culture/foods.yml", false);
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        boolean changed = false;
        if (config.contains("effects")) {
            config.set("effects", null);
            changed = true;
        }
        changed |= addMissingQualityDefaults(config);
        for (var entry : Map.<String, Object>of("enabled", true).entrySet()) {
            if (!config.contains(entry.getKey())) {
                config.set(entry.getKey(), entry.getValue());
                changed = true;
            }
        }
        if (changed) {
            try { config.save(file); }
            catch (java.io.IOException ex) { plugin.getLogger().warning("Failed to save food defaults: " + ex.getMessage()); }
        }
        enabled = config.getBoolean("enabled", true);
        Map<Material, FoodCategory> loadedVanilla = new EnumMap<>(Material.class);
        Map<String, FoodCategory> loadedCe = new LinkedHashMap<>();
        for (String type : List.of("vanilla", "craftengine")) {
            var section = config.getConfigurationSection("mapping." + type);
            if (section == null) continue;
            for (var entry : section.getValues(false).entrySet()) {
                FoodCategory category;
                try { category = FoodCategory.valueOf(String.valueOf(entry.getValue()).trim().toUpperCase(Locale.ROOT)); }
                catch (IllegalArgumentException ex) {
                    plugin.getLogger().warning("Invalid food category for " + type + ":" + entry.getKey());
                    continue;
                }
                if (type.equals("craftengine")) loadedCe.put(entry.getKey().trim(), category);
                else {
                    Material material = matchConfiguredMaterial(entry.getKey());
                    if (material == null || material.isAir()) {
                        plugin.getLogger().warning("Invalid vanilla food mapping: " + entry.getKey());
                    } else loadedVanilla.put(material, category);
                }
            }
        }
        vanilla = Collections.unmodifiableMap(loadedVanilla);
        craftengine = Collections.unmodifiableMap(loadedCe);

        qualityEnabled = config.getBoolean("quality.enabled", true);
        fineMoodBonus = configuredMoodBonus(config.getInt("quality.fine.moodBonus", 5));
        luxuryMoodBonus = configuredMoodBonus(config.getInt("quality.luxury.moodBonus", 10));
        disgustingMoodPenalty = configuredMoodBonus(config.getInt("quality.disgusting.moodPenalty", 5));
        long durationMinutes = Math.max(0L, Math.min(3650L * 24L * 60L,
                config.getLong("quality.durationMinutes", 30L)));
        qualityDurationMillis = durationMinutes * 60_000L;
        Map<Material, FoodTier> loadedVanillaTiers = new EnumMap<>(Material.class);
        Map<String, FoodTier> loadedCraftEngineTiers = new LinkedHashMap<>();
        for (FoodTier tier : FoodTier.values()) {
            String tierPath = "quality." + tier.name().toLowerCase(Locale.ROOT);
            for (String materialName : config.getStringList(tierPath + ".vanilla")) {
                Material material = matchConfiguredMaterial(materialName);
                if (material == null || material.isAir()) {
                    plugin.getLogger().warning("Invalid vanilla food tier mapping: " + materialName);
                } else {
                    loadedVanillaTiers.put(material, tier);
                }
            }
            for (String itemId : config.getStringList(tierPath + ".craftengine")) {
                if (itemId != null && !itemId.isBlank()) {
                    loadedCraftEngineTiers.put(itemId.trim(), tier);
                }
            }
        }
        vanillaTiers = Collections.unmodifiableMap(loadedVanillaTiers);
        craftengineTiers = Collections.unmodifiableMap(loadedCraftEngineTiers);
    }

    private boolean addMissingQualityDefaults(YamlConfiguration config) {
        try (InputStream input = plugin.getResource("config/culture/foods.yml")) {
            if (input == null) {
                return false;
            }
            YamlConfiguration defaults = YamlConfiguration.loadConfiguration(
                    new InputStreamReader(input, StandardCharsets.UTF_8));
            boolean changed = false;
            for (String path : List.of(
                    "quality.enabled",
                    "quality.durationMinutes",
                    "quality.fine.moodBonus",
                    "quality.fine.vanilla",
                    "quality.fine.craftengine",
                    "quality.luxury.moodBonus",
                    "quality.luxury.vanilla",
                    "quality.luxury.craftengine",
                    "quality.disgusting.moodPenalty",
                    "quality.disgusting.vanilla",
                    "quality.disgusting.craftengine")) {
                if (!config.contains(path) && defaults.contains(path)) {
                    config.set(path, defaults.get(path));
                    changed = true;
                }
            }
            return changed;
        } catch (IOException exception) {
            plugin.getLogger().warning("Failed to load food quality defaults: " + exception.getMessage());
            return false;
        }
    }

    private int configuredMoodBonus(int value) {
        return Math.max(0, Math.min(100, value));
    }

    static Material matchConfiguredMaterial(String name) {
        if (name == null || name.isBlank()) return null;
        return Material.matchMaterial(name.trim());
    }

    public FoodCategory classify(ItemStack item) {
        if (item == null || item.getType().isAir()) return null;
        var ce = plugin.getCraftEngineIntegration();
        String id = ce == null ? null : ce.getItemId(item);
        return classifyId(item.getType(), id);
    }

    public FoodTier classifyTier(ItemStack item) {
        if (item == null || item.getType().isAir()) return null;
        var ce = plugin.getCraftEngineIntegration();
        String id = ce == null ? null : ce.getItemId(item);
        return classifyTierId(item.getType(), id);
    }

    // 已识别的 CE 物品不得继承其原版基础材料的分类。
    public FoodCategory classifyId(Material material, String ceId) {
        return ceId == null ? vanilla.get(material) : craftengine.get(ceId);
    }

    // 已识别的 CE 物品不得继承其原版基础材料的等级。
    public FoodTier classifyTierId(Material material, String ceId) {
        return ceId == null ? vanillaTiers.get(material) : craftengineTiers.get(ceId);
    }

    public void apply(Player player, FoodCategory category) {
        apply(player, category, null);
    }

    public void apply(Player player, FoodCategory category, FoodTier tier) {
        if (!enabled || !plugin.religionEnabled || category == null
                || player == null || !player.isOnline() || player.isDead()) {
            return;
        }
        var collapseManager = plugin.getMentalCollapseManager();
        if (collapseManager != null && collapseManager.suppressesFoodMoodChanges(player)) return;
        var resident = plugin.getResidentManager().getResident(player.getUniqueId());
        if (!shouldApplyFoodMoodChange(resident)) return;
        Assessment assessment = new Assessment(false, 0, 0, 0, 0, 0, List.of());
        Map<String, String> attitudes = plugin.getReligionManager().getMoodDoctrineAttitudes(resident);
        String instantAction = category == FoodCategory.HUMAN_MEAT ? "humanMeat" : null;
        assessment = evaluate(category, attitudes, plugin.getReligionManager()::getDoctrineMoodWeight,
                (doctrine, attitude, compliant) -> plugin.getReligionManager()
                        .getDoctrineMoodChangePerWeight(doctrine, attitude, compliant, instantAction));
        if (assessment.applicable()) {
            for (DoctrineMoodEntry entry : assessment.moodEntries()) {
                plugin.getMoodManager().applyDoctrineMoodChanges(player,
                        entry.compliant() ? entry.moodChange() : 0,
                        entry.compliant() ? 0 : entry.moodChange(),
                        entry.source());
            }
        }
        for (String doctrine : assessment.violations()) {
            if (plugin.getPlayerMenuManager() != null) {
                plugin.getPlayerMenuManager().sendDoctrineViolation(player, doctrine);
            }
        }
        if (qualityEnabled && tier != null && qualityDurationMillis > 0
                && shouldApplyTierMoodChange(assessment)) {
            int moodChange = tierMoodChange(tier, fineMoodBonus, luxuryMoodBonus, disgustingMoodPenalty);
            String source = "food:" + tier.name().toLowerCase(Locale.ROOT);
            plugin.getMoodManager().applyTemporaryMoodChange(
                    player.getUniqueId(), source, moodChange, qualityDurationMillis);
        }
    }

    static boolean shouldApplyFoodMoodChange(WDEresident resident) {
        return resident != null && !resident.isDehumanized();
    }

    static boolean shouldApplyTierMoodChange(Assessment assessment) {
        return assessment != null && assessment.violations().isEmpty();
    }

    static int tierMoodChange(FoodTier tier, int fineMoodBonus, int luxuryMoodBonus,
                              int disgustingMoodPenalty) {
        if (tier == null) return 0;
        return switch (tier) {
            case FINE -> Math.max(0, Math.min(100, fineMoodBonus));
            case LUXURY -> Math.max(0, Math.min(100, luxuryMoodBonus));
            case DISGUSTING -> -Math.max(0, Math.min(100, disgustingMoodPenalty));
        };
    }

    public static Assessment evaluate(FoodCategory category, Map<String, String> attitudes) {
        return evaluate(category, attitudes, (doctrineId, attitudeId) -> 1,
                (doctrineId, attitudeId, compliant) -> 1);
    }

    public static Assessment evaluate(FoodCategory category, Map<String, String> attitudes,
                                      ToIntBiFunction<String, String> moodWeight) {
        return evaluate(category, attitudes, moodWeight, (doctrineId, attitudeId, compliant) -> 1);
    }

    public static Assessment evaluate(FoodCategory category, Map<String, String> attitudes,
                                      ToIntBiFunction<String, String> moodWeight,
                                      MoodChangeResolver moodChangeResolver) {
        if (category == null || attitudes == null) return new Assessment(false, 0, 0, 0, 0, 0, List.of());
        List<String> violations = new ArrayList<>();
        int compliantCount = 0;
        int compliantMoodWeight = 0;
        int violationMoodWeight = 0;
        int compliantMoodChange = 0;
        int violationMoodChange = 0;
        boolean applicable = false;
        List<DoctrineMoodEntry> moodEntries = new ArrayList<>();
        boolean hasCannibalismDoctrine = category == FoodCategory.HUMAN_MEAT
                && attitudes.keySet().stream().anyMatch(id -> matches(id, "cannibalism"));
        for (var entry : attitudes.entrySet()) {
            String id = entry.getKey();
            String attitude = entry.getValue();
            if (attitude == null) continue;
            attitude = attitude.substring(attitude.lastIndexOf('/') + 1);
            Boolean compliant = null;
            if (matches(id, "meat_eating") && category != FoodCategory.BLOOD && !hasCannibalismDoctrine) {
                if (Set.of("abhor_meat", "fear_meat", "disgust_meat").contains(attitude))
                    compliant = category == FoodCategory.VEGETARIAN;
                else if (Set.of("anti_vegetarian_disgust", "anti_vegetarian_hate", "anti_vegetarian_abhor").contains(attitude))
                    compliant = category != FoodCategory.VEGETARIAN;
                else if (Set.of("neutral", "unrestricted").contains(attitude)) compliant = true;
            } else if ((matches(id, "cannibalism") && category == FoodCategory.HUMAN_MEAT)
                    || (matches(id, "blood_feeding") && category == FoodCategory.BLOOD)) {
                if (Set.of("abhor", "fear", "disgust", "forbidden", "taboo").contains(attitude)) compliant = false;
                else if (Set.of("accept", "enjoy", "crave", "greedy", "neutral", "unrestricted").contains(attitude)) compliant = true;
            }
            if (compliant != null) {
                applicable = true;
                int weight = Math.max(0, moodWeight.applyAsInt(id, entry.getValue()));
                if (!compliant) {
                    violations.add(id);
                    violationMoodWeight += weight;
                    int moodChange = weight
                            * Math.max(0, moodChangeResolver.getPerWeightChange(id, entry.getValue(), false));
                    violationMoodChange += moodChange;
                    moodEntries.add(new DoctrineMoodEntry(id, entry.getValue(), false, moodChange));
                } else {
                    compliantCount++;
                    compliantMoodWeight += weight;
                    int moodChange = weight
                            * Math.max(0, moodChangeResolver.getPerWeightChange(id, entry.getValue(), true));
                    compliantMoodChange += moodChange;
                    moodEntries.add(new DoctrineMoodEntry(id, entry.getValue(), true, moodChange));
                }
            }
        }
        return new Assessment(applicable, compliantCount, compliantMoodWeight, violationMoodWeight,
                compliantMoodChange, violationMoodChange, List.copyOf(violations), List.copyOf(moodEntries));
    }

    private static boolean matches(String id, String path) {
        return id.endsWith(":wder/" + path) || id.endsWith(":wde/" + path);
    }
}
