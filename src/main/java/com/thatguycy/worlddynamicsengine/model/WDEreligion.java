package com.thatguycy.worlddynamicsengine.model;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.configuration.serialization.ConfigurationSerializable;
import org.bukkit.configuration.serialization.SerializableAs;
import org.jetbrains.annotations.NotNull;

/**
 * 意识形态持久化实体，保存领袖、模因、戒律、修改冷却、单向金库及定额什一税。
 */
@SerializableAs("WDEreligion")
public class WDEreligion implements ConfigurationSerializable {
    /** 定义宗教什一税的征收类型。 */
    public enum TitheType { FIXED }

    /** 定义宗教领袖的产生方式及其治理规则。 */
    public enum GovernanceMode { LIFETIME, CARDINAL, SYNODAL }
    public static final BigDecimal MAX_FIXED_TITHE = new BigDecimal("1000000000000");
    private final String religionName;
    private final UUID ideologyUuid;
    private final UUID founderUuid;
    private final String founderName;
    private final long createdAt;
    private UUID pontiffUuid;
    private String pontiffName;
    private long pontiffSince;
    private final Map<String, String> excommunicatedPlayers;
    private final Set<String> excommunicatedTowns;
    private final Set<String> excommunicatedNations;
    private final Set<String> memes;
    private final Map<String, String> doctrineAttitudes;
    private final Map<String, Object> memeCooldown;
    private final Map<String, Map<String, Object>> doctrineCooldowns;
    private BigDecimal treasuryBalance = BigDecimal.ZERO;
    private TitheType titheType = TitheType.FIXED;
    private BigDecimal titheAmount = BigDecimal.ZERO;
    private boolean legacyPercentageTithe;
    private BannerDesign bannerDesign;
    private UUID bannerChangedBy;
    private long bannerChangedAt;
    private GovernanceMode governanceMode = GovernanceMode.LIFETIME;
    private boolean governanceModeMigrated;
    private boolean ideologyUuidMigrated;
    private UUID parentIdeologyUuid;
    private UUID parentChurchUuid;
    private final Map<String, String> cardinals = new LinkedHashMap<>();
    private final Set<String> goldenBulls = new LinkedHashSet<>();
    private final Set<String> activatedGoldenBulls = new LinkedHashSet<>();
    private final Map<String, Object> goldenBullCooldown = new LinkedHashMap<>();
    private String lastCardinalBullTerm = "";
    private final List<Map<String, Object>> leadershipHistory = new ArrayList<>();
    private final Map<String, Object> nextElection = new LinkedHashMap<>();
    private final Map<String, Object> electionDeadline = new LinkedHashMap<>();
    private final Map<String, String> electionBallots = new LinkedHashMap<>();

    public WDEreligion(String religionName, UUID founderUuid, String founderName, long createdAt) {
        this.religionName = religionName;
        this.ideologyUuid = UUID.randomUUID();
        this.founderUuid = founderUuid;
        this.founderName = founderName;
        this.createdAt = createdAt;
        this.pontiffUuid = founderUuid;
        this.pontiffName = founderName;
        this.pontiffSince = createdAt;
        this.excommunicatedPlayers = new LinkedHashMap<>();
        this.excommunicatedTowns = new LinkedHashSet<>();
        this.excommunicatedNations = new LinkedHashSet<>();
        this.memes = new LinkedHashSet<>();
        this.doctrineAttitudes = new LinkedHashMap<>();
        this.memeCooldown = new LinkedHashMap<>();
        this.doctrineCooldowns = new LinkedHashMap<>();
        this.governanceModeMigrated = true;
        this.ideologyUuidMigrated = true;
    }

