package com.thatguycy.worlddynamicsengine.model;

import com.thatguycy.worlddynamicsengine.ideology.alchemy.AlchemyDependencyCalculator;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.configuration.serialization.ConfigurationSerializable;
import org.bukkit.configuration.serialization.SerializableAs;
import com.thatguycy.worlddynamicsengine.model.background.RoleBackgroundStage;

/**
 * 居民资料模型，包含个人信仰、限时心情变化、背景及战争偏好。
 */
@SerializableAs("WDEresident")
public class WDEresident implements ConfigurationSerializable {
    private static final long DEFAULT_MOOD_DURATION_MILLIS = 30L * 60L * 1000L;
    public static final int MAX_INSPIRATION_DURATION_MINUTES = 10;
    private static final long MAX_INSPIRATION_DURATION_MILLIS =
            MAX_INSPIRATION_DURATION_MINUTES * 60L * 1000L;
    public static final String DEHUMANIZED_FLAG = "wde:dehumanized";

    private UUID userUUID;
    private String username;
    private String religionName;
    private String betrayedReligionName;
    private String conversionDiscountReligionName;
    private double conversionDiscountPercent;
    private long conversionDiscountExpiresAt;
    private UUID churchUuid;
    private long churchChangedAt;
    private boolean religionChosen;
    private String childhoodBackgroundId;
    private String adulthoodBackgroundId;
    private String childhoodBackgroundTitle;
    private String adulthoodBackgroundTitle;
    private String childhoodBackgroundStory;
    private String adulthoodBackgroundStory;
    private Map<String, Integer> childhoodBackgroundSkillPoints;
    private Map<String, Integer> adulthoodBackgroundSkillPoints;
    private String roleBackgroundId;
    private String roleBackgroundTitle;
    private String roleBackgroundStory;
    private Map<String, Integer> roleBackgroundSkillPoints;
    private String focusedWarKey;
    private int mood;
    private long lastInspirationCheckAt;
    private long inspirationIssuedAt;
    private long inspirationExpiresAt;
    private long lastComfortSleepPlayedTicks;
    private boolean comfortSleepTracking;
    private long lastRitualParticipationAt;
    private long dimensionTravelTrackingStartedAt;
    private final Map<String, Long> dimensionLastVisitAt = new LinkedHashMap<>();
    private long stretchInspirationExpiresAt;
    private int alchemyDependencyPercent;
    private double alchemySatisfaction;
    private long alchemySatisfactionUpdatedAt;
    private long alchemyDependencyDecayUpdatedAt;
    private double alchemyDependencyDecayRemainder;
    private boolean alchemyDependencyInMadness;
    private int consecutivePotionDrinks;
    private long lastPotionDrinkAt;
    private final List<MoodChange> moodChanges = new ArrayList<>();
    private final Map<String, Integer> persistentMoodChanges = new LinkedHashMap<>();
    private final Map<String, Integer> inspirationCharges = new LinkedHashMap<>();
    private final Map<String, DiseaseStatus> diseases = new LinkedHashMap<>();
    private String activeCollapseId;
    private long activeCollapseExpiresAt;
    private Set<String> appliedBackgroundBonusIds;
    private Set<String> bondedAnimalUuids;
    private Set<String> visitedTownUuids;
    private Set<String> flags;

    /**
     * 表示居民的一项心情变化及其来源和持续时间。
     *
     * @param source 变化来源标识
     * @param delta 心情变化值
     * @param expiresAt 到期时间戳
     */
    private record MoodChange(String source, int delta, long expiresAt) {}

    /**
     * 表示可序列化的居民心情变化记录。
     *
     * @param source 变化来源标识
     * @param delta 心情变化值
     * @param expiresAt 到期时间戳；持久变化不使用此期限
     * @param permanent 是否为持久变化
     */
    public record MoodChangeEntry(String source, int delta, long expiresAt, boolean permanent) {
        public MoodChangeEntry(String source, int delta, long expiresAt) {
            this(source, delta, expiresAt, false);
        }
    }

    public WDEresident(UUID userUUID, String username) {
        this.userUUID = userUUID;
        this.username = username;
        this.religionName = "None";
        this.betrayedReligionName = "";
        this.conversionDiscountReligionName = "";
        this.conversionDiscountPercent = 0D;
        this.conversionDiscountExpiresAt = 0L;
        this.churchUuid = null;
        this.churchChangedAt = 0L;
        this.religionChosen = false;
        this.childhoodBackgroundId = "";
        this.adulthoodBackgroundId = "";
        this.childhoodBackgroundTitle = "";
        this.adulthoodBackgroundTitle = "";
        this.childhoodBackgroundStory = "";
        this.adulthoodBackgroundStory = "";
        this.childhoodBackgroundSkillPoints = new LinkedHashMap<>();
        this.adulthoodBackgroundSkillPoints = new LinkedHashMap<>();
        this.roleBackgroundId = "";
        this.roleBackgroundTitle = "";
        this.roleBackgroundStory = "";
        this.roleBackgroundSkillPoints = new LinkedHashMap<>();
        this.focusedWarKey = "";
        this.mood = 50;
        this.lastInspirationCheckAt = System.currentTimeMillis();
        this.lastComfortSleepPlayedTicks = -1L;
        this.comfortSleepTracking = false;
        this.dimensionTravelTrackingStartedAt = System.currentTimeMillis();
        this.lastRitualParticipationAt = System.currentTimeMillis();
        this.stretchInspirationExpiresAt = 0L;
        this.alchemyDependencyPercent = 0;
        this.alchemySatisfaction = 100.0;
        this.alchemySatisfactionUpdatedAt = System.currentTimeMillis();
        this.alchemyDependencyDecayUpdatedAt = this.alchemySatisfactionUpdatedAt;
        this.alchemyDependencyDecayRemainder = 0.0D;
        this.alchemyDependencyInMadness = false;
        this.consecutivePotionDrinks = 0;
        this.lastPotionDrinkAt = 0L;
        this.activeCollapseId = "";
        this.activeCollapseExpiresAt = 0L;
        this.appliedBackgroundBonusIds = new HashSet<>();
        this.bondedAnimalUuids = new HashSet<>();
        this.visitedTownUuids = new HashSet<>();
        this.flags = new HashSet<>();
    }

