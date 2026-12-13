package com.thatguycy.worlddynamicsengine.manager.ideology.governance;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.integration.seasons.RealisticSeasonsIntegration;
import com.thatguycy.worlddynamicsengine.manager.economy.EconomyBridge;
import com.thatguycy.worlddynamicsengine.manager.organization.WarManager;
import com.thatguycy.worlddynamicsengine.model.WDEreligion;
import com.thatguycy.worlddynamicsengine.model.WDEresident;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffectType;

/** 管理教廷金玺诏书、发行周期、宣战激活及其常驻效果。 */
public final class GoldenBullManager {
    public static final String FIGHT_FOR_FAITH = "fight_for_faith";
    public static final String DIVINE_RIGHT = "divine_right";

    public enum EffectType {
        HOLY_WAR_STRENGTH,
        AUTONOMY_EFFICIENCY,
        PERSISTENT_MOOD_BONUS,
        PERSISTENT_LUCK,
        CONVERSION_DISCOUNT
    }

    public record GoldenBullDefinition(
            String id,
            boolean enabled,
            EffectType effectType,
            String nameKey,
            String descriptionKey,
            int strengthLevel,
            int luckLevel,
            double efficiencyReduction,
            int moodBonus,
            BigDecimal conversionCostMultiplier) {}

    public enum IssueStatus {
        SUCCESS, NOT_FOUND, NOT_LEADER, SYNODAL, INVALID_BULL, DISABLED,
        PERIOD_LOCKED, TREASURY_DISABLED, INSUFFICIENT_TREASURY, STORAGE_ERROR
    }

    public record IssueResult(IssueStatus status, long remainingDays, BigDecimal balance) {}

    private static final long DAY_MILLIS = 86_400_000L;
    private static final String HOLY_WAR_SOURCE = "golden-bull:";
    private static final String POTION_SOURCE_PREFIX = "golden-bull-potion:";
    private static final String MOOD_SOURCE_PREFIX = "golden-bull-mood|";
    private static final long REFRESH_TICKS = 20L * 5L;
    private final WorldDynamicsEngine plugin;
    private final Map<String, GoldenBullDefinition> definitions = new LinkedHashMap<>();
    private final Map<UUID, WDEreligion> knownIdeologies = new LinkedHashMap<>();
    private final Set<String> trackedMoodBullIds = new LinkedHashSet<>();
    private final Set<String> trackedPotionBullIds = new LinkedHashSet<>();
    private RealisticSeasonsIntegration seasons;
    private long lastWarningAt;

    public GoldenBullManager(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
        loadDefinitions();
        reloadSeasons();
    }

    public void start() {
        activateForOngoingWars();
        refreshEffects();
        plugin.getServer().getScheduler().runTaskTimer(plugin, () -> refreshOnlineBuffs(),
                1L, REFRESH_TICKS);
    }

    public synchronized void reload() {
        for (GoldenBullDefinition definition : definitions.values()) {
            if (definition.effectType() == EffectType.PERSISTENT_MOOD_BONUS) {
                trackedMoodBullIds.add(definition.id());
            }
            if (definition.effectType() == EffectType.PERSISTENT_LUCK) {
                trackedPotionBullIds.add(definition.id());
            }
        }
        definitions.clear();
        loadDefinitions();
        reloadSeasons();
        refreshEffects();
    }

    public void refreshResident(UUID residentUuid) {
        if (residentUuid == null || plugin.getResidentManager() == null) return;
        WDEresident resident = plugin.getResidentManager().getResident(residentUuid);
        if (resident == null) return;
        refreshPersistentMood(resident);
        Player player = Bukkit.getPlayer(residentUuid);
        if (player != null) refreshOnlineBuffs(player);
    }

    public void refreshReligion(WDEreligion ideology) {
        if (ideology == null || plugin.getResidentManager() == null) return;
        for (WDEresident resident : plugin.getResidentManager().getAllResidents()) {
            if (resident.getReligionName() != null
                    && resident.getReligionName().equalsIgnoreCase(ideology.getReligionName())) {
                refreshPersistentMood(resident);
            }
        }
        refreshOnlineBuffs();
    }

    public synchronized List<GoldenBullDefinition> getDefinitions() {
        return List.copyOf(definitions.values());
    }