    @SuppressWarnings("unchecked")
    public WDEreligion(Map<String, Object> map) {
        this.religionName = String.valueOf(map.getOrDefault("religionName", "Unknown"));
        String storedIdeologyUuid = String.valueOf(map.getOrDefault("ideologyUuid", ""));
        this.ideologyUuidMigrated = !storedIdeologyUuid.isBlank();
        this.ideologyUuid = this.ideologyUuidMigrated
                ? UUID.fromString(storedIdeologyUuid)
                : UUID.nameUUIDFromBytes(("wder:ideology:" + this.religionName.toLowerCase(java.util.Locale.ROOT))
                        .getBytes(StandardCharsets.UTF_8));
        String founderUuidValue = String.valueOf(map.getOrDefault("founderUuid", "00000000-0000-0000-0000-000000000000"));
        this.founderUuid = UUID.fromString(founderUuidValue);
        this.founderName = String.valueOf(map.getOrDefault("founderName", "Unknown"));
        Object rawCreatedAt = map.get("createdAt");
        this.createdAt = rawCreatedAt instanceof Number ? ((Number) rawCreatedAt).longValue() : System.currentTimeMillis();
        String pontiffUuidValue = String.valueOf(map.getOrDefault("pontiffUuid", founderUuidValue));
        this.pontiffUuid = UUID.fromString(pontiffUuidValue);
        this.pontiffName = String.valueOf(map.getOrDefault("pontiffName", founderName));
        Object rawPontiffSince = map.get("pontiffSince");
        this.pontiffSince = rawPontiffSince instanceof Number number ? number.longValue() : this.createdAt;
        this.excommunicatedPlayers = new LinkedHashMap<>();
        this.excommunicatedTowns = new LinkedHashSet<>();
        this.excommunicatedNations = new LinkedHashSet<>();
        this.memes = new LinkedHashSet<>();
        this.doctrineAttitudes = new LinkedHashMap<>();
        this.memeCooldown = new LinkedHashMap<>();
        this.doctrineCooldowns = new LinkedHashMap<>();

        this.treasuryBalance = readNonNegativeDecimal(map.get("treasuryBalance"));
        String storedTitheType = String.valueOf(map.getOrDefault("titheType", "FIXED"));
        if ("WEALTH_PERCENTAGE".equalsIgnoreCase(storedTitheType)) {
            this.titheType = TitheType.FIXED;
            this.titheAmount = BigDecimal.ZERO;
            this.legacyPercentageTithe = true;
        } else {
            try {
                setTithePolicy(TitheType.valueOf(storedTitheType), readNonNegativeDecimal(map.get("titheAmount")));
            } catch (IllegalArgumentException ignored) {
                this.titheType = TitheType.FIXED;
                this.titheAmount = BigDecimal.ZERO;
            }
        }
        try {
            this.governanceMode = GovernanceMode.valueOf(
                    String.valueOf(map.getOrDefault("governanceMode", "LIFETIME")));
            this.governanceModeMigrated = map.containsKey("governanceMode");
        } catch (IllegalArgumentException ignored) {
            this.governanceMode = GovernanceMode.LIFETIME;
            this.governanceModeMigrated = false;
        }
        copyStringMap(map.get("cardinals"), cardinals);
        readStringSet(map.get("goldenBulls"), goldenBulls);
        readStringSet(map.get("activatedGoldenBulls"), activatedGoldenBulls);
        copyFlatMap(map.get("goldenBullCooldown"), goldenBullCooldown);
        this.lastCardinalBullTerm = String.valueOf(map.getOrDefault("lastCardinalBullTerm", ""));
        copyHistory(map.get("leadershipHistory"), leadershipHistory);
        copyFlatMap(map.get("nextElection"), nextElection);
        copyFlatMap(map.get("electionDeadline"), electionDeadline);
        copyStringMap(map.get("electionBallots"), electionBallots);
        this.parentIdeologyUuid = parseOptionalUuid(map.get("parentIdeologyUuid"));
        this.parentChurchUuid = parseOptionalUuid(map.get("parentChurchUuid"));

        Object rawPlayers = map.get("excommunicatedPlayers");
        if (rawPlayers instanceof Map<?, ?> playerMap) {
            for (Map.Entry<?, ?> entry : playerMap.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    this.excommunicatedPlayers.put(String.valueOf(entry.getKey()), String.valueOf(entry.getValue()));
                }
            }
        }

        readStringSet(map.get("excommunicatedTowns"), this.excommunicatedTowns);
        readStringSet(map.get("excommunicatedNations"), this.excommunicatedNations);
        readStringSet(map.get("memes"), this.memes);