    // 供反序列化使用的构造器
    public WDEresident(Map<String, Object> map) {
        this.userUUID = UUID.fromString(String.valueOf(map.get("userUUID")));
        this.username = String.valueOf(map.getOrDefault("username", "Unknown"));
        this.religionName = String.valueOf(map.getOrDefault("religionName", "None"));
        this.betrayedReligionName = normalizeStringValue(map.get("betrayedReligionName"));
        this.conversionDiscountReligionName = normalizeStringValue(map.get("conversionDiscountReligionName"));
        Object rawConversionDiscountPercent = map.get("conversionDiscountPercent");
        double storedConversionDiscountPercent = rawConversionDiscountPercent instanceof Number number
                ? number.doubleValue() : 0D;
        this.conversionDiscountPercent = Double.isFinite(storedConversionDiscountPercent)
                ? Math.max(0D, Math.min(1D, storedConversionDiscountPercent)) : 0D;
        Object rawConversionDiscountExpiresAt = map.get("conversionDiscountExpiresAt");
        this.conversionDiscountExpiresAt = rawConversionDiscountExpiresAt instanceof Number number
                ? Math.max(0L, number.longValue()) : 0L;
        if (this.conversionDiscountReligionName.isBlank()
                || this.conversionDiscountPercent <= 0D
                || this.conversionDiscountExpiresAt <= 0L) {
            clearConversionDiscount();
        }
        this.flags = readStringSet(map.get("flags"));
        this.bondedAnimalUuids = readStringSet(map.get("bondedAnimalUuids"));
        this.visitedTownUuids = readStringSet(map.get("visitedTownUuids"));
        String churchUuidValue = normalizeStringValue(map.get("churchUuid"));
        this.churchUuid = churchUuidValue.isBlank() ? null : UUID.fromString(churchUuidValue);
        Object rawChurchChangedAt = map.get("churchChangedAt");
        this.churchChangedAt = rawChurchChangedAt instanceof Number number ? number.longValue() : 0L;
        Object rawReligionChosen = map.get("religionChosen");
        this.religionChosen = rawReligionChosen instanceof Boolean
                ? (Boolean) rawReligionChosen
                : !isNoneReligion(this.religionName);
        this.childhoodBackgroundId = normalizeStringValue(map.get("childhoodBackgroundId"));
        this.adulthoodBackgroundId = normalizeStringValue(map.get("adulthoodBackgroundId"));
        this.childhoodBackgroundTitle = normalizeStringValue(map.get("childhoodBackgroundTitle"));
        this.adulthoodBackgroundTitle = normalizeStringValue(map.get("adulthoodBackgroundTitle"));
        this.childhoodBackgroundStory = normalizeStringValue(map.get("childhoodBackgroundStory"));
        this.adulthoodBackgroundStory = normalizeStringValue(map.get("adulthoodBackgroundStory"));
        this.childhoodBackgroundSkillPoints = readIntegerMap(map.get("childhoodBackgroundSkillPoints"));
        this.adulthoodBackgroundSkillPoints = readIntegerMap(map.get("adulthoodBackgroundSkillPoints"));
        this.roleBackgroundId = normalizeStringValue(map.get("roleBackgroundId"));
        this.roleBackgroundTitle = normalizeStringValue(map.get("roleBackgroundTitle"));
        this.roleBackgroundStory = normalizeStringValue(map.get("roleBackgroundStory"));
        this.roleBackgroundSkillPoints = readIntegerMap(map.get("roleBackgroundSkillPoints"));
        this.focusedWarKey = normalizeStringValue(map.get("focusedWarKey"));
        Object rawLastInspirationCheckAt = map.get("lastInspirationCheckAt");
        this.lastInspirationCheckAt = rawLastInspirationCheckAt instanceof Number number
                && number.longValue() > 0L ? number.longValue() : System.currentTimeMillis();
        Object rawLastComfortSleepPlayedTicks = map.get("lastComfortSleepPlayedTicks");
        this.lastComfortSleepPlayedTicks = rawLastComfortSleepPlayedTicks instanceof Number number
                ? number.longValue() : -1L;
        Object rawComfortSleepTracking = map.get("comfortSleepTracking");
        this.comfortSleepTracking = rawComfortSleepTracking instanceof Boolean
                && (Boolean) rawComfortSleepTracking;
        Object rawDimensionTravelTrackingStartedAt =
                map.get("dimensionTravelTrackingStartedAt");
        this.dimensionTravelTrackingStartedAt =
                rawDimensionTravelTrackingStartedAt instanceof Number number
                        && number.longValue() > 0L
                        ? number.longValue() : System.currentTimeMillis();
        Object rawDimensionLastVisitAt = map.get("dimensionLastVisitAt");
        if (rawDimensionLastVisitAt instanceof Map<?, ?> visits) {
            for (Map.Entry<?, ?> entry : visits.entrySet()) {
                String dimensionId = normalizeDimensionId(entry.getKey());
                if (!(entry.getValue() instanceof Number timestamp)
                        || dimensionId.isBlank() || timestamp.longValue() <= 0L) {
                    continue;
                }
                dimensionLastVisitAt.put(dimensionId, timestamp.longValue());
            }
        }
        Object rawLastRitualParticipationAt = map.get("lastRitualParticipationAt");
        this.lastRitualParticipationAt = rawLastRitualParticipationAt instanceof Number number
                && number.longValue() > 0L ? number.longValue() : System.currentTimeMillis();
        Object rawStretchInspirationExpiresAt = map.get("stretchInspirationExpiresAt");
        this.stretchInspirationExpiresAt = rawStretchInspirationExpiresAt instanceof Number number
                ? Math.max(0L, number.longValue()) : 0L;
        Object rawAlchemyDependency = map.get("alchemyDependencyPercent");
        this.alchemyDependencyPercent = rawAlchemyDependency instanceof Number number
                ? Math.max(0, Math.min(100, number.intValue())) : 0;
        Object rawAlchemySatisfaction = map.get("alchemySatisfaction");
        this.alchemySatisfaction = rawAlchemySatisfaction instanceof Number number
                ? Math.max(0.0, Math.min(100.0, number.doubleValue())) : 100.0;
        Object rawAlchemySatisfactionUpdatedAt = map.get("alchemySatisfactionUpdatedAt");
        this.alchemySatisfactionUpdatedAt =
                rawAlchemySatisfactionUpdatedAt instanceof Number number && number.longValue() > 0L
                        ? number.longValue() : System.currentTimeMillis();
        Object rawAlchemyDependencyDecayUpdatedAt = map.get("alchemyDependencyDecayUpdatedAt");
        this.alchemyDependencyDecayUpdatedAt =
                rawAlchemyDependencyDecayUpdatedAt instanceof Number number && number.longValue() > 0L
                        ? number.longValue() : System.currentTimeMillis();
        Object rawAlchemyDependencyDecayRemainder = map.get("alchemyDependencyDecayRemainder");
        double decayRemainder = rawAlchemyDependencyDecayRemainder instanceof Number number
                ? number.doubleValue() : 0.0D;
        this.alchemyDependencyDecayRemainder = Double.isFinite(decayRemainder)
                ? Math.max(0.0D, Math.min(0.999999999D, decayRemainder)) : 0.0D;
        this.alchemyDependencyInMadness = Boolean.TRUE.equals(map.get("alchemyDependencyInMadness"));
        Object rawConsecutivePotionDrinks = map.get("consecutivePotionDrinks");
        this.consecutivePotionDrinks = rawConsecutivePotionDrinks instanceof Number number
                ? Math.max(0, number.intValue()) : 0;
        Object rawLastPotionDrinkAt = map.get("lastPotionDrinkAt");
        this.lastPotionDrinkAt = rawLastPotionDrinkAt instanceof Number number
                ? Math.max(0L, number.longValue()) : 0L;
        Object rawMood = map.get("mood");
        this.mood = clampMood(rawMood instanceof Number number ? number.intValue() : 50);
        Object rawMoodChanges = map.get("moodChanges");
        if (rawMoodChanges instanceof Collection<?> values) {
            for (Object value : values) {
                if (!(value instanceof Map<?, ?> change)) continue;
                Object rawDelta = change.get("delta");
                Object rawExpiresAt = change.get("expiresAt");
                if (!(rawDelta instanceof Number delta) || !(rawExpiresAt instanceof Number expiresAt)) continue;
                String source = normalizeMoodSource(change.get("source"));
                if (delta.intValue() != 0) {
                    moodChanges.add(new MoodChange(source.isBlank() ? "temporary" : source,
                            delta.intValue(), expiresAt.longValue()));
                }
            }
        } else if (rawMood instanceof Number number && number.intValue() != 50) {
            moodChanges.add(new MoodChange("legacy", number.intValue() - 50,
                    System.currentTimeMillis() + DEFAULT_MOOD_DURATION_MILLIS));
        }
        Object rawPersistentMoodChanges = map.get("persistentMoodChanges");
        if (rawPersistentMoodChanges instanceof Map<?, ?> changes) {
            for (Map.Entry<?, ?> entry : changes.entrySet()) {
                String source = normalizeMoodSource(entry.getKey());
                if (!(entry.getValue() instanceof Number delta) || source.isBlank()) {
                    continue;
                }
                persistentMoodChanges.put(source, clampMoodDelta(delta.intValue()));
            }
        }
        Object rawInspirationCharges = map.get("inspirationCharges");
        if (rawInspirationCharges instanceof Map<?, ?> charges) {
            for (Map.Entry<?, ?> entry : charges.entrySet()) {
                String effectId = normalizeStringValue(entry.getKey()).toLowerCase(java.util.Locale.ROOT);
                if (!(entry.getValue() instanceof Number count) || effectId.isBlank() || count.intValue() <= 0) {
                    continue;
                }
                inspirationCharges.put(effectId, 1);
                break;
            }
        }
        if (!inspirationCharges.isEmpty()) {
            Object rawInspirationIssuedAt = map.get("inspirationIssuedAt");
            inspirationIssuedAt = rawInspirationIssuedAt instanceof Number number
                    && number.longValue() > 0L ? number.longValue() : lastInspirationCheckAt;
            Object rawInspirationExpiresAt = map.get("inspirationExpiresAt");
            long storedExpiry = rawInspirationExpiresAt instanceof Number number
                    && number.longValue() > 0L
                    ? number.longValue() : inspirationIssuedAt + MAX_INSPIRATION_DURATION_MILLIS;
            inspirationExpiresAt = Math.min(storedExpiry,
                    inspirationIssuedAt + MAX_INSPIRATION_DURATION_MILLIS);
        }
        Object rawDiseases = map.get("diseases");
        if (rawDiseases instanceof Map<?, ?> diseaseEntries) {
            for (Map.Entry<?, ?> entry : diseaseEntries.entrySet()) {
                String diseaseId = normalizeDiseaseId(entry.getKey());
                if (diseaseId.isBlank() || !(entry.getValue() instanceof Map<?, ?> diseaseData)) continue;
                Object rawSeverity = diseaseData.get("severity");
                Object rawImmunity = diseaseData.get("immunity");
                Object rawTreatmentEfficiency = diseaseData.get("treatmentEfficiency");
                if (rawSeverity instanceof Number severity && rawImmunity instanceof Number immunity) {
                    double treatmentEfficiency = rawTreatmentEfficiency instanceof Number efficiency
                            ? efficiency.doubleValue() : 50.0D;
                    diseases.put(diseaseId, new DiseaseStatus(
                            severity.doubleValue(), immunity.doubleValue(), treatmentEfficiency));
                }
            }
        }
        refreshMood(System.currentTimeMillis());
        this.activeCollapseId = normalizeStringValue(map.get("activeCollapseId"));
        Object rawCollapseExpiresAt = map.get("activeCollapseExpiresAt");
        this.activeCollapseExpiresAt = rawCollapseExpiresAt instanceof Number number ? number.longValue() : 0L;
        if (this.activeCollapseId.isBlank()) {
            clearActiveCollapse();
        }
        this.appliedBackgroundBonusIds = readStringSet(map.get("appliedBackgroundBonusIds"));
    }

