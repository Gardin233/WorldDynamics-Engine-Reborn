package com.thatguycy.worlddynamicsengine.model;

import java.math.BigDecimal;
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

/** 行会实体：保存成员、金库、等级经验、技能解锁、雇佣和旗帜信息。 */
@SerializableAs("WDEGuild")
public final class WDEGuild implements ConfigurationSerializable {
    private final UUID guildUuid;
    private final String typeId;
    private String name;
    private UUID leaderUuid;
    private final Set<UUID> members = new LinkedHashSet<>();
    private final Set<String> unlockedSkills = new LinkedHashSet<>();
    private final Set<String> outlawedByNations = new LinkedHashSet<>();
    private final Map<String, Long> employmentContracts = new LinkedHashMap<>();
    private BigDecimal treasury = BigDecimal.ZERO;
    private int level = 1;
    private BigDecimal experience = BigDecimal.ZERO;
    private int skillPoints;
    private Map<String, Object> banner;
    private final long createdAt;

    public WDEGuild(UUID guildUuid, String typeId, String name, UUID leaderUuid, long createdAt) {
        this.guildUuid = guildUuid;
        this.typeId = typeId;
        this.name = name;
        this.leaderUuid = leaderUuid;
        this.createdAt = createdAt;
        members.add(leaderUuid);
    }

    public WDEGuild(Map<String, Object> values) {
        guildUuid = UUID.fromString(String.valueOf(values.get("guildUuid")));
        typeId = String.valueOf(values.get("typeId"));
        name = String.valueOf(values.getOrDefault("name", "Guild"));
        leaderUuid = UUID.fromString(String.valueOf(values.get("leaderUuid")));
        createdAt = readLong(values.get("createdAt"), 0L);
        copyUuids(values.get("members"), members);
        members.add(leaderUuid);
        Object rawSkills = values.containsKey("unlockedSkills")
                ? values.get("unlockedSkills") : values.get("researchedTechnologies");
        copyStrings(rawSkills, unlockedSkills);
        copyNormalizedStrings(values.get("outlawedByNations"), outlawedByNations);
        copyLongMap(values.get("employmentContracts"), employmentContracts);
        try {
            treasury = new BigDecimal(String.valueOf(values.getOrDefault("treasury", "0")));
            if (treasury.signum() < 0) treasury = BigDecimal.ZERO;
        } catch (NumberFormatException ignored) {
            treasury = BigDecimal.ZERO;
        }
        level = Math.max(1, (int) readLong(values.get("level"), 1L));
        experience = decimal(values.get("experience"));
        long legacySkillPoints = readLong(values.get("technologyPoints"), 0L);
        skillPoints = Math.max(0, (int) readLong(values.get("skillPoints"), legacySkillPoints));
        if (values.get("banner") instanceof Map<?, ?> rawBanner) {
            banner = stringKeyedCopy(rawBanner);
        }
    }

    @Override
    public Map<String, Object> serialize() {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("guildUuid", guildUuid.toString());
        values.put("typeId", typeId);
        values.put("name", name);
        values.put("leaderUuid", leaderUuid.toString());
        values.put("members", members.stream().map(UUID::toString).toList());
        values.put("unlockedSkills", new ArrayList<>(unlockedSkills));
        values.put("outlawedByNations", new ArrayList<>(outlawedByNations));
        values.put("employmentContracts", new LinkedHashMap<>(employmentContracts));
        values.put("treasury", treasury.toPlainString());
        values.put("level", level);
        values.put("experience", experience.toPlainString());
        values.put("skillPoints", skillPoints);
        values.put("banner", banner == null ? Map.of() : new LinkedHashMap<>(banner));
        values.put("createdAt", createdAt);
        return values;
    }

