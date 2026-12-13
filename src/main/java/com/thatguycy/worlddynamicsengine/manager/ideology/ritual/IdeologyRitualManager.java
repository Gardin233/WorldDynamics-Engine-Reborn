package com.thatguycy.worlddynamicsengine.manager.ideology.ritual;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.manager.ideology.inspiration.InspirationManager;
import com.thatguycy.worlddynamicsengine.manager.storage.DataStorageManager;
import com.thatguycy.worlddynamicsengine.model.IdeologyRitualDefinition;
import com.thatguycy.worlddynamicsengine.model.WDEChurch;
import com.thatguycy.worlddynamicsengine.model.WDEreligion;
import com.thatguycy.worlddynamicsengine.model.WDEresident;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/** 管理意识形态仪式的注册、金库扣费、运行中会话和结果判定。 */
public final class IdeologyRitualManager {
    private static final String STORAGE_CATEGORY = "ideology_rituals";
    private static final String CHURCHES_CATEGORY = "ideology_churches";
    private static final String RELIGIONS_CATEGORY = "religions";
    private static final int MONEY_SCALE = 2;

    /** 保存从单个仪式 YAML 加载的执行参数和识别别名。 */
    public record RitualTemplate(String id, String displayName, List<String> aliases,
            int requiredParticipants, long durationSeconds, double rangeBlocks,
            double followerWeight, double cardinalWeight,
            double ideologyLeaderWeight, double synodalChurchHeadWeight,
            boolean requiresBaptismTarget, int minimumAudience,
            double forcedConversionChance, double conversionCostDiscount,
            long discountDurationSeconds) {
        public RitualTemplate {
            aliases = aliases == null ? List.of() : List.copyOf(aliases);
        }

        public RitualTemplate(String id, String displayName, List<String> aliases,
                int requiredParticipants, long durationSeconds, double rangeBlocks,
                double followerWeight, double cardinalWeight,
                double ideologyLeaderWeight, double synodalChurchHeadWeight) {
            this(id, displayName, aliases, requiredParticipants, durationSeconds, rangeBlocks,
                    followerWeight, cardinalWeight, ideologyLeaderWeight, synodalChurchHeadWeight,
                    false, 0, 0D, 0D, 0L);
        }
    }

    /**
     * 封装已完成仪式的结果及其参与者状态。
     */
    public enum RitualResult {
        TERRIBLE("糟糕"),
        MEDIOCRE("平庸"),
        SUCCESS("成功"),
        PERFECT("完美");

        private final String displayName;

        RitualResult(String displayName) {
            this.displayName = displayName;
        }

        public String displayName() {
            return displayName;
        }
    }

    /**
     * 保存进行中仪式的参与者、期限和执行状态。
     */
    private record ActiveRitual(UUID sessionUuid, IdeologyRitualDefinition definition,
            RitualTemplate template, UUID hostUuid, String hostName, List<UUID> duelistUuids,
            long startedAt, long endsAt) {}

    private final WorldDynamicsEngine plugin;
    private final DataStorageManager storage;
    private final Map<UUID, IdeologyRitualDefinition> definitions = new LinkedHashMap<>();
    private final Map<String, RitualTemplate> templates = new LinkedHashMap<>();
    private final Map<UUID, ActiveRitual> activeBySession = new LinkedHashMap<>();
    private final Map<UUID, UUID> activeSessionByCoreParticipant = new LinkedHashMap<>();

    public IdeologyRitualManager(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
        this.storage = plugin.getDataStorageManager();
        loadTemplates();
        loadAll();
    }