    // 序列化方法
    @Override
    public Map<String, Object> serialize() {
        refreshMood(System.currentTimeMillis());
        Map<String, Object> map = new HashMap<>();
        map.put("userUUID", userUUID.toString());
        map.put("username", username);
        map.put("religionName", religionName);
        map.put("betrayedReligionName", betrayedReligionName);
        map.put("conversionDiscountReligionName", conversionDiscountReligionName);
        map.put("conversionDiscountPercent", conversionDiscountPercent);
        map.put("conversionDiscountExpiresAt", conversionDiscountExpiresAt);
        map.put("churchUuid", churchUuid == null ? "" : churchUuid.toString());
        map.put("churchChangedAt", churchChangedAt);
        map.put("religionChosen", religionChosen);
        map.put("childhoodBackgroundId", childhoodBackgroundId);
        map.put("adulthoodBackgroundId", adulthoodBackgroundId);
        map.put("childhoodBackgroundTitle", childhoodBackgroundTitle);
        map.put("adulthoodBackgroundTitle", adulthoodBackgroundTitle);
        map.put("childhoodBackgroundStory", childhoodBackgroundStory);
        map.put("adulthoodBackgroundStory", adulthoodBackgroundStory);
        map.put("childhoodBackgroundSkillPoints", new LinkedHashMap<>(childhoodBackgroundSkillPoints));
        map.put("adulthoodBackgroundSkillPoints", new LinkedHashMap<>(adulthoodBackgroundSkillPoints));
        map.put("roleBackgroundId", roleBackgroundId);
        map.put("roleBackgroundTitle", roleBackgroundTitle);
        map.put("roleBackgroundStory", roleBackgroundStory);
        map.put("roleBackgroundSkillPoints", new LinkedHashMap<>(roleBackgroundSkillPoints));
        map.put("focusedWarKey", focusedWarKey);
        map.put("mood", mood);
        map.put("lastInspirationCheckAt", lastInspirationCheckAt);
        map.put("inspirationIssuedAt", inspirationIssuedAt);
        map.put("inspirationExpiresAt", inspirationExpiresAt);
        map.put("lastComfortSleepPlayedTicks", lastComfortSleepPlayedTicks);
        map.put("comfortSleepTracking", comfortSleepTracking);
        map.put("lastRitualParticipationAt", lastRitualParticipationAt);
        map.put("dimensionTravelTrackingStartedAt", dimensionTravelTrackingStartedAt);
        map.put("dimensionLastVisitAt", new LinkedHashMap<>(dimensionLastVisitAt));
        map.put("stretchInspirationExpiresAt", stretchInspirationExpiresAt);
        map.put("alchemyDependencyPercent", alchemyDependencyPercent);
        map.put("alchemySatisfaction", alchemySatisfaction);
        map.put("alchemySatisfactionUpdatedAt", alchemySatisfactionUpdatedAt);
        map.put("alchemyDependencyDecayUpdatedAt", alchemyDependencyDecayUpdatedAt);
        map.put("alchemyDependencyDecayRemainder", alchemyDependencyDecayRemainder);
        map.put("alchemyDependencyInMadness", alchemyDependencyInMadness);
        map.put("consecutivePotionDrinks", consecutivePotionDrinks);
        map.put("lastPotionDrinkAt", lastPotionDrinkAt);
        List<Map<String, Object>> serializedMoodChanges = new ArrayList<>();
        for (MoodChange change : moodChanges) {
            serializedMoodChanges.add(Map.of("source", change.source(), "delta", change.delta(),
                    "expiresAt", change.expiresAt()));
        }
        map.put("moodChanges", serializedMoodChanges);
        map.put("persistentMoodChanges", new LinkedHashMap<>(persistentMoodChanges));
        map.put("inspirationCharges", new LinkedHashMap<>(inspirationCharges));
        Map<String, Object> serializedDiseases = new LinkedHashMap<>();
        diseases.forEach((diseaseId, status) -> serializedDiseases.put(diseaseId,
                Map.of("severity", status.severity(), "immunity", status.immunity(),
                        "treatmentEfficiency", status.treatmentEfficiency())));
        map.put("diseases", serializedDiseases);
        map.put("activeCollapseId", activeCollapseId);
        map.put("activeCollapseExpiresAt", activeCollapseExpiresAt);
        map.put("appliedBackgroundBonusIds", appliedBackgroundBonusIds);
        map.put("bondedAnimalUuids", bondedAnimalUuids);
        map.put("visitedTownUuids", visitedTownUuids);
        map.put("flags", flags);
        return map;
    }