        Object rawDoctrineAttitudes = map.get("doctrineAttitudes");
        if (rawDoctrineAttitudes instanceof Map<?, ?> doctrineMap) {
            for (Map.Entry<?, ?> entry : doctrineMap.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    this.doctrineAttitudes.put(String.valueOf(entry.getKey()), String.valueOf(entry.getValue()));
                }
            }
        }

        copyFlatMap(map.get("memeCooldown"), this.memeCooldown);
        this.bannerDesign = BannerDesign.fromMap(map.get("bannerDesign"));
        this.bannerChangedBy = parseOptionalUuid(map.get("bannerChangedBy"));
        Object rawBannerChangedAt = map.get("bannerChangedAt");
        this.bannerChangedAt = rawBannerChangedAt instanceof Number number ? Math.max(0L, number.longValue()) : 0L;
        Object rawDoctrineCooldowns = map.get("doctrineCooldowns");
        if (rawDoctrineCooldowns instanceof Map<?, ?> cooldownMap) {
            for (Map.Entry<?, ?> entry : cooldownMap.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    Map<String, Object> copy = new LinkedHashMap<>();
                    copyFlatMap(entry.getValue(), copy);
                    if (!copy.isEmpty()) {
                        this.doctrineCooldowns.put(String.valueOf(entry.getKey()), copy);
                    }
                }
            }
        }
    }

    @Override
    public @NotNull Map<String, Object> serialize() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("religionName", religionName);
        map.put("ideologyUuid", ideologyUuid.toString());
        map.put("founderUuid", founderUuid.toString());
        map.put("founderName", founderName);
        map.put("createdAt", createdAt);
        map.put("pontiffUuid", pontiffUuid.toString());
        map.put("pontiffName", pontiffName);
        map.put("pontiffSince", pontiffSince);
        map.put("excommunicatedPlayers", new LinkedHashMap<>(excommunicatedPlayers));
        map.put("excommunicatedTowns", new LinkedHashSet<>(excommunicatedTowns));
        map.put("excommunicatedNations", new LinkedHashSet<>(excommunicatedNations));
        map.put("memes", new ArrayList<>(memes));
        map.put("doctrineAttitudes", new LinkedHashMap<>(doctrineAttitudes));
        map.put("memeCooldown", new LinkedHashMap<>(memeCooldown));
        map.put("doctrineCooldowns", serializeNestedDoctrineCooldowns());
        map.put("treasuryBalance", treasuryBalance.toPlainString());
        map.put("titheType", titheType.name());
        map.put("titheAmount", titheAmount.toPlainString());
        if (bannerDesign != null) {
            map.put("bannerDesign", bannerDesign.toMap());
        }
        map.put("bannerChangedBy", bannerChangedBy == null ? "" : bannerChangedBy.toString());
        map.put("bannerChangedAt", bannerChangedAt);
        map.put("governanceMode", governanceMode.name());
        map.put("cardinals", new LinkedHashMap<>(cardinals));
        map.put("goldenBulls", new ArrayList<>(goldenBulls));
        map.put("activatedGoldenBulls", new ArrayList<>(activatedGoldenBulls));
        map.put("goldenBullCooldown", new LinkedHashMap<>(goldenBullCooldown));
        map.put("lastCardinalBullTerm", lastCardinalBullTerm);
        map.put("leadershipHistory", copyHistoryForSerialization(leadershipHistory));
        map.put("nextElection", new LinkedHashMap<>(nextElection));
        map.put("electionDeadline", new LinkedHashMap<>(electionDeadline));
        map.put("electionBallots", new LinkedHashMap<>(electionBallots));
        map.put("parentIdeologyUuid", parentIdeologyUuid == null ? "" : parentIdeologyUuid.toString());
        map.put("parentChurchUuid", parentChurchUuid == null ? "" : parentChurchUuid.toString());
        return map;
    }

    public BigDecimal getTreasuryBalance() {
        return treasuryBalance;
    }

    public BannerDesign getBannerDesign() {
        return bannerDesign;
    }

    public UUID getBannerChangedBy() {
        return bannerChangedBy;
    }

    public long getBannerChangedAt() {
        return bannerChangedAt;
    }

    public void setBannerDesign(BannerDesign bannerDesign, UUID changedBy, long changedAt) {
        if (changedBy == null || changedAt < 0L) {
            throw new IllegalArgumentException("Banner editor and timestamp are required.");
        }
        this.bannerDesign = bannerDesign;
        this.bannerChangedBy = changedBy;
        this.bannerChangedAt = changedAt;
    }

    // 仍禁止面向玩家的提款；治理费用必须使用专用扣款方法。
    public void creditTreasury(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Treasury credits must be positive.");
        }
        treasuryBalance = treasuryBalance.add(amount);
    }

    public void debitGovernanceFee(BigDecimal amount) {
        if (amount == null || amount.signum() < 0 || treasuryBalance.compareTo(amount) < 0) {
            throw new IllegalArgumentException("Insufficient ideology treasury balance.");
        }
        treasuryBalance = treasuryBalance.subtract(amount);
    }

    public TitheType getTitheType() {
        return titheType;
    }

    public BigDecimal getTitheAmount() {
        return titheAmount;
    }

    public void setTithePolicy(TitheType type, BigDecimal amount) {
        validateTithePolicy(type, amount);
        titheType = type;
        titheAmount = amount;
    }

    public boolean migrateLegacyPercentageTithe() {
        boolean migrated = legacyPercentageTithe;
        legacyPercentageTithe = false;
        return migrated;
    }

    public static void validateTithePolicy(TitheType type, BigDecimal amount) {
        if (type != TitheType.FIXED || amount == null || amount.signum() < 0
                || amount.scale() > 8 || amount.compareTo(MAX_FIXED_TITHE) > 0) {
            throw new IllegalArgumentException("Invalid tithe policy.");
        }
    }

    public BigDecimal calculateTithe() {
        return titheAmount;
    }

    private static BigDecimal readNonNegativeDecimal(Object value) {
        try {
            return new BigDecimal(String.valueOf(value)).max(BigDecimal.ZERO);
        } catch (NumberFormatException ignored) {
            return BigDecimal.ZERO;
        }
    }

    private UUID parseOptionalUuid(Object value) {
        if (value == null || String.valueOf(value).isBlank()) return null;
        try {
            return UUID.fromString(String.valueOf(value));
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    public static WDEreligion deserialize(Map<String, Object> map) {
        return new WDEreligion(map);
    }

    public String getReligionName() {
        return religionName;
    }

    public UUID getIdeologyUuid() {
        return ideologyUuid;
    }

    public UUID getParentIdeologyUuid() {
        return parentIdeologyUuid;
    }

    public UUID getParentChurchUuid() {
        return parentChurchUuid;
    }

    public void setParentage(UUID parentIdeologyUuid, UUID parentChurchUuid) {
        this.parentIdeologyUuid = parentIdeologyUuid;
        this.parentChurchUuid = parentChurchUuid;
    }

    public UUID getFounderUuid() {
        return founderUuid;
    }

    public String getFounderName() {
        return founderName;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public UUID getPontiffUuid() {
        return pontiffUuid;
    }

    public String getPontiffName() {
        return pontiffName;
    }

    public void setPontiff(UUID pontiffUuid, String pontiffName) {
        transferLeadership(pontiffUuid, pontiffName, "ADMIN_RECOVERY", System.currentTimeMillis());
    }

    public void transferLeadership(UUID successorUuid, String successorName, String reason, long effectiveAt) {
        if (successorUuid == null || successorName == null || successorName.isBlank()) {
            throw new IllegalArgumentException("A leader UUID and name are required.");
        }
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("previousLeaderUuid", pontiffUuid.toString());
        entry.put("previousLeaderName", pontiffName);
        entry.put("successorUuid", successorUuid.toString());
        entry.put("successorName", successorName);
        entry.put("reason", reason == null ? "UNSPECIFIED" : reason);
        entry.put("effectiveAt", effectiveAt);
        entry.put("previousLeaderAuthorityEndedAt", effectiveAt);
        leadershipHistory.add(entry);
        this.pontiffUuid = successorUuid;
        this.pontiffName = successorName;
        this.pontiffSince = effectiveAt;
    }

    public long getPontiffSince() {
        return pontiffSince;
    }

    public Set<String> getGoldenBulls() {
        return new LinkedHashSet<>(goldenBulls);
    }

    public boolean hasGoldenBull(String bullId) {
        return bullId != null && goldenBulls.contains(bullId);
    }

    public Set<String> getActivatedGoldenBulls() {
        return new LinkedHashSet<>(activatedGoldenBulls);
    }

    public boolean isGoldenBullActivated(String bullId) {
        return bullId != null && activatedGoldenBulls.contains(bullId);
    }

    public void issueGoldenBull(String bullId) {
        if (bullId == null || bullId.isBlank()) {
            throw new IllegalArgumentException("A golden bull id is required.");
        }
        goldenBulls.add(bullId);
    }

    public void activateGoldenBull(String bullId) {
        if (!hasGoldenBull(bullId)) {
            throw new IllegalArgumentException("The golden bull has not been issued.");
        }
        activatedGoldenBulls.add(bullId);
    }

    public Map<String, Object> getGoldenBullCooldown() {
        return new LinkedHashMap<>(goldenBullCooldown);
    }

    public void setGoldenBullCooldown(Map<String, Object> cooldown) {
        goldenBullCooldown.clear();
        copyFlatMap(cooldown, goldenBullCooldown);
    }

    public String getLastCardinalBullTerm() {
        return lastCardinalBullTerm;
    }

    public void setLastCardinalBullTerm(String termKey) {
        lastCardinalBullTerm = termKey == null ? "" : termKey;
    }

    public GovernanceMode getGovernanceMode() {
        return governanceMode;
    }

    public boolean needsGovernanceModeMigration() {
        return !governanceModeMigrated || !ideologyUuidMigrated;
    }

    public void setGovernanceMode(GovernanceMode governanceMode) {
        if (governanceMode == null) {
            throw new IllegalArgumentException("Governance mode is required.");
        }
        this.governanceMode = governanceMode;
        this.governanceModeMigrated = true;
        this.ideologyUuidMigrated = true;
    }

    public Map<String, String> getCardinals() {
        return new LinkedHashMap<>(cardinals);
    }

    public boolean isCardinal(UUID playerUuid) {
        return playerUuid != null && cardinals.containsKey(playerUuid.toString());
    }

    public void appointCardinal(UUID playerUuid, String playerName) {
        if (playerUuid == null || playerName == null || playerName.isBlank()) {
            throw new IllegalArgumentException("A cardinal UUID and name are required.");
        }
        cardinals.put(playerUuid.toString(), playerName);
    }

    public boolean revokeCardinal(UUID playerUuid) {
        return playerUuid != null && cardinals.remove(playerUuid.toString()) != null;
    }

    public boolean removeCardinalRecord(String playerUuid) {
        return playerUuid != null && cardinals.remove(playerUuid) != null;
    }

    public List<Map<String, Object>> getLeadershipHistory() {
        return copyHistoryForSerialization(leadershipHistory);
    }

    public Map<String, Object> getNextElection() {
        return new LinkedHashMap<>(nextElection);
    }

    public void setNextElection(Map<String, Object> deadline) {
        nextElection.clear();
        copyFlatMap(deadline, nextElection);
    }

    public Map<String, Object> getElectionDeadline() {
        return new LinkedHashMap<>(electionDeadline);
    }

    public void openElection(Map<String, Object> deadline) {
        electionDeadline.clear();
        copyFlatMap(deadline, electionDeadline);
        electionBallots.clear();
    }

    public void closeElection() {
        electionDeadline.clear();
        electionBallots.clear();
    }

    public boolean isElectionOpen() {
        return !electionDeadline.isEmpty();
    }

    public Map<String, String> getElectionBallots() {
        return new LinkedHashMap<>(electionBallots);
    }

    public void castElectionBallot(UUID cardinalUuid, String candidateUuid) {
        if (cardinalUuid == null || !isCardinal(cardinalUuid) || candidateUuid == null || candidateUuid.isBlank()) {
            throw new IllegalArgumentException("Invalid cardinal election ballot.");
        }
        if (electionBallots.containsKey(cardinalUuid.toString())) {
            throw new IllegalArgumentException("A cardinal may cast only one sealed ballot per election.");
        }
        electionBallots.put(cardinalUuid.toString(), candidateUuid);
    }

    public void recordCardinalChange(UUID playerUuid, String playerName, boolean appointed, long changedAt) {
        recordCardinalChange(playerUuid, playerName, appointed, changedAt, "LEADER_ACTION");
    }

    public void recordCardinalChange(UUID playerUuid, String playerName, boolean appointed, long changedAt, String reason) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("type", appointed ? "CARDINAL_APPOINTED" : "CARDINAL_REVOKED");
        entry.put("playerUuid", playerUuid.toString());
        entry.put("playerName", playerName);
        entry.put("changedAt", changedAt);
        entry.put("reason", reason);
        leadershipHistory.add(entry);
    }

    public void recordGovernanceChange(GovernanceMode previous, GovernanceMode current, long changedAt) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("type", "GOVERNANCE_CHANGED");
        entry.put("previousMode", previous.name());
        entry.put("currentMode", current.name());
        entry.put("changedAt", changedAt);
        leadershipHistory.add(entry);
    }

    public void recordElectionResult(int eligibleVoters, int castBallots, Map<String, Integer> tally,
            UUID winnerUuid, long resolvedAt) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("type", "CARDINAL_ELECTION_RESOLVED");
        entry.put("eligibleVoters", eligibleVoters);
        entry.put("castBallots", castBallots);
        entry.put("tally", new LinkedHashMap<>(tally));
        entry.put("winnerUuid", winnerUuid == null ? "" : winnerUuid.toString());
        entry.put("resolvedAt", resolvedAt);
        leadershipHistory.add(entry);
    }

    public static int cardinalSeatLimit(int followerCount, int baseSeats, int followersPerAdditionalSeat, int maximumSeats) {
        if (followerCount < 0 || baseSeats < 0 || followersPerAdditionalSeat <= 0 || maximumSeats < 0) {
            throw new IllegalArgumentException("Invalid cardinal seat formula.");
        }
        if (followerCount == 0) {
            return 0;
        }
        long scaled = baseSeats + (long) Math.max(0, followerCount - 1) / followersPerAdditionalSeat;
        return (int) Math.min(maximumSeats, scaled);
    }

    public Map<String, String> getExcommunicatedPlayers() {
        return excommunicatedPlayers;
    }

    public Set<String> getExcommunicatedTowns() {
        return excommunicatedTowns;
    }

    public Set<String> getExcommunicatedNations() {
        return excommunicatedNations;
    }

    public List<String> getMemes() {
        return new ArrayList<>(memes);
    }

    public void setMemes(Collection<String> memes) {
        this.memes.clear();
        if (memes == null) {
            return;
        }

        for (String meme : memes) {
            if (meme != null && !meme.isBlank()) {
                this.memes.add(meme);
            }
        }
    }

    public Map<String, String> getDoctrineAttitudes() {
        return new LinkedHashMap<>(doctrineAttitudes);
    }

    public Map<String, Object> getMemeCooldown() {
        return new LinkedHashMap<>(memeCooldown);
    }

    public void setMemeCooldown(Map<String, Object> cooldown) {
        memeCooldown.clear();
        if (cooldown != null) {
            memeCooldown.putAll(cooldown);
        }
    }

    public Map<String, Object> getDoctrineCooldown(String doctrineId) {
        Map<String, Object> cooldown = doctrineId == null ? null : doctrineCooldowns.get(doctrineId);
        return cooldown == null ? new LinkedHashMap<>() : new LinkedHashMap<>(cooldown);
    }

    public Map<String, Map<String, Object>> getDoctrineCooldowns() {
        Map<String, Map<String, Object>> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Map<String, Object>> entry : doctrineCooldowns.entrySet()) {
            copy.put(entry.getKey(), new LinkedHashMap<>(entry.getValue()));
        }
        return copy;
    }

    public void setDoctrineCooldown(String doctrineId, Map<String, Object> cooldown) {
        if (doctrineId == null || doctrineId.isBlank()) {
            return;
        }
        if (cooldown == null || cooldown.isEmpty()) {
            doctrineCooldowns.remove(doctrineId);
            return;
        }
        doctrineCooldowns.put(doctrineId, new LinkedHashMap<>(cooldown));
    }

    public String getDoctrineAttitude(String doctrineId) {
        return doctrineId == null ? null : doctrineAttitudes.get(doctrineId);
    }

    public void setDoctrineAttitude(String doctrineId, String attitudeId) {
        if (doctrineId == null || doctrineId.isBlank()) {
            return;
        }
        if (attitudeId == null || attitudeId.isBlank()) {
            doctrineAttitudes.remove(doctrineId);
            return;
        }
        doctrineAttitudes.put(doctrineId, attitudeId);
    }

    public void removeDoctrineAttitude(String doctrineId) {
        if (doctrineId != null) {
            doctrineAttitudes.remove(doctrineId);
        }
    }

    public boolean isPlayerExcommunicated(UUID playerUuid) {
        return playerUuid != null && excommunicatedPlayers.containsKey(playerUuid.toString());
    }

    public void excommunicatePlayer(UUID playerUuid, String playerName) {
        if (playerUuid != null && playerName != null) {
            excommunicatedPlayers.put(playerUuid.toString(), playerName);
        }
    }

    public boolean isTownExcommunicated(String townName) {
        return containsIgnoreCase(excommunicatedTowns, townName);
    }

    public void excommunicateTown(String townName) {
        if (townName != null && !townName.isBlank()) {
            excommunicatedTowns.add(townName);
        }
    }

    public boolean isNationExcommunicated(String nationName) {
        return containsIgnoreCase(excommunicatedNations, nationName);
    }

    public void excommunicateNation(String nationName) {
        if (nationName != null && !nationName.isBlank()) {
            excommunicatedNations.add(nationName);
        }
    }

    private void readStringSet(Object rawValue, Set<String> target) {
        if (rawValue instanceof Collection<?> collection) {
            for (Object entry : collection) {
                if (entry != null) {
                    target.add(String.valueOf(entry));
                }
            }
        }
    }

    private void copyFlatMap(Object rawValue, Map<String, Object> target) {
        if (rawValue instanceof Map<?, ?> values) {
            for (Map.Entry<?, ?> entry : values.entrySet()) {
                if (entry.getKey() != null) {
                    target.put(String.valueOf(entry.getKey()), entry.getValue());
                }
            }
        }
    }

    private void copyStringMap(Object rawValue, Map<String, String> target) {
        if (rawValue instanceof Map<?, ?> values) {
            for (Map.Entry<?, ?> entry : values.entrySet()) {
                if (entry.getKey() != null && entry.getValue() != null) {
                    target.put(String.valueOf(entry.getKey()), String.valueOf(entry.getValue()));
                }
            }
        }
    }

    private void copyHistory(Object rawValue, List<Map<String, Object>> target) {
        if (rawValue instanceof Collection<?> entries) {
            for (Object value : entries) {
                if (value instanceof Map<?, ?> map) {
                    Map<String, Object> copy = new LinkedHashMap<>();
                    copyFlatMap(map, copy);
                    if (!copy.isEmpty()) {
                        target.add(copy);
                    }
                }
            }
        }
    }

    private List<Map<String, Object>> copyHistoryForSerialization(List<Map<String, Object>> source) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (Map<String, Object> entry : source) {
            result.add(new LinkedHashMap<>(entry));
        }
        return result;
    }

    private Map<String, Map<String, Object>> serializeNestedDoctrineCooldowns() {
        Map<String, Map<String, Object>> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Map<String, Object>> entry : doctrineCooldowns.entrySet()) {
            copy.put(entry.getKey(), new LinkedHashMap<>(entry.getValue()));
        }
        return copy;
    }

    private boolean containsIgnoreCase(Set<String> values, String target) {
        if (target == null) {
            return false;
        }
        for (String value : values) {
            if (value.equalsIgnoreCase(target)) {
                return true;
            }
        }
        return false;
    }
}