    /** 从文化仪式目录聚合配置中构建可用模板注册表。 */
    private void loadTemplates() {
        templates.clear();
        ConfigurationSection configured = plugin.getIdeologyConfig()
                .getConfigurationSection("ritualTypes");
        if (configured == null) {
            addTemplate(defaultTemplate("inspiring_speech", "激励演讲",
                    List.of("speech", "演讲"), 0));
            addTemplate(defaultTemplate("honor_duel", "荣耀对决",
                    List.of("duel", "对决"), 2));
            addTemplate(new RitualTemplate("indoctrination", "教化仪式",
                    List.of("baptism", "教化", "受洗"), 1, 900L, 48D,
                    0.02D, 0.05D, 0.20D, 0.20D,
                    true, 2, 0.35D, 0.50D, 604800L));
            return;
        }
        for (String key : configured.getKeys(false)) {
            ConfigurationSection section = configured.getConfigurationSection(key);
            if (section == null) continue;
            String id = section.getString("id", key).trim().toLowerCase(Locale.ROOT);
            if (!id.matches("[a-z0-9_.-]+")) {
                plugin.getLogger().warning("Ignoring ritual type with invalid id: " + id);
                continue;
            }
            int requiredParticipants = section.getInt("requiredParticipants", 0);
            if (requiredParticipants < 0 || requiredParticipants > 16) {
                plugin.getLogger().warning("Ignoring ritual type with invalid requiredParticipants: " + id);
                continue;
            }
            double defaultWeight = 0.02D;
            ConfigurationSection weights = section.getConfigurationSection("weights");
            RitualTemplate template = new RitualTemplate(
                    id,
                    section.getString("displayName", id),
                    section.getStringList("aliases"),
                    requiredParticipants,
                    Math.max(1L, section.getLong("durationSeconds", 900L)),
                    finiteAtLeast(section.getDouble("rangeBlocks", 48D), 1D, 48D),
                    readWeight(weights, "follower", defaultWeight),
                    readWeight(weights, "cardinal", 0.05D),
                    readWeight(weights, "ideologyLeader", 0.20D),
                    readWeight(weights, "synodalChurchHead", 0.20D),
                    section.getBoolean("baptism.enabled", false),
                    Math.max(0, Math.min(64, section.getInt("baptism.minimumAudience", 0))),
                    clampProbability(section.getDouble("baptism.forcedConversionChance", 0D)),
                    clampProbability(section.getDouble("baptism.conversionCostDiscount", 0D)),
                    Math.max(0L, Math.min(30L * 24L * 60L * 60L,
                            section.getLong("baptism.discountDurationSeconds", 0L))));
            if (template.requiresBaptismTarget()
                    && (template.requiredParticipants() != 1 || template.minimumAudience() < 1)) {
                plugin.getLogger().warning("Ignoring baptism ritual with invalid participant requirements: " + id);
                continue;
            }
            addTemplate(template);
        }
    }

    /** 在未加载到任何分模块配置时保留旧版内置模板行为。 */
    private RitualTemplate defaultTemplate(String id, String displayName,
            List<String> aliases, int requiredDuelists) {
        return new RitualTemplate(id, displayName, aliases, requiredDuelists,
                900L, 48D, 0.02D, 0.05D, 0.20D, 0.20D,
                false, 0, 0D, 0D, 0L);
    }

    /** 按规范化 ID 注册一个仪式模板。 */
    private void addTemplate(RitualTemplate template) {
        templates.put(template.id().toLowerCase(Locale.ROOT), template);
    }

    /** 读取并限制单个身份权重到有效区间。 */
    private double readWeight(ConfigurationSection section, String key, double fallback) {
        if (section == null) return fallback;
        return Math.min(1D, finiteAtLeast(section.getDouble(key, fallback), 0D, fallback));
    }

    /** 将无效数值替换为默认值，并应用最小值约束。 */
    private double finiteAtLeast(double value, double minimum, double fallback) {
        return Double.isFinite(value) ? Math.max(minimum, value) : fallback;
    }

    private static double clampProbability(double value) {
        return Double.isFinite(value) ? Math.max(0D, Math.min(1D, value)) : 0D;
    }

    /** 按模板 ID、显示名称或别名查找仪式模板。 */
    public synchronized RitualTemplate resolveTemplate(String token) {
        if (token == null) return null;
        String normalized = token.trim();
        for (RitualTemplate template : templates.values()) {
            if (template.id().equalsIgnoreCase(normalized)
                    || template.displayName().equalsIgnoreCase(normalized)
                    || template.aliases().stream().anyMatch(alias -> alias.equalsIgnoreCase(normalized))) {
                return template;
            }
        }
        return null;
    }

    /** 返回命令补全可用的模板 ID、别名和显示名称。 */
    public synchronized List<String> getTemplateTokens() {
        LinkedHashSet<String> tokens = new LinkedHashSet<>();
        for (RitualTemplate template : templates.values()) {
            tokens.add(template.id());
            template.aliases().stream()
                    .filter(alias -> !alias.isBlank()
                            && alias.chars().noneMatch(Character::isWhitespace))
                    .forEach(tokens::add);
            if (!template.displayName().isBlank()
                    && template.displayName().chars().noneMatch(Character::isWhitespace)) {
                tokens.add(template.displayName());
            }
        }
        return List.copyOf(tokens);
    }