    public WDEresident withoutBackgroundStageData() {
        Map<String, Object> map = new HashMap<>(serialize());
        for (String key : List.of(
                "childhoodBackgroundId",
                "adulthoodBackgroundId",
                "childhoodBackgroundTitle",
                "adulthoodBackgroundTitle",
                "childhoodBackgroundStory",
                "adulthoodBackgroundStory",
                "childhoodBackgroundSkillPoints",
                "adulthoodBackgroundSkillPoints",
                "roleBackgroundId",
                "roleBackgroundTitle",
                "roleBackgroundStory",
                "roleBackgroundSkillPoints",
                "appliedBackgroundBonusIds")) {
            map.remove(key);
        }
        return new WDEresident(map);
    }


    // 获取与设置方法
    public UUID getUserUUID() {
        return userUUID;
    }

    public void setUserUUID(UUID userUUID) {
        this.userUUID = userUUID;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public Set<String> getFlags() {
        return flags;
    }

    public void setFlags(Set<String> flags) {
        this.flags = flags;
    }

    public String getReligionName() {
        return religionName;
    }

    public String getBetrayedReligionName() {
        return betrayedReligionName;
    }

    public double getConversionDiscountPercent(String targetReligionName, long now) {
        if (conversionDiscountExpiresAt <= now
                || targetReligionName == null
                || !conversionDiscountReligionName.equalsIgnoreCase(targetReligionName)) {
            return 0D;
        }
        return conversionDiscountPercent;
    }

    public long getConversionDiscountExpiresAt() {
        return conversionDiscountExpiresAt;
    }

    public void grantConversionDiscount(String targetReligionName, double percent, long expiresAt) {
        String target = normalizeStringValue(targetReligionName);
        if (target.isBlank() || !Double.isFinite(percent) || percent <= 0D || expiresAt <= 0L) {
            clearConversionDiscount();
            return;
        }
        conversionDiscountReligionName = target;
        conversionDiscountPercent = Math.max(0D, Math.min(1D, percent));
        conversionDiscountExpiresAt = expiresAt;
    }

    public void clearConversionDiscount() {
        conversionDiscountReligionName = "";
        conversionDiscountPercent = 0D;
        conversionDiscountExpiresAt = 0L;
    }

    public void setBetrayedReligionName(String betrayedReligionName) {
        this.betrayedReligionName = normalizeStringValue(betrayedReligionName);
    }

    public void setReligionName(String religionName) {
        if (this.religionName == null || religionName == null
                || !this.religionName.equalsIgnoreCase(religionName)) {
            churchUuid = null;
            lastRitualParticipationAt = System.currentTimeMillis();
        }
        this.religionName = religionName;
    }

    public long getLastRitualParticipationAt() {
        return lastRitualParticipationAt;
    }

    public void setLastRitualParticipationAt(long lastRitualParticipationAt) {
        this.lastRitualParticipationAt = Math.max(1L, lastRitualParticipationAt);
    }

    public long getDimensionTravelTrackingStartedAt() {
        return dimensionTravelTrackingStartedAt;
    }

    public long getDimensionLastVisitAt(String dimensionId) {
        String normalized = normalizeDimensionId(dimensionId);
        return normalized.isBlank() ? 0L : dimensionLastVisitAt.getOrDefault(normalized, 0L);
    }

    public boolean recordDimensionVisit(String dimensionId, long visitedAt) {
        String normalized = normalizeDimensionId(dimensionId);
        if (normalized.isBlank() || visitedAt <= 0L
                || visitedAt <= dimensionLastVisitAt.getOrDefault(normalized, 0L)) {
            return false;
        }
        if (dimensionTravelTrackingStartedAt <= 0L) {
            dimensionTravelTrackingStartedAt = visitedAt;
        }
        dimensionLastVisitAt.put(normalized, visitedAt);
        return true;
    }

    public long getLastComfortSleepPlayedTicks() {
        return lastComfortSleepPlayedTicks;
    }

    public boolean isComfortSleepTracking() {
        return comfortSleepTracking;
    }

    public void startComfortSleepTracking(long playedTicks) {
        lastComfortSleepPlayedTicks = Math.max(0L, playedTicks);
        comfortSleepTracking = true;
    }

    public void recordComfortSleep(long playedTicks) {
        lastComfortSleepPlayedTicks = Math.max(0L, playedTicks);
        comfortSleepTracking = true;
    }

    public void stopComfortSleepTracking() {
        lastComfortSleepPlayedTicks = -1L;
        comfortSleepTracking = false;
    }

    public UUID getChurchUuid() {
        return churchUuid;
    }

    public void setChurchUuid(UUID churchUuid, long changedAt) {
        this.churchUuid = churchUuid;
        this.churchChangedAt = changedAt;
    }

    public long getChurchChangedAt() {
        return churchChangedAt;
    }

    public boolean isReligionChosen() {
        return religionChosen;
    }

    public void setReligionChosen(boolean religionChosen) {
        this.religionChosen = religionChosen;
    }

    public String getChildhoodBackgroundId() {
        return childhoodBackgroundId;
    }

    public void setChildhoodBackgroundId(String childhoodBackgroundId) {
        this.childhoodBackgroundId = normalizeStringValue(childhoodBackgroundId);
    }

    public String getAdulthoodBackgroundId() {
        return adulthoodBackgroundId;
    }

    public void setAdulthoodBackgroundId(String adulthoodBackgroundId) {
        this.adulthoodBackgroundId = normalizeStringValue(adulthoodBackgroundId);
    }

    public String getBackgroundTitle(RoleBackgroundStage stage) {
        return stage == RoleBackgroundStage.CHILDHOOD
                ? childhoodBackgroundTitle : stage == RoleBackgroundStage.ADULTHOOD
                ? adulthoodBackgroundTitle : "";
    }

    public void setBackgroundTitle(RoleBackgroundStage stage, String title) {
        if (stage == RoleBackgroundStage.CHILDHOOD) {
            childhoodBackgroundTitle = normalizeStringValue(title);
        } else if (stage == RoleBackgroundStage.ADULTHOOD) {
            adulthoodBackgroundTitle = normalizeStringValue(title);
        }
    }

    public String getBackgroundStory(RoleBackgroundStage stage) {
        return stage == RoleBackgroundStage.CHILDHOOD
                ? childhoodBackgroundStory : stage == RoleBackgroundStage.ADULTHOOD
                ? adulthoodBackgroundStory : "";
    }

    public void setBackgroundStory(RoleBackgroundStage stage, String story) {
        if (stage == RoleBackgroundStage.CHILDHOOD) {
            childhoodBackgroundStory = normalizeStringValue(story);
        } else if (stage == RoleBackgroundStage.ADULTHOOD) {
            adulthoodBackgroundStory = normalizeStringValue(story);
        }
    }

    public Map<String, Integer> getBackgroundSkillPoints(RoleBackgroundStage stage) {
        if (stage == RoleBackgroundStage.CHILDHOOD) {
            return new LinkedHashMap<>(childhoodBackgroundSkillPoints);
        }
        if (stage == RoleBackgroundStage.ADULTHOOD) {
            return new LinkedHashMap<>(adulthoodBackgroundSkillPoints);
        }
        return new LinkedHashMap<>();
    }

    public void setBackgroundSkillPoints(RoleBackgroundStage stage, Map<String, Integer> skillPoints) {
        if (stage == RoleBackgroundStage.CHILDHOOD) {
            childhoodBackgroundSkillPoints = copyIntegerMap(skillPoints);
        } else if (stage == RoleBackgroundStage.ADULTHOOD) {
            adulthoodBackgroundSkillPoints = copyIntegerMap(skillPoints);
        }
    }

    public String getRoleBackgroundId() {
        return roleBackgroundId;
    }

    public void setRoleBackgroundId(String roleBackgroundId) {
        this.roleBackgroundId = normalizeStringValue(roleBackgroundId);
    }

    public String getRoleBackgroundTitle() {
        return roleBackgroundTitle;
    }

    public void setRoleBackgroundTitle(String roleBackgroundTitle) {
        this.roleBackgroundTitle = normalizeStringValue(roleBackgroundTitle);
    }

    public String getRoleBackgroundStory() {
        return roleBackgroundStory;
    }

    public void setRoleBackgroundStory(String roleBackgroundStory) {
        this.roleBackgroundStory = normalizeStringValue(roleBackgroundStory);
    }

    public Map<String, Integer> getRoleBackgroundSkillPoints() {
        return new LinkedHashMap<>(roleBackgroundSkillPoints);
    }

    public void setRoleBackgroundSkillPoints(Map<String, Integer> skillPoints) {
        roleBackgroundSkillPoints = copyIntegerMap(skillPoints);
    }

    public boolean hasSelectedRoleBackground() {
        return !roleBackgroundId.isBlank();
    }

    public Set<String> getAppliedBackgroundBonusIds() {
        return appliedBackgroundBonusIds;
    }

    public void setAppliedBackgroundBonusIds(Set<String> appliedBackgroundBonusIds) {
        this.appliedBackgroundBonusIds = appliedBackgroundBonusIds == null
                ? new HashSet<>()
                : new HashSet<>(appliedBackgroundBonusIds);
    }

    public Set<String> getBondedAnimalUuids() {
        return Set.copyOf(bondedAnimalUuids);
    }

    public boolean addBondedAnimalUuid(UUID animalUuid) {
        return animalUuid != null && bondedAnimalUuids.add(animalUuid.toString());
    }

    public boolean removeBondedAnimalUuid(UUID animalUuid) {
        return animalUuid != null && bondedAnimalUuids.remove(animalUuid.toString());
    }

    public Set<String> getVisitedTownUuids() {
        return Set.copyOf(visitedTownUuids);
    }

    public boolean hasVisitedTown(UUID townUuid) {
        return townUuid != null && visitedTownUuids.contains(townUuid.toString());
    }

    public boolean recordTownVisit(UUID townUuid) {
        return townUuid != null && visitedTownUuids.add(townUuid.toString());
    }

    public String getFocusedWarKey() {
        return focusedWarKey;
    }

    public void setFocusedWarKey(String focusedWarKey) {
        this.focusedWarKey = normalizeStringValue(focusedWarKey);
    }

    public int getMood() {
        return getMoodAt(System.currentTimeMillis());
    }

    public void setMood(int mood) {
        this.mood = clampMood(mood);
        moodChanges.clear();
        int delta = this.mood - 50;
        if (delta != 0) {
            moodChanges.add(new MoodChange("manual", delta,
                    System.currentTimeMillis() + DEFAULT_MOOD_DURATION_MILLIS));
        }
    }

    /** 移除所有限时和持久心情修正，同时保留居民的其他状态。 */
    public void clearMoodChanges() {
        moodChanges.clear();
        persistentMoodChanges.clear();
        mood = calculateMood(System.currentTimeMillis());
    }

    /** 清除限时心情变化，同时保留基于持续状态的心情修正。 */
    public boolean clearTemporaryMoodChanges() {
        boolean changed = !moodChanges.isEmpty();
        int previousMood = mood;
        moodChanges.clear();
        mood = calculateMood(System.currentTimeMillis());
        return changed || mood != previousMood;
    }

    /** 居民的灵感间隔到期时推进其灵感计时。 */
    public boolean advanceInspirationCheckIfDue(long now, long intervalMillis) {
        if (lastInspirationCheckAt <= 0L) {
            lastInspirationCheckAt = now;
            return false;
        }
        if (now - lastInspirationCheckAt < Math.max(1L, intervalMillis)) return false;
        lastInspirationCheckAt = now;
        return true;
    }

    public boolean addInspirationCharge(String effectId) {
        return addInspirationCharge(effectId, System.currentTimeMillis());
    }

    public boolean addInspirationCharge(String effectId, long now) {
        if (effectId == null || effectId.isBlank()) return false;
        expireInspirationIfNeeded(now);
        if (hasPendingInspiration(now)) return false;
        String normalizedId = effectId.trim().toLowerCase(java.util.Locale.ROOT);
        inspirationCharges.put(normalizedId, 1);
        inspirationIssuedAt = Math.max(1L, now);
        inspirationExpiresAt = inspirationIssuedAt + MAX_INSPIRATION_DURATION_MILLIS;
        return true;
    }

    public boolean consumeInspirationCharge(String effectId) {
        if (effectId == null || effectId.isBlank()) return false;
        expireInspirationIfNeeded(System.currentTimeMillis());
        String normalizedId = effectId.trim().toLowerCase(java.util.Locale.ROOT);
        if (!hasPendingInspiration()
                || inspirationCharges.getOrDefault(normalizedId, 0) <= 0) return false;
        inspirationCharges.clear();
        inspirationIssuedAt = 0L;
        inspirationExpiresAt = 0L;
        return true;
    }

    public boolean hasPendingInspiration() {
        return hasPendingInspiration(System.currentTimeMillis());
    }

    public boolean hasPendingInspiration(long now) {
        return !inspirationCharges.isEmpty() && inspirationExpiresAt > now;
    }

    public boolean expireInspirationIfNeeded(long now) {
        if (inspirationCharges.isEmpty() || inspirationExpiresAt > now) return false;
        inspirationCharges.clear();
        inspirationIssuedAt = 0L;
        inspirationExpiresAt = 0L;
        return true;
    }

    public String getPendingInspiration() {
        return hasPendingInspiration()
                ? inspirationCharges.keySet().stream().findFirst().orElse(null) : null;
    }

    public int getInspirationCharges(String effectId) {
        return effectId == null || !hasPendingInspiration() ? 0
                : inspirationCharges.getOrDefault(effectId.trim().toLowerCase(java.util.Locale.ROOT), 0);
    }

    public void clearInspirationCharges() {
        inspirationCharges.clear();
        inspirationIssuedAt = 0L;
        inspirationExpiresAt = 0L;
        clearStretchInspiration();
    }

    public long getInspirationExpiresAt() {
        return inspirationExpiresAt;
    }

    public long getStretchInspirationExpiresAt() {
        return stretchInspirationExpiresAt;
    }

    public int getAlchemyDependencyPercent() {
        return alchemyDependencyPercent;
    }

    public double getAlchemySatisfaction() {
        return alchemySatisfaction;
    }

    /**
     * 按经过的时间更新炼金依赖；只有连续观察到疯狂阶段时才累计衰减。
     *
     * @param now 当前现实时间戳
     * @param inMadness 当前是否处于疯狂阶段
     * @param decayPercentPerHour 每小时衰减的依赖百分点
     * @return 依赖值或阶段计时状态发生持久化相关变化时返回 {@code true}
     */
    public boolean updateAlchemyDependencyDecay(long now, boolean inMadness,
                                                double decayPercentPerHour) {
        long updatedAt = Math.max(1L, now);
        if (alchemyDependencyPercent <= 0) {
            boolean changed = alchemyDependencyInMadness
                    || alchemyDependencyDecayRemainder != 0.0D;
            alchemyDependencyInMadness = false;
            alchemyDependencyDecayUpdatedAt = updatedAt;
            alchemyDependencyDecayRemainder = 0.0D;
            return changed;
        }

        boolean stageChanged = alchemyDependencyInMadness != inMadness;
        if (stageChanged || alchemyDependencyDecayUpdatedAt <= 0L) {
            alchemyDependencyInMadness = inMadness;
            alchemyDependencyDecayUpdatedAt = updatedAt;
            return true;
        }
        if (updatedAt <= alchemyDependencyDecayUpdatedAt) {
            return false;
        }

        long elapsedMillis = updatedAt - alchemyDependencyDecayUpdatedAt;
        alchemyDependencyDecayUpdatedAt = updatedAt;
        if (!inMadness) {
            return false;
        }

        AlchemyDependencyCalculator.DependencyDecay decay =
                AlchemyDependencyCalculator.decayDependency(alchemyDependencyPercent,
                        alchemyDependencyDecayRemainder, elapsedMillis / 3_600_000.0D,
                        decayPercentPerHour);
        boolean dependencyChanged = decay.dependencyPercent() != alchemyDependencyPercent;
        alchemyDependencyPercent = decay.dependencyPercent();
        alchemyDependencyDecayRemainder = decay.fractionalRemainder();
        if (alchemyDependencyPercent == 0) {
            alchemyDependencyInMadness = false;
            alchemyDependencyDecayRemainder = 0.0D;
        }
        return dependencyChanged;
    }

    public int recordAlchemyPotionDrink(long now, long streakWindowMillis) {
        if (isDehumanized()) return 0;
        boolean consecutive = lastPotionDrinkAt > 0L
                && now >= lastPotionDrinkAt
                && now - lastPotionDrinkAt <= Math.max(0L, streakWindowMillis);
        if (consecutive) {
            if (consecutivePotionDrinks < Integer.MAX_VALUE) consecutivePotionDrinks++;
        } else {
            consecutivePotionDrinks = 1;
        }
        lastPotionDrinkAt = Math.max(1L, now);
        return consecutivePotionDrinks;
    }

    public double getAlchemySatisfactionAt(long now, double decayPerHour,
                                          double maxDependencyAccelerationPercent) {
        if (alchemyDependencyPercent <= 0 || now <= alchemySatisfactionUpdatedAt) {
            return alchemySatisfaction;
        }
        double dependencyAcceleration = 1.0
                + (alchemyDependencyPercent / 100.0)
                * (Math.max(0.0, maxDependencyAccelerationPercent) / 100.0);
        double elapsedHours = (now - alchemySatisfactionUpdatedAt) / 3_600_000.0;
        return Math.max(0.0, alchemySatisfaction
                - elapsedHours * Math.max(0.0, decayPerHour) * dependencyAcceleration);
    }

    public boolean consumeAlchemyPotion(long now, int dependencyGain, double satisfactionGain,
                                        double decayPerHour, double maxDependencyAccelerationPercent) {
        if (isDehumanized()) return false;
        double decayedSatisfaction = getAlchemySatisfactionAt(
                now, decayPerHour, maxDependencyAccelerationPercent);
        int previousDependency = alchemyDependencyPercent;
        double previousSatisfaction = alchemySatisfaction;
        alchemyDependencyPercent = Math.min(100, alchemyDependencyPercent + Math.max(0, dependencyGain));
        if (previousDependency <= 0 && alchemyDependencyPercent > 0) {
            alchemyDependencyDecayUpdatedAt = Math.max(1L, now);
            alchemyDependencyDecayRemainder = 0.0D;
            alchemyDependencyInMadness = false;
        }
        alchemySatisfaction = Math.min(100.0,
                decayedSatisfaction + Math.max(0.0, satisfactionGain));
        alchemySatisfactionUpdatedAt = Math.max(1L, now);
        return previousDependency != alchemyDependencyPercent
                || Double.compare(previousSatisfaction, alchemySatisfaction) != 0;
    }

    public boolean applyAlchemySplashHit(long now, double satisfactionLoss,
                                         double decayPerHour, double maxDependencyAccelerationPercent) {
        if (isDehumanized() || alchemyDependencyPercent <= 0) return false;
        double decayedSatisfaction = getAlchemySatisfactionAt(
                now, decayPerHour, maxDependencyAccelerationPercent);
        double previousSatisfaction = alchemySatisfaction;
        alchemySatisfaction = Math.max(0.0, decayedSatisfaction - Math.max(0.0, satisfactionLoss));
        alchemySatisfactionUpdatedAt = Math.max(1L, now);
        return Double.compare(previousSatisfaction, alchemySatisfaction) != 0;
    }

    public void resetAlchemyDependency(long now) {
        alchemyDependencyPercent = 0;
        alchemySatisfaction = 100.0;
        alchemySatisfactionUpdatedAt = Math.max(1L, now);
        alchemyDependencyDecayUpdatedAt = Math.max(1L, now);
        alchemyDependencyDecayRemainder = 0.0D;
        alchemyDependencyInMadness = false;
        consecutivePotionDrinks = 0;
        lastPotionDrinkAt = 0L;
    }

    public void setStretchInspirationExpiresAt(long expiresAt) {
        stretchInspirationExpiresAt = Math.max(0L, expiresAt);
    }

    public void clearStretchInspiration() {
        stretchInspirationExpiresAt = 0L;
    }

    public void resetInspirationCheckTimer(long now) {
        lastInspirationCheckAt = now;
    }

    /** 追加临时心情变化值；同一来源的变化会叠加，并分别到期。 */
    public int addMoodChange(int delta, long expiresAt) {
        return addMoodChange("temporary", delta, expiresAt);
    }

    public int addMoodChange(String source, int delta, long expiresAt) {
        long now = System.currentTimeMillis();
        refreshMood(now);
        int boundedDelta = Math.max(-100, Math.min(100, delta));
        if (boundedDelta != 0 && expiresAt > now) {
            String normalizedSource = normalizeStringValue(source);
            moodChanges.add(new MoodChange(normalizedSource.isBlank() ? "temporary" : normalizedSource,
                    boundedDelta, expiresAt));
        }
        mood = calculateMood(now);
        return mood;
    }

    /** 用当前值替换同一来源类别的所有持久心情变化。 */
    public boolean replacePersistentMoodChanges(String sourcePrefix, String source, int delta) {
        String normalizedPrefix = normalizeStringValue(sourcePrefix);
        if (normalizedPrefix.isBlank()) return false;
        String normalizedSource = normalizeStringValue(source);
        int boundedDelta = clampMoodDelta(delta);
        if (!normalizedSource.startsWith(normalizedPrefix)) normalizedSource = "";
        String legacyPrefix = normalizedPrefix.startsWith("doctrine|")
                && normalizedPrefix.endsWith("|") && normalizedPrefix.length() > "doctrine||".length()
                ? "doctrine:" + normalizedPrefix.substring("doctrine|".length(), normalizedPrefix.length() - 1) + ":"
                : "";

        Map<String, Integer> previous = new LinkedHashMap<>();
        persistentMoodChanges.forEach((key, value) -> {
            if (key.startsWith(normalizedPrefix)) previous.put(key, value);
        });
        boolean removedLegacyTimedChanges = moodChanges.removeIf(change ->
                change.source().startsWith(normalizedPrefix)
                        || (!legacyPrefix.isBlank() && change.source().startsWith(legacyPrefix)));
        persistentMoodChanges.keySet().removeIf(key -> key.startsWith(normalizedPrefix));
        if (!normalizedSource.isBlank()) persistentMoodChanges.put(normalizedSource, boundedDelta);

        Map<String, Integer> current = new LinkedHashMap<>();
        persistentMoodChanges.forEach((key, value) -> {
            if (key.startsWith(normalizedPrefix)) current.put(key, value);
        });
        if (previous.equals(current) && !removedLegacyTimedChanges) return false;
        mood = calculateMood(System.currentTimeMillis());
        return true;
    }

    /** 移除已过期的变化值，并从中立基准重新计算心情。 */
    public boolean refreshMood(long now) {
        int previous = mood;
        boolean removed = moodChanges.removeIf(change -> change.expiresAt() <= now);
        mood = calculateMood(now);
        return removed || mood != previous;
    }

    public int getMoodAt(long now) {
        return calculateMood(now);
    }

    public List<MoodChangeEntry> getActiveMoodChanges(long now) {
        List<MoodChangeEntry> changes = new ArrayList<>(moodChanges.stream()
                .filter(change -> change.expiresAt() > now)
                .map(change -> new MoodChangeEntry(change.source(), change.delta(), change.expiresAt()))
                .toList());
        persistentMoodChanges.forEach((source, delta) ->
                changes.add(new MoodChangeEntry(source, delta, Long.MAX_VALUE, true)));
        return List.copyOf(changes);
    }

    public String getActiveCollapseId() {
        return activeCollapseId;
    }

    public long getActiveCollapseExpiresAt() {
        return activeCollapseExpiresAt;
    }

    public boolean hasActiveCollapse(long now) {
        return !activeCollapseId.isBlank() && activeCollapseExpiresAt > now;
    }

    public void setActiveCollapse(String collapseId, long expiresAt) {
        this.activeCollapseId = normalizeStringValue(collapseId);
        this.activeCollapseExpiresAt = this.activeCollapseId.isBlank() ? 0L : Math.max(0L, expiresAt);
    }

    public void clearActiveCollapse() {
        this.activeCollapseId = "";
        this.activeCollapseExpiresAt = 0L;
    }

    private int calculateMood(long now) {
        long total = 50L;
        for (MoodChange change : moodChanges) {
            if (change.expiresAt() > now) total += change.delta();
        }
        for (int delta : persistentMoodChanges.values()) total += delta;
        return clampMood(total);
    }

    private static int clampMoodDelta(int delta) {
        return Math.max(-100, Math.min(100, delta));
    }

    public boolean hasSelectedChildhoodBackground() {
        return !childhoodBackgroundId.isBlank();
    }

    public boolean hasSelectedAdulthoodBackground() {
        return !adulthoodBackgroundId.isBlank();
    }

    public boolean hasAppliedBackgroundBonus(String backgroundId) {
        return backgroundId != null && appliedBackgroundBonusIds.contains(backgroundId.toLowerCase());
    }

    public void markBackgroundBonusApplied(String backgroundId) {
        if (backgroundId != null && !backgroundId.isBlank()) {
            appliedBackgroundBonusIds.add(backgroundId.toLowerCase());
        }
    }

    // 辅助方法
    public void addFlag(String flag) {
        flags.add(flag);
    }

    public void removeFlag(String flag) {
        flags.remove(flag);
    }

    public boolean hasFlag(String flag) {
        return flags.contains(flag);
    }

    public boolean isDehumanized() {
        return hasFlag(DEHUMANIZED_FLAG);
    }

    public void setDehumanized(boolean dehumanized) {
        if (dehumanized) {
            flags.add(DEHUMANIZED_FLAG);
            moodChanges.clear();
            persistentMoodChanges.clear();
            inspirationCharges.clear();
            inspirationIssuedAt = 0L;
            inspirationExpiresAt = 0L;
            stretchInspirationExpiresAt = 0L;
            stopComfortSleepTracking();
            mood = 50;
            lastInspirationCheckAt = System.currentTimeMillis();
        } else {
            flags.remove(DEHUMANIZED_FLAG);
            mood = calculateMood(System.currentTimeMillis());
            lastInspirationCheckAt = System.currentTimeMillis();
        }
    }

    public Map<String, DiseaseStatus> getDiseases() {
        return Map.copyOf(diseases);
    }

    public DiseaseStatus getDiseaseStatus(String diseaseId) {
        String normalizedId = normalizeDiseaseId(diseaseId);
        return normalizedId.isBlank() ? null : diseases.get(normalizedId);
    }

    public boolean addDiseaseStatus(String diseaseId, double severity, double immunity) {
        return addDiseaseStatus(diseaseId, severity, immunity, 50.0D);
    }

    public boolean addDiseaseStatus(String diseaseId, double severity, double immunity,
                                    double treatmentEfficiency) {
        String normalizedId = normalizeDiseaseId(diseaseId);
        if (normalizedId.isBlank() || diseases.containsKey(normalizedId)) return false;
        diseases.put(normalizedId, new DiseaseStatus(severity, immunity, treatmentEfficiency));
        return true;
    }

    public boolean updateDiseaseStatus(String diseaseId, double severity, double immunity) {
        String normalizedId = normalizeDiseaseId(diseaseId);
        if (normalizedId.isBlank() || !diseases.containsKey(normalizedId)) return false;
        return updateDiseaseStatus(normalizedId, severity, immunity,
                diseases.get(normalizedId).treatmentEfficiency());
    }

    public boolean updateDiseaseStatus(String diseaseId, double severity, double immunity,
                                      double treatmentEfficiency) {
        String normalizedId = normalizeDiseaseId(diseaseId);
        if (normalizedId.isBlank() || !diseases.containsKey(normalizedId)) return false;
        DiseaseStatus updated = new DiseaseStatus(severity, immunity, treatmentEfficiency);
        if (updated.equals(diseases.get(normalizedId))) return false;
        diseases.put(normalizedId, updated);
        return true;
    }

    public boolean removeDiseaseStatus(String diseaseId) {
        String normalizedId = normalizeDiseaseId(diseaseId);
        return !normalizedId.isBlank() && diseases.remove(normalizedId) != null;
    }

    public static WDEresident deserialize(Map<String, Object> map) {
        return new WDEresident(map);
    }

    private String normalizeDiseaseId(Object value) {
        return normalizeStringValue(value).trim().toLowerCase(java.util.Locale.ROOT);
    }

    private static String normalizeDimensionId(Object value) {
        String normalized = value == null ? "" : String.valueOf(value).trim()
                .toLowerCase(java.util.Locale.ROOT);
        return "nether".equals(normalized) || "end".equals(normalized) ? normalized : "";
    }

    private Set<String> readStringSet(Object rawValue) {
        Set<String> values = new HashSet<>();
        if (rawValue instanceof Collection<?>) {
            for (Object entry : (Collection<?>) rawValue) {
                if (entry != null) {
                    values.add(String.valueOf(entry));
                }
            }
        }
        return values;
    }

    private Map<String, Integer> readIntegerMap(Object rawValue) {
        Map<String, Integer> values = new LinkedHashMap<>();
        if (rawValue instanceof Map<?, ?> rawMap) {
            rawMap.forEach((key, value) -> {
                String normalizedKey = normalizeStringValue(key);
                if (value instanceof Number number && !normalizedKey.isBlank()) {
                    values.put(normalizedKey, number.intValue());
                }
            });
        }
        return values;
    }

    private Map<String, Integer> copyIntegerMap(Map<String, Integer> source) {
        Map<String, Integer> values = new LinkedHashMap<>();
        if (source != null) {
            source.forEach((key, value) -> {
                String normalizedKey = normalizeStringValue(key);
                if (!normalizedKey.isBlank() && value != null) {
                    values.put(normalizedKey, value);
                }
            });
        }
        return values;
    }

    private boolean isNoneReligion(String value) {
        return value == null || value.isBlank() || "none".equalsIgnoreCase(value);
    }

    private String normalizeStringValue(Object rawValue) {
        return rawValue == null ? "" : String.valueOf(rawValue).trim();
    }

    private String normalizeMoodSource(Object rawValue) {
        return normalizeStringValue(rawValue)
                .replace("namespace:wder/", "gardin233:wder/")
                .replace("namespace:wde/war", "gardin233:wder/war");
    }

    private static int clampMood(int mood) {
        return Math.max(0, Math.min(100, mood));
    }

    private static int clampMood(long mood) {
        return (int) Math.max(0L, Math.min(100L, mood));
    }
}