    public UUID getGuildUuid() { return guildUuid; }
    public String getTypeId() { return typeId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public UUID getLeaderUuid() { return leaderUuid; }
    public void setLeaderUuid(UUID leaderUuid) {
        if (leaderUuid == null || !members.contains(leaderUuid)) {
            throw new IllegalArgumentException("The guild leader must be a member.");
        }
        this.leaderUuid = leaderUuid;
    }
    public Set<UUID> getMembers() { return Set.copyOf(members); }
    public Set<String> getUnlockedSkills() { return Set.copyOf(unlockedSkills); }
    public Set<String> getOutlawedByNations() { return Set.copyOf(outlawedByNations); }
    public Map<String, Long> getEmploymentContracts() { return Map.copyOf(employmentContracts); }
    public BigDecimal getTreasury() { return treasury; }
    public int getLevel() { return level; }
    public BigDecimal getExperience() { return experience; }
    public int getSkillPoints() { return skillPoints; }
    public long getCreatedAt() { return createdAt; }
    public BannerDesign getBanner() { return BannerDesign.fromMap(banner); }
    public boolean isMember(UUID playerUuid) { return playerUuid != null && members.contains(playerUuid); }
    public boolean isLeader(UUID playerUuid) { return playerUuid != null && leaderUuid.equals(playerUuid); }
    public boolean isOutlawedInNation(String nationName) {
        return nationName != null && outlawedByNations.contains(normalize(nationName));
    }
    public long getEmploymentEnd(String employerKey) {
        return employmentContracts.getOrDefault(employerKey, 0L);
    }
    public boolean isEmployedBy(String employerKey, long now) {
        return getEmploymentEnd(employerKey) > now;
    }

    public void addMember(UUID playerUuid) { members.add(playerUuid); }
    public void removeMember(UUID playerUuid) {
        if (!leaderUuid.equals(playerUuid)) members.remove(playerUuid);
    }
    public void setOutlawedByNation(String nationName, boolean outlawed) {
        if (nationName == null || nationName.isBlank()) return;
        String normalized = normalize(nationName);
        if (outlawed) outlawedByNations.add(normalized);
        else outlawedByNations.remove(normalized);
    }
    public void setEmployment(String employerKey, long endsAt) {
        if (employerKey == null || employerKey.isBlank()) {
            throw new IllegalArgumentException("Employer key is required.");
        }
        if (endsAt <= 0L) employmentContracts.remove(employerKey);
        else employmentContracts.put(employerKey, endsAt);
    }
    public boolean hasSkill(String skillId) { return unlockedSkills.contains(skillId); }
    public void unlockSkill(String skillId) { unlockedSkills.add(skillId); }
    public void lockSkill(String skillId) { unlockedSkills.remove(skillId); }
    public void addSkillPoints(int amount) {
        if (amount > 0) skillPoints = Math.addExact(skillPoints, amount);
    }
    public void addExperience(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) throw new IllegalArgumentException("Experience must be positive.");
        experience = experience.add(amount);
    }
    public void subtractExperience(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0 || experience.compareTo(amount) < 0) {
            throw new IllegalArgumentException("Insufficient guild experience.");
        }
        experience = experience.subtract(amount);
    }
    public void levelUp() {
        addLevels(1);
    }
    public void addLevels(int amount) {
        if (amount <= 0) return;
        level = Math.addExact(level, amount);
        skillPoints = Math.addExact(skillPoints, amount);
    }
    public void spendSkillPoints(int amount) {
        if (amount <= 0 || skillPoints < amount) throw new IllegalArgumentException("Insufficient skill points.");
        skillPoints -= amount;
    }
    public Progress snapshotProgress() {
        return new Progress(level, experience, skillPoints);
    }
    public void restoreProgress(Progress progress) {
        if (progress == null) throw new IllegalArgumentException("Guild progress is required.");
        level = progress.level();
        experience = progress.experience();
        skillPoints = progress.skillPoints();
    }
    public void setBanner(BannerDesign design) { banner = design == null ? null : design.toMap(); }
    public void creditTreasury(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) throw new IllegalArgumentException("Credit must be positive.");
        treasury = treasury.add(amount);
    }
    public void debitTreasury(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0 || treasury.compareTo(amount) < 0) {
            throw new IllegalArgumentException("Insufficient guild treasury.");
        }
        treasury = treasury.subtract(amount);
    }

    public static WDEGuild deserialize(Map<String, Object> values) { return new WDEGuild(values); }

    public record Progress(int level, BigDecimal experience, int skillPoints) {}

    private static void copyUuids(Object raw, Set<UUID> target) {
        if (!(raw instanceof Collection<?> entries)) return;
        for (Object entry : entries) {
            try {
                target.add(UUID.fromString(String.valueOf(entry)));
            } catch (IllegalArgumentException ignored) {
                // Ignore malformed legacy member IDs.
            }
        }
    }

    private static void copyStrings(Object raw, Set<String> target) {
        if (!(raw instanceof Collection<?> entries)) return;
        for (Object entry : entries) if (entry != null) target.add(String.valueOf(entry));
    }

    private static void copyNormalizedStrings(Object raw, Set<String> target) {
        if (!(raw instanceof Collection<?> entries)) return;
        for (Object entry : entries) if (entry != null) target.add(normalize(String.valueOf(entry)));
    }

    private static void copyLongMap(Object raw, Map<String, Long> target) {
        if (!(raw instanceof Map<?, ?> values)) return;
        values.forEach((key, value) -> {
            if (key != null && value instanceof Number number && number.longValue() > 0L) {
                target.put(String.valueOf(key), number.longValue());
            }
        });
    }

    private static String normalize(String value) {
        return value.trim().toLowerCase(java.util.Locale.ROOT);
    }

    private static Map<String, Object> stringKeyedCopy(Map<?, ?> raw) {
        Map<String, Object> copy = new LinkedHashMap<>();
        raw.forEach((key, value) -> {
            if (key != null) copy.put(String.valueOf(key), value);
        });
        return copy;
    }

    private static long readLong(Object raw, long fallback) {
        return raw instanceof Number number ? number.longValue() : fallback;
    }

    private static BigDecimal decimal(Object raw) {
        try {
            BigDecimal value = new BigDecimal(String.valueOf(raw));
            return value.signum() < 0 ? BigDecimal.ZERO : value;
        } catch (NumberFormatException ignored) {
            return BigDecimal.ZERO;
        }
    }
}