    public synchronized void loadAll() {
        definitions.clear();
        for (Map.Entry<UUID, IdeologyRitualDefinition> entry
                : storage.loadUuidKeyed(STORAGE_CATEGORY, IdeologyRitualDefinition.class).entrySet()) {
            definitions.put(entry.getKey(), entry.getValue());
        }
    }

    /** 热重载仪式模板及已注册仪式定义。 */
    public synchronized void reload() {
        loadTemplates();
        loadAll();
    }

    public synchronized List<IdeologyRitualDefinition> getRituals(String ideologyName) {
        WDEreligion ideology = plugin.getReligionManager().getReligion(ideologyName);
        if (ideology == null) return List.of();
        return definitions.values().stream()
                .filter(definition -> definition.getIdeologyUuid().equals(ideology.getIdeologyUuid()))
                .sorted(Comparator.comparing(IdeologyRitualDefinition::getRitualName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    public synchronized IdeologyRitualDefinition registerRitual(
            Player actor, String ideologyName, String templateToken, String ritualName) {
        if (actor == null) throw new IllegalArgumentException("A player is required.");
        WDEreligion ideology = requireIdeology(ideologyName);
        RitualTemplate template = resolveTemplate(templateToken);
        if (template == null) throw new IllegalArgumentException("Unknown ritual template.");
        validateRitualName(ritualName);
        if (getRituals(ideology.getReligionName()).stream()
                .anyMatch(definition -> definition.getRitualName().equalsIgnoreCase(ritualName))) {
            throw new IllegalArgumentException("A ritual with that name already exists.");
        }
        requireDefiningAuthority(actor, ideology);

        BigDecimal cost = readCreationCost();
        long now = System.currentTimeMillis();
        IdeologyRitualDefinition definition = new IdeologyRitualDefinition(
                UUID.randomUUID(), ideology.getIdeologyUuid(), ideology.getReligionName(),
                template.id(), ritualName, actor.getUniqueId(), actor.getName(), now, cost);

        if (ideology.getGovernanceMode() == WDEreligion.GovernanceMode.SYNODAL) {
            registerSynodalRitual(actor, ideology, definition, cost, now);
        } else {
            WDEreligion updated = WDEreligion.deserialize(ideology.serialize());
            if (cost.signum() > 0) updated.debitGovernanceFee(cost);
            storage.saveEntities(List.of(
                    write(RELIGIONS_CATEGORY, updated.getReligionName().toLowerCase(Locale.ROOT), updated),
                    write(STORAGE_CATEGORY, definition.getRitualUuid().toString(), definition)));
            plugin.getReligionManager().publishPersistedReligion(updated);
        }
        definitions.put(definition.getRitualUuid(), definition);
        return definition;
    }

    public synchronized UUID startRitual(Player host, String ideologyName, String ritualToken, List<Player> duelists) {
        if (host == null) throw new IllegalArgumentException("A host is required.");
        WDEreligion ideology = requireIdeology(ideologyName);
        WDEresident hostResident = plugin.getResidentManager().getResident(host.getUniqueId());
        if (hostResident == null || !ideology.getReligionName().equalsIgnoreCase(hostResident.getReligionName())
                || ideology.isPlayerExcommunicated(host.getUniqueId())) {
            throw new IllegalArgumentException("The host must follow this ideology.");
        }
        IdeologyRitualDefinition definition = findRitual(ideology, ritualToken);
        if (definition == null) throw new IllegalArgumentException("Ritual not found.");
        RitualTemplate template = resolveTemplate(definition.getTemplateId());
        if (template == null) throw new IllegalStateException("Ritual template is no longer available.");
        if (activeSessionByCoreParticipant.containsKey(host.getUniqueId())) {
            throw new IllegalArgumentException("The host is already part of an active ritual.");
        }

        List<Player> requiredDuelists = duelists == null ? List.of() : duelists;
        if (requiredDuelists.size() != template.requiredParticipants()) {
            throw new IllegalArgumentException("Invalid ritual participant count.");
        }
        List<UUID> duelistUuids = new ArrayList<>();
        Set<UUID> uniqueDuelists = new LinkedHashSet<>();
        for (Player duelist : requiredDuelists) {
            if (template.requiresBaptismTarget()) {
                validateBaptismTarget(ideology, host, duelist, uniqueDuelists, template, true);
            } else {
                validateDuelist(ideology, host, duelist, uniqueDuelists, template);
            }
            duelistUuids.add(duelist.getUniqueId());
        }
        if (template.requiresBaptismTarget()
                && countNearbyAudience(host, duelistUuids.get(0), template.rangeBlocks())
                        < template.minimumAudience()) {
            throw new IllegalArgumentException("Insufficient ritual audience.");
        }

        long now = System.currentTimeMillis();
        UUID sessionUuid = UUID.randomUUID();
        ActiveRitual session = new ActiveRitual(sessionUuid, definition, template,
                host.getUniqueId(), host.getName(), duelistUuids, now,
                Math.addExact(now, Math.multiplyExact(template.durationSeconds(), 1000L)));
        activeBySession.put(sessionUuid, session);
        activeSessionByCoreParticipant.put(host.getUniqueId(), sessionUuid);
        for (UUID duelistUuid : duelistUuids) {
            activeSessionByCoreParticipant.put(duelistUuid, sessionUuid);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> completeIfActive(sessionUuid),
                Math.max(1L, template.durationSeconds() * 20L));
        return sessionUuid;
    }

    public synchronized boolean cancelForQuit(UUID playerUuid) {
        UUID sessionUuid = activeSessionByCoreParticipant.get(playerUuid);
        if (sessionUuid == null) return false;
        ActiveRitual session = activeBySession.get(sessionUuid);
        if (session == null) return false;
        boolean critical = session.hostUuid().equals(playerUuid) || session.duelistUuids().contains(playerUuid);
        if (!critical) return false;
        cancelSession(sessionUuid, "核心参与者离线，仪式已取消。");
        return true;
    }

    public synchronized void cancelAll() {
        for (UUID sessionUuid : new ArrayList<>(activeBySession.keySet())) {
            cancelSession(sessionUuid, "插件正在关闭，仪式已取消。");
        }
    }

    private void registerSynodalRitual(Player actor, WDEreligion ideology,
            IdeologyRitualDefinition definition, BigDecimal cost, long now) {
        List<WDEChurch> activeChurches = plugin.getIdeologyChurchManager().getChurches(ideology.getReligionName())
                .stream().filter(WDEChurch::isActive)
                .sorted(Comparator.comparing(church -> church.getChurchUuid().toString()))
                .toList();
        if (activeChurches.isEmpty()) {
            throw new IllegalArgumentException("This synodal ideology has no active churches.");
        }
        BigDecimal totalTreasury = activeChurches.stream()
                .map(WDEChurch::getTreasuryBalance)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (totalTreasury.compareTo(cost) < 0) {
            throw new IllegalArgumentException("Insufficient synodal church treasuries.");
        }

        List<WDEChurch> changedChurches = new ArrayList<>();
        List<DataStorageManager.EntityWrite> writes = new ArrayList<>();
        List<BigDecimal> shares = calculateSynodalShares(activeChurches, totalTreasury, cost);
        for (int index = 0; index < activeChurches.size(); index++) {
            WDEChurch church = WDEChurch.deserialize(activeChurches.get(index).serialize());
            BigDecimal share = shares.get(index);
            if (share.signum() > 0) {
                church.debitTreasury(share, definition.getRitualUuid(),
                        "ritual:" + actor.getUniqueId(), now);
            }
            changedChurches.add(church);
            writes.add(write(CHURCHES_CATEGORY, church.getChurchUuid().toString(), church));
        }
        writes.add(write(STORAGE_CATEGORY, definition.getRitualUuid().toString(), definition));
        storage.saveEntities(writes);
        for (WDEChurch church : changedChurches) {
            plugin.getIdeologyChurchManager().publishPersistedChurch(church);
        }
    }

    private List<BigDecimal> calculateSynodalShares(List<WDEChurch> churches,
            BigDecimal totalTreasury, BigDecimal cost) {
        List<BigDecimal> shares = new ArrayList<>();
        List<BigDecimal> remainders = new ArrayList<>();
        BigDecimal assigned = BigDecimal.ZERO.setScale(MONEY_SCALE, RoundingMode.UNNECESSARY);
        for (WDEChurch church : churches) {
            BigDecimal rawShare = cost.multiply(church.getTreasuryBalance())
                    .divide(totalTreasury, MONEY_SCALE + 4, RoundingMode.DOWN);
            BigDecimal share = rawShare.setScale(MONEY_SCALE, RoundingMode.DOWN);
            shares.add(share);
            remainders.add(rawShare.subtract(share));
            assigned = assigned.add(share);
        }

        BigDecimal cent = new BigDecimal("0.01");
        BigDecimal remaining = cost.subtract(assigned).setScale(MONEY_SCALE, RoundingMode.UNNECESSARY);
        while (remaining.signum() > 0) {
            int target = -1;
            BigDecimal bestRemainder = BigDecimal.valueOf(-1);
            for (int index = 0; index < churches.size(); index++) {
                BigDecimal candidateShare = shares.get(index).add(cent);
                if (candidateShare.compareTo(churches.get(index).getTreasuryBalance()) > 0) {
                    continue;
                }
                BigDecimal remainder = remainders.get(index);
                if (remainder.compareTo(bestRemainder) > 0) {
                    bestRemainder = remainder;
                    target = index;
                }
            }
            if (target < 0) {
                throw new IllegalArgumentException("Insufficient synodal church treasuries.");
            }
            shares.set(target, shares.get(target).add(cent));
            remainders.set(target, BigDecimal.ZERO);
            remaining = remaining.subtract(cent);
        }
        return shares;
    }

    private void completeIfActive(UUID sessionUuid) {
        ActiveRitual session;
        synchronized (this) {
            session = activeBySession.get(sessionUuid);
        }
        if (session == null) return;
        Player host = Bukkit.getPlayer(session.hostUuid());
        if (host == null || !host.isOnline()) {
            synchronized (this) {
                cancelSession(sessionUuid, "主持人离线，仪式已取消。");
            }
            return;
        }
        for (UUID duelistUuid : session.duelistUuids()) {
            Player duelist = Bukkit.getPlayer(duelistUuid);
            if (duelist == null || !duelist.isOnline()) {
                synchronized (this) {
                    cancelSession(sessionUuid, "决斗者离线，仪式已取消。");
                }
                return;
            }
        }

        if (session.template().requiresBaptismTarget()) {
            WDEreligion ideology = plugin.getReligionManager()
                    .getReligion(session.definition().getIdeologyName());
            WDEresident hostResident = plugin.getResidentManager().getResident(session.hostUuid());
            if (ideology == null || hostResident == null
                    || !ideology.getReligionName().equalsIgnoreCase(hostResident.getReligionName())
                    || ideology.isPlayerExcommunicated(session.hostUuid())) {
                synchronized (this) {
                    cancelSession(sessionUuid, "教化者已不再是该文化的有效教徒，仪式已取消。");
                }
                return;
            }
            Player target = Bukkit.getPlayer(session.duelistUuids().get(0));
            try {
                validateBaptismTarget(ideology, host, target,
                        new LinkedHashSet<>(), session.template(), false);
            } catch (IllegalArgumentException ex) {
                synchronized (this) {
                    cancelSession(sessionUuid, "受洗者已不符合教化条件，仪式已取消。");
                }
                return;
            }
            if (countNearbyAudience(host, target.getUniqueId(), session.template().rangeBlocks())
                    < session.template().minimumAudience()) {
                synchronized (this) {
                    cancelSession(sessionUuid, "观众人数不足，仪式已取消。");
                }
                return;
            }
        }

        List<Player> participants = collectParticipants(session, host);
        double weight = calculateWeight(session.template(), session.definition(), participants);
        RitualResult result = rollResult(weight);
        applyRitualRewards(session, result, participants);
        if (session.template().requiresBaptismTarget()) {
            applyBaptismOutcome(session, result);
        }
        synchronized (this) {
            removeSession(sessionUuid);
        }
        for (Player participant : participants) {
            participant.sendMessage(plugin.formatLocaleMessage("ritual_completed",
                    session.definition().getRitualName(), result.displayName(),
                    String.format(Locale.ROOT, "%.2f", weight * 100D) + "%"));
        }
        for (UUID targetUuid : session.template().requiresBaptismTarget()
                ? session.duelistUuids() : List.<UUID>of()) {
            Player target = Bukkit.getPlayer(targetUuid);
            if (target != null && target.isOnline()) {
                target.sendMessage(plugin.formatLocaleMessage("ritual_completed",
                        session.definition().getRitualName(), result.displayName(),
                        String.format(Locale.ROOT, "%.2f", weight * 100D) + "%"));
            }
        }
    }

    private List<Player> collectParticipants(ActiveRitual session, Player host) {
        WDEreligion ideology = plugin.getReligionManager().getReligion(session.definition().getIdeologyName());
        if (ideology == null) return List.of(host);
        double rangeSquared = Math.pow(session.template().rangeBlocks(), 2D);
        Location center = host.getLocation();
        List<Player> participants = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!player.getWorld().equals(center.getWorld())
                    || player.getLocation().distanceSquared(center) > rangeSquared) {
                continue;
            }
            WDEresident resident = plugin.getResidentManager().getResident(player.getUniqueId());
            if (resident != null && ideology.getReligionName().equalsIgnoreCase(resident.getReligionName())
                    && !ideology.isPlayerExcommunicated(player.getUniqueId())) {
                participants.add(player);
            }
        }
        return participants;
    }

    /** 根据模板权重和参与者最高身份计算评级判定权重。 */
    private double calculateWeight(RitualTemplate template, IdeologyRitualDefinition definition,
            Collection<Player> participants) {
        WDEreligion ideology = plugin.getReligionManager().getReligion(definition.getIdeologyName());
        if (ideology == null || participants == null || participants.isEmpty()) return 0D;
        double weight = 0D;
        InspirationManager inspirations = plugin.getInspirationManager();
        for (Player participant : participants) {
            UUID uuid = participant.getUniqueId();
            double participantWeight = template.followerWeight();
            if (ideology.isCardinal(uuid)) {
                participantWeight = Math.max(participantWeight, template.cardinalWeight());
            }
            if (uuid.equals(ideology.getPontiffUuid())
                    && ideology.getGovernanceMode() != WDEreligion.GovernanceMode.SYNODAL) {
                participantWeight = Math.max(participantWeight, template.ideologyLeaderWeight());
            }
            if (ideology.getGovernanceMode() == WDEreligion.GovernanceMode.SYNODAL
                    && plugin.getIdeologyChurchManager().isChurchHead(uuid)) {
                participantWeight = Math.max(participantWeight, template.synodalChurchHeadWeight());
            }
            boolean ritualImmersionApplied = participantWeight > 0D && inspirations != null
                    && inspirations.consumeRitualImmersionCharge(participant);
            participantWeight = applyRitualImmersionBonus(participantWeight, ritualImmersionApplied);
            weight += participantWeight;
        }
        return clampRitualWeight(weight);
    }

    static double applyRitualImmersionBonus(double participantWeight, boolean inspired) {
        return inspired ? participantWeight * 2D : participantWeight;
    }

    static double clampRitualWeight(double weight) {
        return Math.max(0D, Math.min(1D, weight));
    }

    private RitualResult rollResult(double weight) {
        double w = Math.max(0D, Math.min(1D, weight));
        double floor = 0.03D;
        double terrible = floor + (1D - w) * 0.45D;
        double mediocre = floor + (1D - Math.abs(w - 0.35D)) * 0.22D;
        double success = floor + w * 0.30D;
        double perfect = floor + w * 0.42D;
        double total = terrible + mediocre + success + perfect;
        double roll = ThreadLocalRandom.current().nextDouble(total);
        if (roll < terrible) return RitualResult.TERRIBLE;
        roll -= terrible;
        if (roll < mediocre) return RitualResult.MEDIOCRE;
        roll -= mediocre;
        if (roll < success) return RitualResult.SUCCESS;
        return RitualResult.PERFECT;
    }

    private void applyRitualRewards(ActiveRitual session, RitualResult result, List<Player> participants) {
        if (plugin.getRitualMoodDoctrineManager() != null) {
            plugin.getRitualMoodDoctrineManager().onRitualCompleted(participants);
        }
    }

    private void applyBaptismOutcome(ActiveRitual session, RitualResult result) {
        if (result != RitualResult.SUCCESS && result != RitualResult.PERFECT) return;
        UUID targetUuid = session.duelistUuids().get(0);
        Player target = Bukkit.getPlayer(targetUuid);
        WDEresident resident = plugin.getResidentManager().getResident(targetUuid);
        WDEreligion ideology = plugin.getReligionManager()
                .getReligion(session.definition().getIdeologyName());
        if (target == null || resident == null || ideology == null) return;
        if (ideology.isPlayerExcommunicated(targetUuid)) {
            target.sendMessage(plugin.getLocaleMessage("religion_target_excommunicated"));
            return;
        }

        boolean forceConversion = shouldForceBaptism(
                session.template().forcedConversionChance(), ThreadLocalRandom.current().nextDouble());
        if (forceConversion && canForceBaptism(resident, ideology)) {
            String oldReligion = resident.getReligionName();
            resident.setReligionName(ideology.getReligionName());
            resident.setReligionChosen(true);
            plugin.getFaithConflictManager().onPersonalFaithChanged(resident, oldReligion);
            plugin.getResidentManager().saveResident(resident);
            plugin.getReligionManager().onResidentIdeologyChanged(targetUuid);
            plugin.getIdeologyChurchManager().onResidentIdeologyChanged(targetUuid);
            plugin.getReligionManager().awardProselytizingMoodForJoin(ideology.getReligionName());
            target.sendMessage(plugin.formatLocaleMessage(
                    "ritual_baptism_converted", ideology.getReligionName()));
            return;
        }

        double discount = session.template().conversionCostDiscount();
        long durationSeconds = session.template().discountDurationSeconds();
        if (discount <= 0D || durationSeconds <= 0L) return;
        long expiresAt = Math.addExact(System.currentTimeMillis(),
                Math.multiplyExact(durationSeconds, 1000L));
        resident.grantConversionDiscount(ideology.getReligionName(), discount, expiresAt);
        plugin.getResidentManager().saveResident(resident);
        target.sendMessage(plugin.formatLocaleMessage(
                "ritual_baptism_discount", ideology.getReligionName(),
                String.format(Locale.ROOT, "%.0f", discount * 100D),
                durationSeconds));
    }

    static boolean shouldForceBaptism(double chance, double roll) {
        return roll >= 0D && roll < clampProbability(chance);
    }

    private boolean canForceBaptism(WDEresident resident, WDEreligion targetIdeology) {
        if (targetIdeology.getReligionName().equalsIgnoreCase(resident.getReligionName())) return false;
        if (targetIdeology.isPlayerExcommunicated(resident.getUserUUID())) return false;
        var religions = plugin.getReligionManager();
        if (religions.getLedIdeology(resident.getUserUUID()) != null
                && !religions.canLeaveLeadership(resident.getUserUUID())) {
            return false;
        }
        WDEreligion currentIdeology = religions.getReligion(resident.getReligionName());
        var currentChurch = plugin.getIdeologyChurchManager()
                .getActiveChurchForResident(resident, currentIdeology);
        return currentChurch == null
                || !resident.getUserUUID().equals(currentChurch.getHeadUuid());
    }

    private int countNearbyAudience(Player host, UUID targetUuid, double rangeBlocks) {
        double rangeSquared = Math.pow(rangeBlocks, 2D);
        Location center = host.getLocation();
        int audience = 0;
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getUniqueId().equals(host.getUniqueId())
                    || player.getUniqueId().equals(targetUuid)
                    || !player.getWorld().equals(center.getWorld())
                    || player.getLocation().distanceSquared(center) > rangeSquared) {
                continue;
            }
            audience++;
        }
        return audience;
    }

    private void validateDuelist(WDEreligion ideology, Player host, Player duelist,
            Set<UUID> uniqueDuelists, RitualTemplate template) {
        if (duelist == null || !duelist.isOnline() || duelist.getUniqueId().equals(host.getUniqueId())
                || !uniqueDuelists.add(duelist.getUniqueId())
                || activeSessionByCoreParticipant.containsKey(duelist.getUniqueId())) {
            throw new IllegalArgumentException("Invalid ritual duelist.");
        }
        WDEresident resident = plugin.getResidentManager().getResident(duelist.getUniqueId());
        if (resident == null || !ideology.getReligionName().equalsIgnoreCase(resident.getReligionName())
                || ideology.isPlayerExcommunicated(duelist.getUniqueId())) {
            throw new IllegalArgumentException("Duelists must follow this ideology.");
        }
        if (!duelist.getWorld().equals(host.getWorld())
                || duelist.getLocation().distanceSquared(host.getLocation())
                > Math.pow(template.rangeBlocks(), 2D)) {
            throw new IllegalArgumentException("Duelists must stand inside the ritual range.");
        }
    }

    private void validateBaptismTarget(WDEreligion ideology, Player host, Player target,
            Set<UUID> uniqueTargets, RitualTemplate template, boolean requireInactive) {
        if (ideology == null || target == null || !target.isOnline()
                || target.getUniqueId().equals(host.getUniqueId())
                || !uniqueTargets.add(target.getUniqueId())
                || (requireInactive && activeSessionByCoreParticipant.containsKey(target.getUniqueId()))) {
            throw new IllegalArgumentException("Invalid baptism target.");
        }
        WDEresident resident = plugin.getResidentManager().getResident(target.getUniqueId());
        if (resident == null || ideology.getReligionName().equalsIgnoreCase(resident.getReligionName())) {
            throw new IllegalArgumentException("The baptism target must be a non-follower.");
        }
        if (!target.getWorld().equals(host.getWorld())
                || target.getLocation().distanceSquared(host.getLocation())
                        > Math.pow(template.rangeBlocks(), 2D)) {
            throw new IllegalArgumentException("The baptism target must stand inside the ritual range.");
        }
    }

    private IdeologyRitualDefinition findRitual(WDEreligion ideology, String token) {
        if (token == null || token.isBlank()) return null;
        try {
            UUID uuid = UUID.fromString(token);
            IdeologyRitualDefinition definition = definitions.get(uuid);
            return definition != null && definition.getIdeologyUuid().equals(ideology.getIdeologyUuid())
                    ? definition : null;
        } catch (IllegalArgumentException ignored) {
            return definitions.values().stream()
                    .filter(definition -> definition.getIdeologyUuid().equals(ideology.getIdeologyUuid()))
                    .filter(definition -> definition.getRitualName().equalsIgnoreCase(token))
                    .findFirst().orElse(null);
        }
    }

    private void requireDefiningAuthority(Player actor, WDEreligion ideology) {
        if (ideology.getGovernanceMode() == WDEreligion.GovernanceMode.SYNODAL) {
            WDEresident resident = plugin.getResidentManager().getResident(actor.getUniqueId());
            WDEChurch church = plugin.getIdeologyChurchManager().getActiveChurchForResident(resident, ideology);
            if (church == null || !actor.getUniqueId().equals(church.getHeadUuid())) {
                throw new IllegalArgumentException("Only an active church head may define synodal rituals.");
            }
            return;
        }
        if (!actor.getUniqueId().equals(ideology.getPontiffUuid())) {
            throw new IllegalArgumentException("Only the ideology leader may define rituals.");
        }
    }

    private WDEreligion requireIdeology(String ideologyName) {
        WDEreligion ideology = plugin.getReligionManager().getReligion(ideologyName);
        if (ideology == null) throw new IllegalArgumentException("Ideology not found.");
        return ideology;
    }

    private void validateRitualName(String name) {
        if (name == null || name.isBlank() || weightedLength(name) > 60) {
            throw new IllegalArgumentException("Invalid ritual name.");
        }
    }

    private int weightedLength(String value) {
        int length = 0;
        for (int offset = 0; offset < value.length();) {
            int codePoint = value.codePointAt(offset);
            length += codePoint <= 0x7F ? 1 : 2;
            offset += Character.charCount(codePoint);
        }
        return length;
    }

    private BigDecimal readCreationCost() {
        try {
            BigDecimal value = new BigDecimal(plugin.getIdeologyConfig()
                    .getString("rituals.creationCost", "2500.00"));
            value = value.stripTrailingZeros();
            if (value.signum() < 0 || value.scale() > MONEY_SCALE
                    || value.compareTo(WDEreligion.MAX_FIXED_TITHE) > 0) {
                throw new NumberFormatException("out of range");
            }
            return value.setScale(MONEY_SCALE, RoundingMode.UNNECESSARY);
        } catch (NumberFormatException ex) {
            throw new IllegalStateException("Invalid ritual creation cost.", ex);
        }
    }

    private void cancelSession(UUID sessionUuid, String reason) {
        ActiveRitual session = activeBySession.get(sessionUuid);
        if (session == null) return;
        Set<UUID> recipients = new LinkedHashSet<>();
        recipients.add(session.hostUuid());
        recipients.addAll(session.duelistUuids());
        for (UUID uuid : recipients) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline()) {
                player.sendMessage(plugin.formatLocaleMessage("ritual_cancelled",
                        session.definition().getRitualName(), reason));
            }
        }
        removeSession(sessionUuid);
    }

    private void removeSession(UUID sessionUuid) {
        ActiveRitual session = activeBySession.remove(sessionUuid);
        if (session == null) return;
        activeSessionByCoreParticipant.remove(session.hostUuid());
        for (UUID duelistUuid : session.duelistUuids()) {
            activeSessionByCoreParticipant.remove(duelistUuid);
        }
    }

    private DataStorageManager.EntityWrite write(String category, String key,
            org.bukkit.configuration.serialization.ConfigurationSerializable value) {
        return new DataStorageManager.EntityWrite(category, key, value);
    }
}