    public synchronized List<String> getConfiguredBullIds() {
        return List.copyOf(definitions.keySet());
    }

    public synchronized GoldenBullDefinition getDefinition(String bullId) {
        return bullId == null ? null : definitions.get(bullId.trim().toLowerCase(java.util.Locale.ROOT));
    }

    private void loadDefinitions() {
        ConfigurationSection registry = plugin.getIdeologyConfig()
                .getConfigurationSection("goldenBullTypes.registry");
        if (registry == null) return;
        for (String rawId : registry.getKeys(false)) {
            ConfigurationSection section = registry.getConfigurationSection(rawId);
            if (section == null) continue;
            String id = section.getString("id", rawId).trim().toLowerCase(java.util.Locale.ROOT);
            if (!id.matches("[a-z0-9_.-]+")) {
                plugin.getLogger().warning("Ignoring golden bull with invalid id: " + id);
                continue;
            }
            EffectType effectType;
            try {
                effectType = EffectType.valueOf(section.getString("effect", "")
                        .trim().toUpperCase(java.util.Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                plugin.getLogger().warning("Ignoring golden bull with unknown effect type: " + id);
                continue;
            }
            BigDecimal conversionMultiplier = readConversionMultiplier(section, id);
            GoldenBullDefinition definition = new GoldenBullDefinition(
                    id,
                    section.getBoolean("enabled", false),
                    effectType,
                    section.getString("nameKey", "golden_bull_name_" + id),
                    section.getString("descriptionKey", "golden_bull_description_" + id),
                    Math.max(1, Math.min(255, section.getInt("strengthLevel", 1))),
                    Math.max(1, Math.min(255, section.getInt("luckLevel", 1))),
                    boundedFraction(section.getDouble("efficiencyReduction", 0.10D)),
                    Math.max(-100, Math.min(100, section.getInt("moodBonus", 5))),
                    conversionMultiplier);
            definitions.put(id, definition);
            if (effectType == EffectType.PERSISTENT_MOOD_BONUS) trackedMoodBullIds.add(id);
            if (effectType == EffectType.PERSISTENT_LUCK) trackedPotionBullIds.add(id);
        }
    }

    private BigDecimal readConversionMultiplier(ConfigurationSection section, String id) {
        try {
            BigDecimal multiplier = new BigDecimal(section.getString("conversionCostMultiplier", "0.5"));
            return multiplier.max(BigDecimal.ZERO).min(BigDecimal.ONE);
        } catch (NumberFormatException ex) {
            plugin.getLogger().warning("Invalid conversionCostMultiplier for golden bull " + id
                    + "; using 0.5.");
            return new BigDecimal("0.5");
        }
    }

    private double boundedFraction(double value) {
        return Double.isFinite(value) ? Math.max(0D, Math.min(1D, value)) : 0D;
    }

    public synchronized IssueResult issue(Player actor, String ideologyName, String bullId) {
        WDEreligion ideology = plugin.getReligionManager().getReligion(ideologyName);
        if (ideology == null) return result(IssueStatus.NOT_FOUND, 0, BigDecimal.ZERO);
        if (actor == null || !actor.getUniqueId().equals(ideology.getPontiffUuid())) {
            return result(IssueStatus.NOT_LEADER, 0, ideology.getTreasuryBalance());
        }
        if (ideology.getGovernanceMode() == WDEreligion.GovernanceMode.SYNODAL) {
            return result(IssueStatus.SYNODAL, 0, ideology.getTreasuryBalance());
        }
        GoldenBullDefinition definition = getDefinition(bullId);
        if (definition == null) {
            return result(IssueStatus.INVALID_BULL, 0, ideology.getTreasuryBalance());
        }
        if (!definition.enabled()) {
            return result(IssueStatus.DISABLED, 0, ideology.getTreasuryBalance());
        }
        String cardinalTerm = cardinalTermKey(ideology);
        Map<String, Object> cooldown = Map.of();
        if (ideology.getGovernanceMode() == WDEreligion.GovernanceMode.LIFETIME) {
            long remaining = lifetimeCooldownRemaining(ideology);
            if (remaining > 0) {
                return result(IssueStatus.PERIOD_LOCKED, remaining, ideology.getTreasuryBalance());
            }
            cooldown = createCooldownEntry();
        } else if (cardinalTerm.equals(ideology.getLastCardinalBullTerm())) {
            return result(IssueStatus.PERIOD_LOCKED, 0, ideology.getTreasuryBalance());
        }

        if (!plugin.getIdeologyTreasuryManager().treasuryEnabled()) {
            return result(IssueStatus.TREASURY_DISABLED, 0, ideology.getTreasuryBalance());
        }
        BigDecimal fee;
        try {
            fee = configuredIssueCost();
        } catch (RuntimeException ex) {
            plugin.getLogger().severe("Cannot read golden-bull issue cost: " + ex.getMessage());
            return result(IssueStatus.STORAGE_ERROR, 0, ideology.getTreasuryBalance());
        }
        if (ideology.getTreasuryBalance().compareTo(fee) < 0) {
            return result(IssueStatus.INSUFFICIENT_TREASURY, 0, ideology.getTreasuryBalance());
        }
        try {
            plugin.getReligionManager().issueGoldenBull(ideologyName, actor.getUniqueId(),
                    definition.id(), fee, cooldown, cardinalTerm,
                    definition.effectType() != EffectType.HOLY_WAR_STRENGTH);
        } catch (RuntimeException ex) {
            plugin.getLogger().severe("Failed to issue golden bull for " + ideologyName + ": "
                    + ex.getMessage());
            return result(IssueStatus.STORAGE_ERROR, 0, ideology.getTreasuryBalance());
        }
        try {
            activateForOngoingWars();
            refreshEffects();
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Golden bull was issued, but its immediate effects could not refresh: "
                    + ex.getMessage());
        }
        WDEreligion updated = plugin.getReligionManager().getReligion(ideologyName);
        return result(IssueStatus.SUCCESS, 0,
                updated == null ? BigDecimal.ZERO : updated.getTreasuryBalance());
    }

    public boolean hasDivineRight(String ideologyName) {
        return getAutonomyEfficiencyReduction(ideologyName) > 0D;
    }

    public synchronized double getAutonomyEfficiencyReduction(String ideologyName) {
        WDEreligion ideology = plugin.getReligionManager().getReligion(ideologyName);
        if (!plugin.religionEnabled || ideology == null) return 0D;
        double remainingEfficiency = 1D;
        for (GoldenBullDefinition definition : definitions.values()) {
            if (definition.enabled() && definition.effectType() == EffectType.AUTONOMY_EFFICIENCY
                    && ideology.hasGoldenBull(definition.id())) {
                remainingEfficiency *= 1D - definition.efficiencyReduction();
            }
        }
        return 1D - remainingEfficiency;
    }

    public synchronized BigDecimal getConversionCostMultiplier(String ideologyName) {
        WDEreligion ideology = plugin.getReligionManager().getReligion(ideologyName);
        if (!plugin.religionEnabled || ideology == null) return BigDecimal.ONE;
        BigDecimal multiplier = BigDecimal.ONE;
        for (GoldenBullDefinition definition : definitions.values()) {
            if (definition.enabled() && definition.effectType() == EffectType.CONVERSION_DISCOUNT
                    && ideology.hasGoldenBull(definition.id())) {
                multiplier = multiplier.multiply(definition.conversionCostMultiplier());
            }
        }
        return multiplier.max(BigDecimal.ZERO).min(BigDecimal.ONE);
    }

    public EconomyBridge.Charge applyConversionDiscount(
            String targetIdeology, EconomyBridge.Charge baseCharge) {
        return applyCostMultiplier(baseCharge, getConversionCostMultiplier(targetIdeology));
    }

    public static EconomyBridge.Charge applyCostMultiplier(
            EconomyBridge.Charge baseCharge, BigDecimal multiplier) {
        if (baseCharge == null || multiplier == null) return baseCharge;
        BigDecimal bounded = multiplier.max(BigDecimal.ZERO).min(BigDecimal.ONE);
        BigDecimal amount = baseCharge.amount().multiply(bounded).setScale(2, RoundingMode.HALF_UP);
        return new EconomyBridge.Charge(amount, baseCharge.currency());
    }

    public static int applyAutonomyEfficiency(int configuredDecrease, double reduction) {
        if (configuredDecrease <= 0 || !Double.isFinite(reduction)) return Math.max(0, configuredDecrease);
        double boundedReduction = Math.max(0D, Math.min(1D, reduction));
        return (int) Math.round(configuredDecrease * (1D - boundedReduction));
    }

    public synchronized boolean activateForWar(WarManager.MilitaryWarState war) {
        if (war == null || !plugin.religionEnabled) return false;
        boolean activatedAny = false;
        for (WDEreligion ideology : plugin.getReligionManager().getAllReligions()) {
            for (GoldenBullDefinition definition : definitions.values()) {
                if (!definition.enabled() || definition.effectType() != EffectType.HOLY_WAR_STRENGTH
                        || !ideology.hasGoldenBull(definition.id())
                        || ideology.isGoldenBullActivated(definition.id())
                        || !attacksHereticalFaith(war, ideology.getReligionName())) {
                    continue;
                }
                boolean activated = plugin.getReligionManager().activateGoldenBull(
                        ideology.getReligionName(), definition.id());
                if (activated) {
                    activatedAny = true;
                    refreshOnlineBuffs();
                    notifyActivatedFollowers(ideology, definition);
                }
            }
        }
        return activatedAny;
    }

    public void activateForOngoingWars() {
        var organizations = plugin.getOrgManager();
        if (organizations == null || plugin.getWarManager() == null) return;
        for (WarManager.MilitaryWarState war : plugin.getWarManager().getActiveMilitaryWars(null)) {
            activateForWar(war);
        }
    }

    private void refreshEffects() {
        refreshOnlineBuffs();
        refreshPersistentMood();
    }

    private void refreshOnlineBuffs() {
        if (plugin.getPersistentEffectManager() == null) return;
        for (WDEreligion ideology : plugin.getReligionManager().getAllReligions()) {
            if (definitions.values().stream().anyMatch(definition ->
                    definition.enabled()
                            && (definition.effectType() == EffectType.HOLY_WAR_STRENGTH
                            || definition.effectType() == EffectType.PERSISTENT_LUCK)
                            && ideology.hasGoldenBull(definition.id()))) {
                knownIdeologies.put(ideology.getIdeologyUuid(), ideology);
            }
        }
        List<WDEreligion> ideologies = new ArrayList<>(knownIdeologies.values());
        for (Player player : Bukkit.getOnlinePlayers()) {
            refreshOnlineBuffs(player, ideologies);
        }
    }

    private void refreshOnlineBuffs(Player player) {
        if (player == null || plugin.getPersistentEffectManager() == null) return;
        for (WDEreligion ideology : knownIdeologies.values()) {
            refreshOnlineBuffs(player, ideology);
        }
    }

    private void refreshOnlineBuffs(Player player, List<WDEreligion> ideologies) {
        for (WDEreligion ideology : ideologies) refreshOnlineBuffs(player, ideology);
    }

    private void refreshOnlineBuffs(Player player, WDEreligion ideology) {
        WDEresident resident = plugin.getResidentManager().getResident(player.getUniqueId());
        WDEreligion faith = resident == null ? null
                : plugin.getReligionManager().getReligion(resident.getReligionName());
        int strengthLevel = plugin.religionEnabled && faith != null
                && faith.getIdeologyUuid().equals(ideology.getIdeologyUuid())
                && !ideology.isPlayerExcommunicated(player.getUniqueId())
                ? definitions.values().stream()
                        .filter(definition -> definition.enabled()
                                && definition.effectType() == EffectType.HOLY_WAR_STRENGTH
                                && ideology.hasGoldenBull(definition.id())
                                && ideology.isGoldenBullActivated(definition.id()))
                        .mapToInt(GoldenBullDefinition::strengthLevel).max().orElse(0)
                : 0;
        plugin.getPersistentEffectManager().replacePersistent(player,
                HOLY_WAR_SOURCE + ideology.getIdeologyUuid(),
                strengthLevel > 0 ? Map.of(PotionEffectType.STRENGTH, strengthLevel) : Map.of());
        for (String bullId : trackedPotionBullIds) {
            GoldenBullDefinition definition = definitions.get(bullId);
            boolean receivesLuck = plugin.religionEnabled && definition != null && definition.enabled()
                    && definition.effectType() == EffectType.PERSISTENT_LUCK
                    && faith != null && faith.getIdeologyUuid().equals(ideology.getIdeologyUuid())
                    && !ideology.isPlayerExcommunicated(player.getUniqueId())
                    && ideology.hasGoldenBull(bullId);
            String source = POTION_SOURCE_PREFIX + bullId + ":" + ideology.getIdeologyUuid();
            plugin.getPersistentEffectManager().replacePersistent(player, source,
                    receivesLuck ? Map.of(PotionEffectType.LUCK, definition.luckLevel()) : Map.of());
        }
    }

    private void refreshPersistentMood() {
        if (plugin.getMoodManager() == null || plugin.getResidentManager() == null) return;
        for (WDEresident resident : plugin.getResidentManager().getAllResidents()) {
            refreshPersistentMood(resident);
        }
    }

    private void refreshPersistentMood(WDEresident resident) {
        if (resident == null || plugin.getMoodManager() == null) return;
        WDEreligion faith = plugin.getReligionManager().getReligion(resident.getReligionName());
        for (String bullId : trackedMoodBullIds) {
            GoldenBullDefinition definition = definitions.get(bullId);
            boolean applies = plugin.religionEnabled && definition != null && definition.enabled()
                    && definition.effectType() == EffectType.PERSISTENT_MOOD_BONUS
                    && faith != null && faith.hasGoldenBull(bullId)
                    && !faith.isPlayerExcommunicated(resident.getUserUUID())
                    && definition.moodBonus() != 0;
            String prefix = moodSourcePrefix(bullId);
            String source = applies ? prefix + faith.getIdeologyUuid() : null;
            int bonus = applies ? definition.moodBonus() : 0;
            plugin.getMoodManager().replacePersistentMoodModifier(
                    resident.getUserUUID(), prefix, source, bonus);
        }
    }

    private void notifyActivatedFollowers(WDEreligion ideology, GoldenBullDefinition definition) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            WDEresident resident = plugin.getResidentManager().getResident(player.getUniqueId());
            WDEreligion faith = resident == null ? null
                    : plugin.getReligionManager().getReligion(resident.getReligionName());
            if (faith != null && faith.getIdeologyUuid().equals(ideology.getIdeologyUuid())
                    && !faith.isPlayerExcommunicated(player.getUniqueId())) {
                player.sendMessage(plugin.formatLocaleMessage(plugin.userLang,
                        "golden_bull_activated", faith.getReligionName(),
                        plugin.formatLocaleMessage(plugin.userLang, definition.nameKey())));
            }
        }
    }

    private String moodSourcePrefix(String bullId) {
        return MOOD_SOURCE_PREFIX + bullId + "|";
    }

    private boolean attacksHereticalFaith(WarManager.MilitaryWarState war, String ideologyName) {
        for (String attacker : war.getAttackerNationNames()) {
            if (!ideologyName.equalsIgnoreCase(resolveOfficialFaith(attacker))) continue;
            for (String defender : war.getDefenderNationNames()) {
                String targetFaith = resolveOfficialFaith(defender);
                if (!targetFaith.isBlank() && !"None".equalsIgnoreCase(targetFaith)
                        && plugin.getReligionManager().getReligion(targetFaith) != null
                        && !ideologyName.equalsIgnoreCase(targetFaith)) {
                    return true;
                }
            }
        }
        return false;
    }

    private String resolveOfficialFaith(String nationOrTown) {
        if (nationOrTown == null || nationOrTown.isBlank()) return "None";
        if (nationOrTown.regionMatches(true, 0, "town:", 0, 5)) {
            String townName = nationOrTown.substring(5);
            var town = plugin.getTownManager().getTown(townName);
            if (town == null) return "None";
            String townFaith = town.getReligionName();
            if (townFaith != null && !townFaith.isBlank() && !"None".equalsIgnoreCase(townFaith)) {
                return townFaith;
            }
            var nation = plugin.getNationManager().getNation(town.getNationName());
            return nation == null ? "None" : nation.getReligionName();
        }
        return plugin.getOrgManager().getNationIdeology(nationOrTown);
    }

    private Map<String, Object> createCooldownEntry() {
        long now = System.currentTimeMillis();
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("issuedAt", now);
        String mode = plugin.getIdeologyConfig().getString(
                "goldenBulls.lifetime.clock", "REAL_TIME");
        if ("REALISTIC_SEASONS".equalsIgnoreCase(mode)) {
            String worldName = plugin.getIdeologyConfig().getString(
                    "goldenBulls.lifetime.world", "world");
            var date = currentDate(worldName);
            if (date != null) {
                entry.put("clock", "REALISTIC_SEASONS");
                entry.put("world", worldName);
                entry.put("dayNumber", date.dayNumber());
                entry.put("calendarSignature", date.calendarSignature());
                return entry;
            }
        }
        entry.put("clock", "REAL_TIME");
        return entry;
    }

    private long lifetimeCooldownRemaining(WDEreligion ideology) {
        Map<String, Object> entry = ideology.getGoldenBullCooldown();
        if (entry.isEmpty()) return 0L;
        long cooldownDays = Math.max(1L, Math.min(36_500L, plugin.getIdeologyConfig().getLong(
                "goldenBulls.lifetime.cooldownDays", 20L)));
        long now = System.currentTimeMillis();
        if ("REALISTIC_SEASONS".equals(entry.get("clock"))
                && entry.get("dayNumber") instanceof Number issuedDay) {
            var date = currentDate(String.valueOf(entry.getOrDefault("world", "")));
            if (date != null && date.calendarSignature().equals(entry.get("calendarSignature"))) {
                long remaining = cooldownDays - (date.dayNumber() - issuedDay.longValue());
                return Math.max(0L, remaining);
            }
        }
        long issuedAt = entry.get("issuedAt") instanceof Number number ? number.longValue() : now;
        long remainingMillis = cooldownDays * DAY_MILLIS - Math.max(0L, now - issuedAt);
        return remainingMillis <= 0L ? 0L : (remainingMillis + DAY_MILLIS - 1L) / DAY_MILLIS;
    }

    private RealisticSeasonsIntegration.CalendarDate currentDate(String worldName) {
        if (seasons == null || worldName == null || worldName.isBlank()) return null;
        var world = plugin.getServer().getWorld(worldName);
        if (world == null) {
            warn("Golden-bull calendar world is unavailable: " + worldName);
            return null;
        }
        try {
            return seasons.getDate(world);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            warn("Cannot read golden-bull calendar date: " + ex.getMessage());
            return null;
        }
    }

    private void reloadSeasons() {
        seasons = null;
        lastWarningAt = 0L;
        String mode = plugin.getIdeologyConfig().getString("goldenBulls.lifetime.clock", "REAL_TIME");
        if (!"REALISTIC_SEASONS".equalsIgnoreCase(mode)) return;
        var dependency = plugin.getServer().getPluginManager().getPlugin("RealisticSeasons");
        if (dependency == null || !dependency.isEnabled()) {
            warn("RealisticSeasons is unavailable; golden-bull cooldowns use real time.");
            return;
        }
        try {
            seasons = RealisticSeasonsIntegration.load(dependency);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ex) {
            warn("Cannot connect to RealisticSeasons for golden-bull cooldowns: " + ex.getMessage());
        }
    }

    private BigDecimal configuredIssueCost() {
        try {
            BigDecimal fee = new BigDecimal(plugin.getIdeologyConfig().getString(
                    "economy.governance.goldenBullCost", "250.00"));
            if (fee.signum() < 0 || fee.scale() > 8
                    || fee.compareTo(WDEreligion.MAX_FIXED_TITHE) > 0) {
                throw new NumberFormatException("out of range");
            }
            return fee;
        } catch (NumberFormatException ex) {
            throw new IllegalStateException("Invalid golden-bull issue cost configuration.", ex);
        }
    }

    private String cardinalTermKey(WDEreligion ideology) {
        return ideology.getPontiffUuid() + ":" + ideology.getPontiffSince();
    }

    private void warn(String message) {
        long now = System.currentTimeMillis();
        if (lastWarningAt == 0L || now - lastWarningAt >= 60_000L) {
            plugin.getLogger().warning(message);
            lastWarningAt = now;
        }
    }

    private IssueResult result(IssueStatus status, long remainingDays, BigDecimal balance) {
        return new IssueResult(status, remainingDays, balance);
    }
}
