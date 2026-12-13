package com.thatguycy.worlddynamicsengine.manager.ideology.religion;

import com.thatguycy.worlddynamicsengine.api.ideology.IdeologyDoctrineEffectRegistryEvent;
import com.thatguycy.worlddynamicsengine.api.ideology.IdeologyDoctrineRegistryEvent;
import com.thatguycy.worlddynamicsengine.api.ideology.IdeologyMemeRegistryEvent;
import com.thatguycy.worlddynamicsengine.manager.storage.DataStorageManager;
import com.thatguycy.worlddynamicsengine.model.IdeologyDoctrineAttitudeDefinition;
import com.thatguycy.worlddynamicsengine.model.IdeologyDoctrineAttitudeEffect;
import com.thatguycy.worlddynamicsengine.model.IdeologyDoctrineDefinition;
import com.thatguycy.worlddynamicsengine.model.IdeologyMemeDefinition;
import com.thatguycy.worlddynamicsengine.model.WDEresident;
import com.thatguycy.worlddynamicsengine.model.WDEreligion;
import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.palmergames.bukkit.towny.TownyAPI;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.concurrent.TimeUnit;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import com.thatguycy.worlddynamicsengine.ideology.doctrine.calculator.ProselytizingDoctrineCalculator;
import com.thatguycy.worlddynamicsengine.ideology.mood.DoctrineMoodEntry;
import com.thatguycy.worlddynamicsengine.ideology.core.DefaultMoodCultureProfile;
import com.thatguycy.worlddynamicsengine.ideology.core.DoctrineAttitudePolicy;

/**
 * 管理插件中的宗教（意识形态）数据及其治理、模因和戒律状态。
 *
 * <p>类结构按职责划分为：宗教数据的加载与持久化、信徒及领导权管理、治理与选举、
 * 模因和戒律注册及校验、心情文化数据查询，以及修改冷却和国库更新。</p>
 *
 * <p>{@code religions} 保存当前宗教数据；注册表保存可用的模因、戒律及其效果。
 * 对外公布的集合与映射均提供只读视图或副本，避免调用方直接修改管理器状态。</p>
 */
public class ReligionManager {
    /** 宗教数据在持久化存储中的分类名称。 */
    private static final String STORAGE_CATEGORY = "religions";
    /** 一天对应的毫秒数，用于计算实时冷却期限。 */
    private static final long DAY_MILLIS = TimeUnit.DAYS.toMillis(1);
    /** 传教戒律的规范化标识。 */
    private static final String PROSELYTIZING_DOCTRINE = "gardin233:wder/proselytizing";
    private static final Set<String> EXCOMMUNICATION_MOOD_MEMES =
            Set.of("collectivist", "loyalty", "proselytizer");
    /** 旧版模因标识到本地化名称的映射。 */
    private static final Map<String, String> LEGACY_MEME_NAMES = createLegacyMemeNames();

    /** 插件实例，用于读取配置、写入日志和访问各项服务。 */
    private final JavaPlugin plugin;
    /** 宗教数据的持久化服务。 */
    private final DataStorageManager dataStorageManager;
    /** 以小写宗教名称为键的当前宗教数据。 */
    private final Map<String, WDEreligion> religions;
    /** 按规范化标识索引的已注册模因。 */
    private final Map<String, IdeologyMemeDefinition> registeredMemes;
    /** 按规范化标识索引的已注册戒律。 */
    private final Map<String, IdeologyDoctrineDefinition> registeredDoctrines;
    /** 按戒律及态度组合索引的扩展效果。 */
    private final Map<String, List<IdeologyDoctrineAttitudeEffect>> doctrineEffectsByAttitude;
    /** 最近观察到的居民宗教，用于识别归属变更。 */
    private final Map<UUID, String> observedResidentReligions = new HashMap<>();
    /** 正在解散的宗教 UUID，防止重入处理。 */
    private final Set<UUID> dissolvingReligions = new LinkedHashSet<>();

    /**
     * 创建宗教管理器并加载注册定义及已保存的宗教。
     *
     * @param plugin 当前插件实例，必须是 {@link WorldDynamicsEngine}
     */
    public ReligionManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.dataStorageManager = ((WorldDynamicsEngine) plugin).getDataStorageManager();
        this.religions = new LinkedHashMap<>();
        this.registeredMemes = new LinkedHashMap<>();
        this.registeredDoctrines = new LinkedHashMap<>();
        this.doctrineEffectsByAttitude = new LinkedHashMap<>();
        reloadMemeRegistry();
        reloadDoctrineRegistry();
        loadReligions();
    }

    /** 从持久化存储加载宗教，并迁移旧版字段及校正戒律态度。 */
    public synchronized void loadReligions() {
        religions.clear();
        religions.putAll(dataStorageManager.loadStringKeyed(STORAGE_CATEGORY, WDEreligion.class));
        boolean migrated = false;
        for (WDEreligion religion : religions.values()) {
            migrated |= religion.migrateLegacyPercentageTithe();
            if (religion.needsGovernanceModeMigration()) {
                religion.setGovernanceMode(religion.getGovernanceMode());
                migrated = true;
            }
            migrated |= reconcileDoctrineAttitudes(religion);
        }
        if (migrated) {
            dataStorageManager.saveStringKeyed(STORAGE_CATEGORY, religions);
        }
        refreshResidentReligionSnapshot();
    }

    /** 保存全部宗教，并同步意识形态历史记录。 */
    public synchronized void saveReligions() {
        for (WDEreligion religion : religions.values()) {
            reconcileDoctrineAttitudes(religion);
        }
        dataStorageManager.saveStringKeyed(STORAGE_CATEGORY, religions);
        var history = ((WorldDynamicsEngine) plugin).getIdeologyHistoryManager();
        if (history != null) history.observeIdeologies(religions.values());
    }

    /**
     * 检查指定名称的宗教是否存在。
     *
     * @param religionName 宗教名称，忽略大小写；{@code null} 视为不存在
     * @return 存在时为 {@code true}
     */
    public boolean religionExists(String religionName) {
        return religionName != null && religions.containsKey(religionName.toLowerCase());
    }

    /**
     * 按名称获取宗教。
     *
     * @param religionName 宗教名称，忽略大小写
     * @return 对应宗教；名称为空或未找到时返回 {@code null}
     */
    public synchronized WDEreligion getReligion(String religionName) {
        if (religionName == null) {
            return null;
        }
        return religions.get(religionName.toLowerCase());
    }

    public synchronized WDEreligion getReligion(UUID ideologyUuid) {
        if (ideologyUuid == null) return null;
        return religions.values().stream()
                .filter(religion -> ideologyUuid.equals(religion.getIdeologyUuid()))
                .findFirst().orElse(null);
    }

    /**
     * 获取当前所有宗教的不可变快照。
     *
     * @return 宗教列表副本
     */
    public synchronized List<WDEreligion> getAllReligions() {
        return List.copyOf(religions.values());
    }

    /**
     * 添加宗教并应用配置中的初始什一税、治理模式和戒律态度。
     *
     * @param religion 待添加的宗教
     * @throws IllegalArgumentException 创建者已担任其他宗教或教会的领导者时抛出
     */
    public synchronized void addReligion(WDEreligion religion) {
        if (isReligionLeader(religion.getPontiffUuid())) {
            throw new IllegalArgumentException("An existing ideology leader cannot create another ideology.");
        }
        FileConfiguration config = ((WorldDynamicsEngine) plugin).getIdeologyConfig();
        try {
            religion.setTithePolicy(WDEreligion.TitheType.FIXED,
                    new BigDecimal(config.getString("economy.treasury.defaultTitheAmount", "0")));
        } catch (IllegalArgumentException ignored) {
            plugin.getLogger().warning("Invalid default ideology tithe policy; new ideology starts with zero tithe.");
        }
        try {
            WDEreligion.GovernanceMode initialMode = WDEreligion.GovernanceMode.valueOf(
                    config.getString("governance.defaultMode", "LIFETIME").toUpperCase(Locale.ROOT));
            if (initialMode == WDEreligion.GovernanceMode.SYNODAL) {
                throw new IllegalArgumentException("Synodal mode is not implemented yet.");
            }
            religion.setGovernanceMode(initialMode);
            if (initialMode == WDEreligion.GovernanceMode.CARDINAL) {
                religion.setNextElection(createGovernanceDeadline(
                        Math.max(1, governanceConfig().getInt("elections.intervalDays", 90))));
            }
        } catch (IllegalArgumentException ex) {
            religion.setGovernanceMode(WDEreligion.GovernanceMode.LIFETIME);
            plugin.getLogger().warning("Invalid or unavailable default ideology governance mode; using LIFETIME.");
        }
        initializeDoctrineAttitudes(religion);
        religions.put(religion.getReligionName().toLowerCase(), religion);
        saveReligions();
    }

    /**
     * 检查玩家是否担任非议会制宗教领袖或教会负责人。
     *
     * @param playerUuid 玩家 UUID
     * @return 玩家是宗教或教会领导者时为 {@code true}
     */
    public synchronized boolean isReligionLeader(UUID playerUuid) {
        if (playerUuid == null) return false;
        boolean ideologyLeader = religions.values().stream()
                .anyMatch(religion -> religion.getGovernanceMode() != WDEreligion.GovernanceMode.SYNODAL
                        && playerUuid.equals(religion.getPontiffUuid()));
        var churchManager = ((WorldDynamicsEngine) plugin).getIdeologyChurchManager();
        return ideologyLeader || (churchManager != null && churchManager.isChurchHead(playerUuid));
    }

    /**
     * 获取玩家领导的非议会制宗教。
     *
     * @param playerUuid 玩家 UUID
     * @return 玩家所领导的宗教；未担任领导者时返回 {@code null}
     */
    public synchronized WDEreligion getLedIdeology(UUID playerUuid) {
        if (playerUuid == null) return null;
        return religions.values().stream()
                .filter(religion -> religion.getGovernanceMode() != WDEreligion.GovernanceMode.SYNODAL
                        && playerUuid.equals(religion.getPontiffUuid()))
                .findFirst().orElse(null);
    }

    /**
     * 判断宗教领袖能否离开领导职位。
     *
     * @param leaderUuid 当前领袖 UUID
     * @return 没有其他合格信徒，或至少存在一名合格继任者时为 {@code true}
     */
    public synchronized boolean canLeaveLeadership(UUID leaderUuid) {
        WDEreligion religion = getLedIdeology(leaderUuid);
        if (religion == null) return true;
        List<WDEresident> otherFollowers = eligibleFollowers(religion).stream()
                .filter(follower -> !leaderUuid.equals(follower.getUserUUID()))
                .toList();
        return otherFollowers.isEmpty()
                || otherFollowers.stream().anyMatch(follower -> isEligibleCandidate(religion, follower.getUserUUID()));
    }

    /**
     * 将已持久化的宗教发布到当前内存索引。
     *
     * @param religion 已提交到存储的宗教；为空时不执行操作
     */
    public synchronized void publishPersistedReligion(WDEreligion religion) {
        if (religion == null) return;
        religions.put(religion.getReligionName().toLowerCase(Locale.ROOT), religion);
    }

    /**
     * 判断指定玩家能否成为宗教的新领袖。
     *
     * @param religionName 宗教名称
     * @param candidateUuid 候选信徒 UUID
     * @return 宗教存在、候选人符合资格且不是当前领袖时为 {@code true}
     */
    public synchronized boolean isEligibleNewLeader(String religionName, UUID candidateUuid) {
        WDEreligion religion = getReligion(religionName);
        return religion != null && isEligibleCandidate(religion, candidateUuid)
                && !candidateUuid.equals(religion.getPontiffUuid());
    }

    /**
     * 由当前领袖主动退位并将领导权交给指定继任者。
     *
     * @param religionName 宗教名称
     * @param actor 发起退位的当前领袖 UUID
     * @param successor 继任者 UUID
     * @param successorName 继任者显示名称
     * @throws IllegalArgumentException 宗教、发起者或继任者不符合要求时抛出
     */
    public synchronized void abdicateLeadership(String religionName, UUID actor,
            UUID successor, String successorName) {
        WDEreligion current = getReligion(religionName);
        if (current == null) throw new IllegalArgumentException("Ideology not found.");
        if (current.getGovernanceMode() == WDEreligion.GovernanceMode.SYNODAL) {
            throw new IllegalArgumentException("Synodal churches must use council proposals.");
        }
        if (actor == null || !actor.equals(current.getPontiffUuid())) {
            throw new IllegalArgumentException("Only the current ideology leader may abdicate.");
        }
        if (!isEligibleNewLeader(religionName, successor)) {
            throw new IllegalArgumentException("The successor is not an eligible follower.");
        }
        WDEreligion updated = copy(current);
        updated.transferLeadership(successor, successorName, "VOLUNTARY_ABDICATION",
                System.currentTimeMillis());
        persistGovernanceUpdate(updated);
    }

    /**
     * 将领导权恢复并移交给指定的合格信徒。
     *
     * @param religionName 宗教名称
     * @param successor 继任者 UUID
     * @param successorName 继任者显示名称
     * @throws IllegalArgumentException 宗教不存在、使用议会制或继任者不合格时抛出
     */
    public synchronized void restoreLeadership(String religionName, UUID successor, String successorName) {
        WDEreligion current = getReligion(religionName);
        if (current == null) throw new IllegalArgumentException("Ideology not found.");
        if (current.getGovernanceMode() == WDEreligion.GovernanceMode.SYNODAL) {
            throw new IllegalArgumentException("Synodal churches must use council proposals.");
        }
        if (!isEligibleNewLeader(religionName, successor)) {
            throw new IllegalArgumentException("The recovery leader is not an eligible follower.");
        }
        WDEreligion updated = copy(current);
        updated.transferLeadership(successor, successorName, "ADMIN_RECOVERY",
                System.currentTimeMillis());
        persistGovernanceUpdate(updated);
    }

    /**
     * 在没有合格信徒时解散宗教。
     *
     * @param religion 待解散的宗教
     * @throws IllegalStateException 宗教仍有合格信徒时抛出
     */
    public synchronized void removeReligion(WDEreligion religion) {
        if (religion == null || !eligibleFollowers(religion).isEmpty()) {
            throw new IllegalStateException("An ideology can only dissolve after its eligible followers reach zero.");
        }
        dissolveReligion(religion);
    }

    /**
     * 管理员强制解散宗教，不检查剩余信徒数量。
     *
     * @param religion 待解散的宗教；为空时不执行操作
     */
    public synchronized void forceRemoveReligion(WDEreligion religion) {
        if (religion == null) return;
        dissolveReligion(religion);
    }

    /**
     * 执行宗教解散及其关联城镇、国家和组织的清理。
     *
     * @param religion 待解散的宗教
     */
    private void dissolveReligion(WDEreligion religion) {
        String key = religion.getReligionName().toLowerCase(Locale.ROOT);
        UUID ideologyUuid = religion.getIdeologyUuid();
        if (religions.get(key) != religion || !dissolvingReligions.add(ideologyUuid)) return;
        try {
            WorldDynamicsEngine engine = (WorldDynamicsEngine) plugin;
            dataStorageManager.saveEntity("religion_archives", ideologyUuid.toString(), religion);
            if (engine.getIdeologyChurchManager() != null) {
                engine.getIdeologyChurchManager().closeIdeology(religion);
            }
            clearExcommunicationMoodEffects(religion);

            for (var town : engine.getTownManager().getAllTowns()) {
                if (religion.getReligionName().equalsIgnoreCase(town.getReligionName())) {
                    town.setReligionName("None");
                }
            }
            engine.getTownManager().saveTowns();

            for (var nation : engine.getNationManager().getAllNations()) {
                if (religion.getReligionName().equalsIgnoreCase(nation.getReligionName())) {
                    nation.setReligionName("None");
                }
            }
            engine.getNationManager().saveNations();

            for (var organization : engine.getOrgManager().getAllOrganizations()) {
                if (engine.getOrgManager().isIdeologicalAlliance(organization)
                        && religion.getReligionName().equalsIgnoreCase(
                        engine.getOrgManager().getIdeologicalAllianceIdeology(organization))) {
                    organization.setSetting("allianceIdeology", "None");
                }
            }
            engine.getOrgManager().saveOrganizations();

            religions.remove(key, religion);
            var goldenBulls = engine.getGoldenBullManager();
            if (goldenBulls != null) goldenBulls.refreshReligion(religion);
            saveReligions();
            refreshResidentReligionSnapshot();
        } finally {
            dissolvingReligions.remove(ideologyUuid);
        }
    }

    /** 重建居民 UUID 到宗教名称的快照。 */
    private void refreshResidentReligionSnapshot() {
        observedResidentReligions.clear();
        for (WDEresident resident : ((WorldDynamicsEngine) plugin).getResidentManager().getAllResidents()) {
            observedResidentReligions.put(resident.getUserUUID(), resident.getReligionName());
        }
    }

    /** 解散所有已无合格信徒的宗教。 */
    private synchronized void dissolveEmptyReligions() {
        for (WDEreligion religion : new ArrayList<>(religions.values())) {
            if (eligibleFollowers(religion).isEmpty()) removeReligion(religion);
        }
    }

    /**
     * 保存单个宗教并刷新相关派生状态。
     *
     * @param religion 待保存的宗教；为空时不执行操作
     */
    public synchronized void saveReligion(WDEreligion religion) {
        if (religion == null) {
            return;
        }
        reconcileCardinals(religion);
        reconcileDoctrineAttitudes(religion);
        religions.put(religion.getReligionName().toLowerCase(), religion);
        saveReligions();
        var shameManager = ((WorldDynamicsEngine) plugin).getNonhumanizationMoodManager();
        if (shameManager != null) shameManager.refreshReligion(religion);
        var goldenBulls = ((WorldDynamicsEngine) plugin).getGoldenBullManager();
        if (goldenBulls != null) goldenBulls.refreshReligion(religion);
    }

    /**
     * 修改宗教治理模式，并记录治理变更。
     *
     * @param religionName 宗教名称
     * @param actor 发起变更的当前领袖 UUID
     * @param requestedMode 目标治理模式
     * @throws IllegalArgumentException 宗教、发起者或目标模式不符合要求时抛出
     * @throws UnsupportedOperationException 请求尚未支持的议会制时抛出
     */
    public synchronized void changeGovernanceMode(String religionName, UUID actor,
            WDEreligion.GovernanceMode requestedMode) {
        WDEreligion current = getReligion(religionName);
        if (current == null) throw new IllegalArgumentException("Ideology not found.");
        if (actor == null || !actor.equals(current.getPontiffUuid())) {
            throw new IllegalArgumentException("Only the current ideology leader may reform governance.");
        }
        if (requestedMode == WDEreligion.GovernanceMode.SYNODAL) {
            throw new UnsupportedOperationException("Synodal governance is unavailable until church governance is implemented.");
        }
        if (current.getGovernanceMode() == requestedMode) {
            throw new IllegalArgumentException("The ideology already uses that governance mode.");
        }

        WDEreligion updated = copy(current);
        WDEreligion.GovernanceMode previousMode = updated.getGovernanceMode();
        updated.setGovernanceMode(requestedMode);
        updated.recordGovernanceChange(previousMode, requestedMode, System.currentTimeMillis());
        if (requestedMode == WDEreligion.GovernanceMode.CARDINAL) {
            updated.setNextElection(createGovernanceDeadline(governanceConfig().getInt("elections.intervalDays", 90)));
        } else {
            for (Map.Entry<String, String> cardinal : updated.getCardinals().entrySet()) {
                UUID uuid;
                try {
                    uuid = UUID.fromString(cardinal.getKey());
                } catch (IllegalArgumentException ignored) {
                    updated.removeCardinalRecord(cardinal.getKey());
                    continue;
                }
                updated.revokeCardinal(uuid);
                updated.recordCardinalChange(uuid, cardinal.getValue(), false, System.currentTimeMillis(),
                        "GOVERNANCE_MODE_CHANGED");
            }
            updated.closeElection();
            updated.setNextElection(Map.of());
        }
        persistGovernanceUpdate(updated);
    }

    /**
     * 任命或撤销宗教枢机，并按配置扣除治理费用。
     *
     * @param religionName 宗教名称
     * @param actor 执行操作的当前领袖 UUID
     * @param target 枢机候选人或现任枢机 UUID
     * @param targetName 目标玩家的显示名称
     * @param appoint 为 {@code true} 时任命，为 {@code false} 时撤销
     * @throws IllegalArgumentException 宗教治理模式、目标资格或席位数量不符合要求时抛出
     */
    public synchronized void changeCardinal(String religionName, UUID actor, UUID target,
            String targetName, boolean appoint) {
        WDEreligion current = getReligion(religionName);
        if (current == null) throw new IllegalArgumentException("Ideology not found.");
        if (actor == null || !actor.equals(current.getPontiffUuid())) {
            throw new IllegalArgumentException("Only the current ideology leader may appoint cardinals.");
        }
        if (current.getGovernanceMode() != WDEreligion.GovernanceMode.CARDINAL) {
            throw new IllegalArgumentException("Cardinals require CARDINAL governance.");
        }
        if (target == null || targetName == null || targetName.isBlank()) {
            throw new IllegalArgumentException("Invalid cardinal target.");
        }
        if ((appoint && current.isCardinal(target)) || (!appoint && !current.isCardinal(target))) {
            throw new IllegalArgumentException(appoint ? "Player is already a cardinal." : "Player is not a cardinal.");
        }
        if (appoint && !isEligibleFollower(current, target)) {
            throw new IllegalArgumentException("Cardinals must be current, non-excommunicated followers.");
        }
        if (appoint) {
            int limit = getCardinalSeatLimit(current);
            if (current.getCardinals().size() >= limit) {
                throw new IllegalArgumentException("The ideology has reached its configured cardinal seat limit.");
            }
        }

        String feePath = appoint ? "economy.governance.appointCardinalCost"
                : "economy.governance.revokeCardinalCost";
        BigDecimal fee = readGovernanceFee(feePath);
        WDEreligion updated = copy(current);
        if (fee.signum() > 0) {
            updated.debitGovernanceFee(fee);
        }
        if (appoint) updated.appointCardinal(target, targetName);
        else updated.revokeCardinal(target);
        updated.recordCardinalChange(target, targetName, appoint, System.currentTimeMillis());
        persistGovernanceUpdate(updated);
    }

    /**
     * 记录枢机选举投票。
     *
     * @param religionName 宗教名称
     * @param voter 投票枢机 UUID
     * @param candidate 候选人 UUID 字符串，或表示弃权的 {@code abstain}
     * @throws IllegalArgumentException 选举未开放、投票人或候选人不合格时抛出
     */
    public synchronized void castElectionVote(String religionName, UUID voter, String candidate) {
        WDEreligion current = getReligion(religionName);
        if (current == null) throw new IllegalArgumentException("Ideology not found.");
        if (current.getGovernanceMode() != WDEreligion.GovernanceMode.CARDINAL || !current.isElectionOpen()) {
            throw new IllegalArgumentException("There is no open cardinal election.");
        }
        if (!isEligibleFollower(current, voter) || !current.isCardinal(voter)) {
            throw new IllegalArgumentException("Only eligible cardinals may vote.");
        }
        String ballot;
        if ("abstain".equalsIgnoreCase(candidate)) {
            ballot = "ABSTAIN";
        } else {
            UUID candidateUuid;
            try {
                candidateUuid = UUID.fromString(candidate);
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException("Invalid election candidate.");
            }
            if (!isEligibleCandidate(current, candidateUuid)) {
                throw new IllegalArgumentException("Candidate is not eligible.");
            }
            ballot = candidateUuid.toString();
        }
        WDEreligion updated = copy(current);
        updated.castElectionBallot(voter, ballot);
        persistGovernanceUpdate(updated);
    }

    /**
     * 判断付款者是否因同镇枢机身份而免缴什一税。
     *
     * @param payerUuid 付款者 UUID
     * @param payerReligion 付款者所属宗教
     * @return 付款者所在城镇存在合格枢机时为 {@code true}
     */
    public synchronized boolean isCardinalTitheExempt(UUID payerUuid, WDEreligion payerReligion) {
        if (payerUuid == null || payerReligion == null
                || payerReligion.getGovernanceMode() != WDEreligion.GovernanceMode.CARDINAL
                || payerReligion.isPlayerExcommunicated(payerUuid)) {
            return false;
        }
        var townyResident = TownyAPI.getInstance().getResident(payerUuid);
        if (townyResident == null || !townyResident.hasTown() || townyResident.getTownOrNull() == null) {
            return false;
        }
        String townName = townyResident.getTownOrNull().getName();
        for (Map.Entry<String, String> cardinal : payerReligion.getCardinals().entrySet()) {
            UUID cardinalUuid;
            try {
                cardinalUuid = UUID.fromString(cardinal.getKey());
            } catch (IllegalArgumentException ignored) {
                continue;
            }
            if (payerReligion.isPlayerExcommunicated(cardinalUuid)) continue;
            if (!isEligibleFollower(payerReligion, cardinalUuid)) continue;
            var cardinalResident = TownyAPI.getInstance().getResident(cardinalUuid);
            if (cardinalResident != null && cardinalResident.hasTown()
                    && cardinalResident.getTownOrNull() != null
                    && cardinalResident.getTownOrNull().getName().equalsIgnoreCase(townName)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 处理居民宗教归属变化，包括领导权、枢机身份及历史记录更新。
     *
     * @param residentUuid 发生归属变化的居民 UUID
     */
    public synchronized void onResidentIdeologyChanged(UUID residentUuid) {
        if (residentUuid == null) return;
        WorldDynamicsEngine engine = (WorldDynamicsEngine) plugin;
        engine.refreshArmorDoctrineForPlayer(residentUuid);
        if (engine.getGoldenBullManager() != null) {
            engine.getGoldenBullManager().refreshResident(residentUuid);
        }
        if (engine.getNonhumanizationMoodManager() != null) {
            engine.getNonhumanizationMoodManager().refreshResident(residentUuid);
        }
        WDEresident resident = engine.getResidentManager().getResident(residentUuid);
        String currentIdeology = resident == null ? null : resident.getReligionName();
        WDEreligion selectedIdeology = getReligion(currentIdeology);
        if (resident != null && selectedIdeology != null
                && selectedIdeology.isPlayerExcommunicated(residentUuid)) {
            resident.setReligionName("None");
            resident.setReligionChosen(true);
            engine.getResidentManager().saveResident(resident);
            currentIdeology = "None";
            Player online = Bukkit.getPlayer(residentUuid);
            if (online != null) {
                online.sendMessage(engine.getLocaleMessage(engine.userLang,
                        "religion_target_excommunicated"));
            }
        }
        String previousIdeology = resident == null
                ? observedResidentReligions.remove(residentUuid)
                : observedResidentReligions.put(residentUuid, currentIdeology);
        var history = engine.getIdeologyHistoryManager();
        if (history != null) history.refreshAffiliations();
        if (previousIdeology != null && currentIdeology != null
                && !previousIdeology.equalsIgnoreCase(currentIdeology)) {
            WDEreligion previousReligion = getReligion(previousIdeology);
            if (previousReligion != null) {
                List<WDEresident> followers = eligibleFollowers(previousReligion);
                if (followers.isEmpty()) {
                    removeReligion(previousReligion);
                } else if (previousReligion.getPontiffUuid().equals(residentUuid)) {
                    List<WDEresident> successors = followers.stream()
                            .filter(follower -> isEligibleCandidate(previousReligion, follower.getUserUUID()))
                            .toList();
                    if (successors.isEmpty()) {
                        plugin.getLogger().warning("Could not transfer ideology leadership after leader "
                                + residentUuid + " left " + previousReligion.getReligionName()
                                + ": no eligible follower is available.");
                        return;
                    }
                    WDEresident successor = successors.get(ThreadLocalRandom.current().nextInt(successors.size()));
                    String successorName = successor.getUsername();
                    if (successorName == null || successorName.isBlank()) {
                        successorName = successor.getUserUUID().toString();
                    }
                    WDEreligion updated = copy(previousReligion);
                    updated.transferLeadership(successor.getUserUUID(), successorName,
                            "LEADER_LEFT_FAITH", System.currentTimeMillis());
                    persistGovernanceUpdate(updated);
                }
            }
        }
        for (WDEreligion religion : new ArrayList<>(religions.values())) {
            if (religion.isCardinal(residentUuid)
                    && (currentIdeology == null || !religion.getReligionName().equalsIgnoreCase(currentIdeology))) {
                WDEreligion updated = copy(religion);
                String name = updated.getCardinals().get(residentUuid.toString());
                updated.revokeCardinal(residentUuid);
                updated.recordCardinalChange(residentUuid, name, false, System.currentTimeMillis(),
                        "MEMBERSHIP_CHANGED");
                persistGovernanceUpdate(updated);
            }
        }
        if (resident != null) reconcileExcommunicationMoodForResident(resident);
    }

    /** Rebuilds persistent excommunication mood sources for all followers of an ideology. */
    public synchronized void reconcileExcommunicationMoodEffects(WDEreligion ideology) {
        if (ideology == null || ((WorldDynamicsEngine) plugin).getMoodManager() == null) return;
        for (WDEresident resident : ((WorldDynamicsEngine) plugin).getResidentManager().getAllResidents()) {
            reconcileExcommunicationMoodForResident(resident, ideology);
        }
    }

    /** Rebuilds all saved excommunication mood effects after mood services initialize. */
    public synchronized void reconcileAllExcommunicationMoodEffects() {
        if (((WorldDynamicsEngine) plugin).getMoodManager() == null) return;
        for (WDEreligion ideology : new ArrayList<>(religions.values())) {
            reconcileExcommunicationMoodEffects(ideology);
        }
    }

    private void reconcileExcommunicationMoodForResident(WDEresident resident) {
        for (WDEreligion ideology : new ArrayList<>(religions.values())) {
            reconcileExcommunicationMoodForResident(resident, ideology);
        }
    }

    private void reconcileExcommunicationMoodForResident(WDEresident resident, WDEreligion ideology) {
        WorldDynamicsEngine engine = (WorldDynamicsEngine) plugin;
        if (resident == null || engine.getMoodManager() == null) return;
        Set<String> affectedMemes = new LinkedHashSet<>();
        engine.getIdeologyConfig().getStringList("actions.excommunicate.affectedMemes").stream()
                .filter(value -> value != null && !value.isBlank())
                .map(value -> value.trim().toLowerCase(Locale.ROOT))
                .forEach(affectedMemes::add);
        if (affectedMemes.isEmpty()) affectedMemes.addAll(EXCOMMUNICATION_MOOD_MEMES);
        boolean relevantMeme = getConfiguredMemes(ideology.getMemes()).stream()
                .anyMatch(affectedMemes::contains);
        int configuredPenalty = engine.getIdeologyConfig().getInt(
                "actions.excommunicate.memberMoodPenalty", -8);
        int penalty = ideology.getReligionName().equalsIgnoreCase(resident.getReligionName())
                && !ideology.isPlayerExcommunicated(resident.getUserUUID())
                && relevantMeme && configuredPenalty != 0
                ? -(int) Math.max(1L, Math.min(100L, Math.abs((long) configuredPenalty))) : 0;
        for (String excommunicatedUuid : ideology.getExcommunicatedPlayers().keySet()) {
            String prefix = "excommunication|" + ideology.getIdeologyUuid()
                    + "|" + excommunicatedUuid + "|";
            engine.getMoodManager().replacePersistentMoodModifier(resident.getUserUUID(), prefix,
                    penalty == 0 ? null : prefix + "follower", penalty);
        }
    }

    private void clearExcommunicationMoodEffects(WDEreligion ideology) {
        WorldDynamicsEngine engine = (WorldDynamicsEngine) plugin;
        if (engine.getMoodManager() == null) return;
        for (WDEresident resident : engine.getResidentManager().getAllResidents()) {
            for (String excommunicatedUuid : ideology.getExcommunicatedPlayers().keySet()) {
                String prefix = "excommunication|" + ideology.getIdeologyUuid()
                        + "|" + excommunicatedUuid + "|";
                engine.getMoodManager().replacePersistentMoodModifier(
                        resident.getUserUUID(), prefix, null, 0);
            }
        }
    }

    /**
     * 按传教戒律配置，为该宗教现有信徒发放新成员加入的心情奖励。
     *
     * @param ideologyName 新成员加入的宗教名称
     */
    public void awardProselytizingMoodForJoin(String ideologyName) {
        WorldDynamicsEngine engine = (WorldDynamicsEngine) plugin;
        if (!engine.religionEnabled) return;
        var config = engine.getIdeologyConfig();
        if (config != null && !config.getBoolean("mood.doctrineActions.proselytizing.enabled", true)) return;
        WDEreligion religion = getReligion(ideologyName);
        if (religion == null) return;

        List<WDEresident> followers = eligibleFollowers(religion);
        String attitude = religion.getDoctrineAttitude(PROSELYTIZING_DOCTRINE);
        if (getDoctrine(PROSELYTIZING_DOCTRINE) == null || attitude == null || attitude.isBlank()) return;
        int weight = getDoctrineMoodWeight(PROSELYTIZING_DOCTRINE, attitude);
        int compliantChange = getDoctrineMoodChangePerWeight(
                PROSELYTIZING_DOCTRINE, attitude, true, null);
        int bonus = ProselytizingDoctrineCalculator.calculateJoinBonus(
                weight, compliantChange, followers.size());
        if (bonus <= 0) return;

        String source = new DoctrineMoodEntry(
                PROSELYTIZING_DOCTRINE, attitude, true, bonus).source();
        for (WDEresident follower : followers) {
            engine.getMoodManager().applyTemporaryMoodChange(
                    follower.getUserUUID(), source, bonus);
        }
    }

    /**
     * 根据合格信徒数量和配置计算枢机席位上限。
     *
     * @param religion 目标宗教
     * @return 可用枢机席位数；宗教为空时返回零
     */
    public int getCardinalSeatLimit(WDEreligion religion) {
        if (religion == null) return 0;
        int followers = eligibleFollowers(religion).size();
        return WDEreligion.cardinalSeatLimit(followers,
                Math.max(1, governanceConfig().getInt("cardinals.baseSeats", 2)),
                Math.max(1, governanceConfig().getInt("cardinals.followersPerAdditionalSeat", 25)),
                Math.max(1, governanceConfig().getInt("cardinals.maximumSeats", 9)));
    }

    /**
     * 检查宗教的模因修改冷却是否仍有效。
     *
     * @param religion 目标宗教
     * @return 冷却有效时为 {@code true}
     */
    public boolean isMemeModificationBlocked(WDEreligion religion) {
        return religion != null && isCooldownActive(religion.getMemeCooldown());
    }

    /**
     * 检查指定戒律的修改冷却是否仍有效。
     *
     * @param religion 目标宗教
     * @param doctrineId 戒律标识
     * @return 冷却有效时为 {@code true}
     */
    public boolean isDoctrineModificationBlocked(WDEreligion religion, String doctrineId) {
        return religion != null && doctrineId != null && isCooldownActive(religion.getDoctrineCooldown(doctrineId));
    }

    /**
     * 获取模因修改冷却的本地化说明。
     *
     * @param locale 消息语言
     * @param religion 目标宗教
     * @return 冷却说明；宗教为空或冷却已结束时返回空字符串
     */
    public String describeMemeModificationCooldown(String locale, WDEreligion religion) {
        return religion == null ? "" : describeCooldown(locale, religion.getMemeCooldown());
    }

    /**
     * 获取指定戒律修改冷却的本地化说明。
     *
     * @param locale 消息语言
     * @param religion 目标宗教
     * @param doctrineId 戒律标识
     * @return 冷却说明；参数无效或冷却已结束时返回空字符串
     */
    public String describeDoctrineModificationCooldown(String locale, WDEreligion religion, String doctrineId) {
        return religion == null || doctrineId == null ? "" : describeCooldown(locale, religion.getDoctrineCooldown(doctrineId));
    }

    /**
     * 为宗教记录一次模因修改及其冷却期限。
     *
     * @param religion 已修改模因的宗教
     */
    public void markMemeModified(WDEreligion religion) {
        if (religion != null) {
            religion.setMemeCooldown(createCooldownEntry("cooldowns.memes"));
        }
    }

    /**
     * 为宗教记录指定戒律的修改及其冷却期限。
     *
     * @param religion 已修改戒律的宗教
     * @param doctrineId 已修改戒律的标识
     */
    public void markDoctrineModified(WDEreligion religion, String doctrineId) {
        if (religion != null && doctrineId != null) {
            religion.setDoctrineCooldown(doctrineId, createCooldownEntry("cooldowns.doctrines"));
        }
    }

    /**
     * 向宗教国库入账，并在持久化成功后更新内存数据。
     *
     * @param name 宗教名称
     * @param amount 入账金额
     * @return 入账后的国库余额
     * @throws IllegalArgumentException 找不到指定宗教时抛出
     */
    public synchronized BigDecimal creditTreasury(String name, BigDecimal amount) {
        WDEreligion current = getReligion(name);
        if (current == null) throw new IllegalArgumentException("Ideology not found.");
        WDEreligion updated = WDEreligion.deserialize(current.serialize());
        updated.creditTreasury(amount);
        persistTreasuryUpdate(updated);
        return updated.getTreasuryBalance();
    }

    /**
     * 从教廷金库支付诏书费用并记录颁布状态。
     *
     * @param name 信仰名称
     * @param actor 当前领袖 UUID
     * @param bullId 诏书标识
     * @param fee 金库费用
     * @param cooldown 终身制冷却时钟状态
     * @param cardinalTerm 枢机制当前领袖任期标识
     * @param activateOnIssue 是否在颁布时立即激活效果
     */
    public synchronized void issueGoldenBull(String name, UUID actor, String bullId,
            BigDecimal fee, Map<String, Object> cooldown, String cardinalTerm, boolean activateOnIssue) {
        WDEreligion current = getReligion(name);
        if (current == null) throw new IllegalArgumentException("Ideology not found.");
        if (actor == null || !actor.equals(current.getPontiffUuid())) {
            throw new IllegalArgumentException("Only the current ideology leader may issue a golden bull.");
        }
        if (current.getGovernanceMode() == WDEreligion.GovernanceMode.SYNODAL) {
            throw new IllegalArgumentException("Synodal governance has no ideology leader treasury.");
        }
        if (bullId == null || bullId.isBlank()) {
            throw new IllegalArgumentException("The golden bull id is invalid.");
        }
        if (fee == null || fee.signum() < 0) {
            throw new IllegalArgumentException("Invalid golden bull fee.");
        }

        WDEreligion updated = copy(current);
        updated.debitGovernanceFee(fee);
        updated.issueGoldenBull(bullId);
        if (activateOnIssue) {
            updated.activateGoldenBull(bullId);
        }
        if (updated.getGovernanceMode() == WDEreligion.GovernanceMode.LIFETIME) {
            updated.setGoldenBullCooldown(cooldown);
        } else {
            updated.setLastCardinalBullTerm(cardinalTerm);
        }
        persistGovernanceUpdate(updated);
    }

    /**
     * 将已颁布的永久性诏书效果标记为已触发。
     *
     * @param name 信仰名称
     * @param bullId 诏书标识
     * @return 本次首次激活成功时为 {@code true}
     */
    public synchronized boolean activateGoldenBull(String name, String bullId) {
        WDEreligion current = getReligion(name);
        if (current == null || !current.hasGoldenBull(bullId)
                || current.isGoldenBullActivated(bullId)) {
            return false;
        }
        WDEreligion updated = copy(current);
        updated.activateGoldenBull(bullId);
        persistGovernanceUpdate(updated);
        return true;
    }

    /**
     * 由宗教领袖配置固定金额什一税。
     *
     * @param name 宗教名称
     * @param actor 发起操作的领袖 UUID
     * @param type 什一税类型
     * @param amount 什一税金额
     * @return 配置成功时为 {@code true}
     */
    public synchronized boolean configureTithe(String name, UUID actor, WDEreligion.TitheType type, BigDecimal amount) {
        WDEreligion current = getReligion(name);
        if (current == null || current.getGovernanceMode() == WDEreligion.GovernanceMode.SYNODAL
                || actor == null || !actor.equals(current.getPontiffUuid())) return false;
        WDEreligion updated = WDEreligion.deserialize(current.serialize());
        updated.setTithePolicy(type, amount);
        persistTreasuryUpdate(updated);
        return true;
    }

    /**
     * 在数据库提交成功后发布国库变更，避免存储失败污染内存状态。
     *
     * @param updated 更新后的宗教数据
     */
    private void persistTreasuryUpdate(WDEreligion updated) {
        // 仅在数据库提交成功后发布；入账失败不得改变当前内存余额。
        String key = updated.getReligionName().toLowerCase();
        dataStorageManager.saveEntity(STORAGE_CATEGORY, key, updated);
        religions.put(key, updated);
        var history = ((WorldDynamicsEngine) plugin).getIdeologyHistoryManager();
        if (history != null) history.observeIdeology(updated);
        var goldenBulls = ((WorldDynamicsEngine) plugin).getGoldenBullManager();
        if (goldenBulls != null) goldenBulls.refreshReligion(updated);
    }

    /**
     * 根据配置创建模因或戒律修改冷却记录。
     *
     * @param path 冷却配置路径
     * @return 可持久化的冷却记录；冷却天数为零时返回空映射
     */
    private Map<String, Object> createCooldownEntry(String path) {
        FileConfiguration config = ((WorldDynamicsEngine) plugin).getIdeologyConfig();
        long days = Math.max(0L, config.getLong(path + ".days", 0L));
        if (days <= 0L) {
            return Collections.emptyMap();
        }

        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("endAt", Math.addExact(System.currentTimeMillis(), Math.multiplyExact(days, DAY_MILLIS)));

        String mode = config.getString("cooldowns.mode", "REAL_TIME");
        if (!"REALISTIC_SEASONS".equalsIgnoreCase(mode)) {
            entry.put("clock", "REAL_TIME");
            return entry;
        }

        WorldDynamicsEngine engine = (WorldDynamicsEngine) plugin;
        String world = config.getString("cooldowns.world", "world");
        var date = engine.getWarTruceClock() == null ? null : engine.getWarTruceClock().currentDate(world);
        if (date == null) {
            entry.put("clock", "REAL_TIME");
            return entry;
        }

        entry.put("clock", "REALISTIC_SEASONS");
        entry.put("world", world);
        entry.put("calendarSignature", date.calendarSignature());
        entry.put("endDay", Math.addExact(date.dayNumber(), days));
        return entry;
    }

    /**
     * 判断冷却记录是否仍处于有效期内。
     *
     * @param entry 冷却记录
     * @return 冷却仍有效时为 {@code true}
     */
    private boolean isCooldownActive(Map<String, Object> entry) {
        if (entry == null || entry.isEmpty()) {
            return false;
        }
        WorldDynamicsEngine engine = (WorldDynamicsEngine) plugin;
        return engine.getWarTruceClock() != null
                ? engine.getWarTruceClock().isActive(entry)
                : entry.get("endAt") instanceof Number endAt && endAt.longValue() > System.currentTimeMillis();
    }

    /**
     * 按语言生成冷却剩余时间说明。
     *
     * @param locale 消息语言
     * @param entry 冷却记录
     * @return 本地化冷却说明；记录为空或已过期时返回空字符串
     */
    private String describeCooldown(String locale, Map<String, Object> entry) {
        if (!isCooldownActive(entry)) {
            return "";
        }

        WorldDynamicsEngine engine = (WorldDynamicsEngine) plugin;
        if ("REALISTIC_SEASONS".equals(entry.get("clock")) && engine.getWarTruceClock() != null) {
            String world = String.valueOf(entry.getOrDefault("world", ""));
            var date = engine.getWarTruceClock().currentDate(world);
            if (date != null && date.calendarSignature().equals(entry.get("calendarSignature"))
                    && entry.get("endDay") instanceof Number endDay) {
                long remainingDays = Math.max(1L, endDay.longValue() - date.dayNumber());
                return engine.formatLocaleMessage(locale, "religion_modification_cooldown_realisticseasons", remainingDays);
            }
        }

        long endAt = entry.get("endAt") instanceof Number number ? number.longValue() : System.currentTimeMillis();
        long remainingDays = Math.max(1L, (long) Math.ceil(Math.max(0L, endAt - System.currentTimeMillis()) / (double) DAY_MILLIS));
        return engine.formatLocaleMessage(locale, "religion_modification_cooldown_real", remainingDays);
    }

    /**
     * 获取按名称排序的宗教名称列表。
     *
     * @return 宗教名称列表
     */
    public List<String> getAllReligionNames() {
        List<String> names = new ArrayList<>();
        for (WDEreligion religion : religions.values()) {
            names.add(religion.getReligionName());
        }
        names.sort(String.CASE_INSENSITIVE_ORDER);
        return names;
    }

    /**
     * 获取所有已注册模因的标题。
     *
     * @return 模因标题列表
     */
    public List<String> getValidMemes() {
        List<String> names = new ArrayList<>();
        for (IdeologyMemeDefinition meme : registeredMemes.values()) {
            names.add(meme.getTitle());
        }
        return names;
    }

    /** 重新读取模因定义，并允许扩展通过注册事件调整注册表。 */
    public void reloadMemeRegistry() {
        registeredMemes.clear();
        new IdeologyRegistryParser(plugin.getLogger()::warning, this::normalizeMeme)
                .loadMemes(((WorldDynamicsEngine) plugin).getIdeologyConfig(), registeredMemes);

        IdeologyMemeRegistryEvent event = new IdeologyMemeRegistryEvent((WorldDynamicsEngine) plugin, registeredMemes);
        Bukkit.getPluginManager().callEvent(event);

        registeredMemes.clear();
        for (IdeologyMemeDefinition meme : event.getRegisteredMemes()) {
            registeredMemes.put(meme.getId(), meme);
        }
    }

    /** 重新读取戒律定义及效果，并校正宗教态度和相关心情状态。 */
    public void reloadDoctrineRegistry() {
        registeredDoctrines.clear();
        doctrineEffectsByAttitude.clear();
        new IdeologyRegistryParser(plugin.getLogger()::warning, this::normalizeMeme)
                .loadDoctrines(((WorldDynamicsEngine) plugin).getIdeologyConfig(), registeredDoctrines);

        IdeologyDoctrineRegistryEvent doctrineEvent = new IdeologyDoctrineRegistryEvent((WorldDynamicsEngine) plugin, registeredDoctrines);
        Bukkit.getPluginManager().callEvent(doctrineEvent);

        registeredDoctrines.clear();
        for (IdeologyDoctrineDefinition doctrine : doctrineEvent.getRegisteredDoctrines()) {
            registeredDoctrines.put(doctrine.getId(), doctrine);
        }

        IdeologyDoctrineEffectRegistryEvent effectEvent = new IdeologyDoctrineEffectRegistryEvent((WorldDynamicsEngine) plugin);
        Bukkit.getPluginManager().callEvent(effectEvent);
        for (IdeologyDoctrineAttitudeEffect effect : effectEvent.getRegisteredEffects()) {
            registerDoctrineEffect(effect);
        }

        for (WDEreligion religion : religions.values()) {
            reconcileDoctrineAttitudes(religion);
        }
        var shameManager = ((WorldDynamicsEngine) plugin).getNonhumanizationMoodManager();
        if (shameManager != null) shameManager.refreshAllResidents();
    }

    /**
     * 获取已注册模因的只读集合。
     *
     * @return 模因定义集合
     */
    public Collection<IdeologyMemeDefinition> getRegisteredMemes() {
        return Collections.unmodifiableCollection(registeredMemes.values());
    }

    /**
     * 获取已注册戒律的只读集合。
     *
     * @return 戒律定义集合
     */
    public Collection<IdeologyDoctrineDefinition> getRegisteredDoctrines() {
        return Collections.unmodifiableCollection(registeredDoctrines.values());
    }

    /**
     * 获取仍存在于注册表中的已保存戒律态度。
     *
     * @param religion 目标宗教
     * @return 戒律标识到有效态度标识的只读映射
     */
    public Map<String, String> getConfiguredDoctrineAttitudes(WDEreligion religion) {
        if (religion == null || religion.getDoctrineAttitudes().isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, String> configured = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : religion.getDoctrineAttitudes().entrySet()) {
            IdeologyDoctrineDefinition doctrine = getDoctrine(entry.getKey());
            String attitudeId = doctrine == null ? null : normalizeAttitudeId(doctrine.getId(), entry.getValue());
            if (attitudeId != null && doctrine.getAttitude(attitudeId) != null) {
                configured.put(doctrine.getId(), attitudeId);
            }
        }
        return Collections.unmodifiableMap(configured);
    }

    /**
     * 获取用于心情计算的戒律态度；无宗教时返回虚拟默认文化的态度。
     *
     * @param resident 居民资料
     * @return 戒律标识到态度标识的映射
     */
    public Map<String, String> getMoodDoctrineAttitudes(WDEresident resident) {
        if (resident == null) return Collections.emptyMap();
        WDEreligion religion = getReligion(resident.getReligionName());
        if (religion != null) return getConfiguredDoctrineAttitudes(religion);
        FileConfiguration config = ((WorldDynamicsEngine) plugin).getIdeologyConfig();
        return DefaultMoodCultureProfile.doctrineAttitudes(config, registeredDoctrines.values());
    }

    /**
     * 检查居民是否拥有真实宗教或已启用的默认心情文化。
     *
     * @param resident 居民资料
     * @return 存在可用于心情评估的文化时为 {@code true}
     */
    public boolean hasMoodCulture(WDEresident resident) {
        return resident != null && (getReligion(resident.getReligionName()) != null
                || DefaultMoodCultureProfile.isEnabled(
                        ((WorldDynamicsEngine) plugin).getIdeologyConfig()));
    }

    /**
     * 获取居民真实宗教中的有效模因。
     *
     * <p>仅包含戒律态度的默认文化不会提供模因。</p>
     *
     * @param resident 居民资料
     * @return 有效模因标识列表
     */
    public List<String> getMoodMemes(WDEresident resident) {
        if (resident == null) return List.of();
        WDEreligion religion = getReligion(resident.getReligionName());
        if (religion != null) return getConfiguredMemes(religion.getMemes());
        return List.of();
    }

    /**
     * 获取居民在指定戒律下的当前态度。
     *
     * @param resident 居民资料
     * @param doctrineId 戒律标识
     * @return 态度标识；居民、戒律或态度不存在时返回 {@code null}
     */
    public String getMoodDoctrineAttitude(WDEresident resident, String doctrineId) {
        if (doctrineId == null) return null;
        return getMoodDoctrineAttitudes(resident).get(IdeologyDoctrineDefinition.normalizeId(doctrineId));
    }

    /**
     * 过滤当前未注册的已保存模因，但不删除其持久化标识。
     *
     * @param memeIds 已保存的模因标识集合
     * @return 去重并规范化后的有效模因标识列表
     */
    public List<String> getConfiguredMemes(Collection<String> memeIds) {
        if (memeIds == null || memeIds.isEmpty()) {
            return Collections.emptyList();
        }
        LinkedHashSet<String> configured = new LinkedHashSet<>();
        for (String memeId : memeIds) {
            String normalized = normalizeMeme(memeId);
            if (normalized != null) {
                configured.add(normalized);
            }
        }
        return List.copyOf(configured);
    }

    /**
     * 检查名称或标识能否解析为已注册模因。
     *
     * @param memeName 模因名称、标题或标识
     * @return 能解析为有效模因时为 {@code true}
     */
    public boolean isValidMeme(String memeName) {
        return normalizeMeme(memeName) != null;
    }

    /**
     * 将模因名称、旧名称或标识转换为注册表中的规范标识。
     *
     * @param memeName 待解析的名称或标识
     * @return 规范模因标识；未找到时返回 {@code null}
     */
    public String normalizeMeme(String memeName) {
        if (memeName == null) {
            return null;
        }

        String trimmed = memeName.trim();
        for (IdeologyMemeDefinition meme : registeredMemes.values()) {
            if (meme.getId().equalsIgnoreCase(trimmed)) {
                return meme.getId();
            }

            String legacyName = LEGACY_MEME_NAMES.get(meme.getId());
            if (legacyName != null && legacyName.equalsIgnoreCase(trimmed)) {
                return meme.getId();
            }

            if (meme.getTitle().equalsIgnoreCase(trimmed)) {
                return meme.getId();
            }
        }
        return null;
    }

    /**
     * 获取模因的显示名称。
     *
     * @param memeName 模因名称或标识
     * @return 注册定义中的显示标题，无法解析时返回原输入或空字符串
     */
    public String getMemeDisplayName(String memeName) {
        String normalizedMeme = normalizeMeme(memeName);
        if (normalizedMeme == null) {
            return memeName == null ? "" : memeName;
        }

        IdeologyMemeDefinition definition = registeredMemes.get(normalizedMeme);
        if (definition != null && !definition.getTitle().isBlank()) {
            return definition.getDisplayTitle();
        }
        return LEGACY_MEME_NAMES.getOrDefault(normalizedMeme, normalizedMeme);
    }

    /**
     * 获取模因描述。
     *
     * @param memeName 模因名称或标识
     * @return 模因描述；无法解析时返回空字符串
     */
    public String getMemeDescription(String memeName) {
        String normalizedMeme = normalizeMeme(memeName);
        if (normalizedMeme == null) {
            return "";
        }

        IdeologyMemeDefinition definition = registeredMemes.get(normalizedMeme);
        return definition == null ? "" : definition.getDescription();
    }

    /**
     * 判断两个不同模因是否互斥。
     *
     * @param firstMemeName 第一个模因名称或标识
     * @param secondMemeName 第二个模因名称或标识
     * @return 两个有效模因互相声明排斥时为 {@code true}
     */
    public boolean areMemesMutuallyExclusive(String firstMemeName, String secondMemeName) {
        String firstMemeId = normalizeMeme(firstMemeName);
        String secondMemeId = normalizeMeme(secondMemeName);
        if (firstMemeId == null || secondMemeId == null || firstMemeId.equals(secondMemeId)) {
            return false;
        }

        IdeologyMemeDefinition firstMeme = registeredMemes.get(firstMemeId);
        IdeologyMemeDefinition secondMeme = registeredMemes.get(secondMemeId);
        return (firstMeme != null && firstMeme.isExclusiveWith(secondMemeId))
                || (secondMeme != null && secondMeme.isExclusiveWith(firstMemeId));
    }

    /**
     * 查找与待选模因互斥的已选模因。
     *
     * @param memeName 待选模因名称或标识
     * @param selectedMemes 当前已选模因
     * @return 首个冲突模因的规范标识；没有冲突时返回 {@code null}
     */
    public String findExclusiveMemeConflict(String memeName, Collection<String> selectedMemes) {
        String normalizedMemeId = normalizeMeme(memeName);
        if (normalizedMemeId == null || selectedMemes == null) {
            return null;
        }

        for (String selectedMeme : selectedMemes) {
            String normalizedSelectedMemeId = normalizeMeme(selectedMeme);
            if (normalizedSelectedMemeId == null || normalizedSelectedMemeId.equals(normalizedMemeId)) {
                continue;
            }
            if (areMemesMutuallyExclusive(normalizedMemeId, normalizedSelectedMemeId)) {
                return normalizedSelectedMemeId;
            }
        }
        return null;
    }

    /**
     * 按标识获取戒律定义。
     *
     * @param doctrineId 戒律标识
     * @return 戒律定义；未注册时返回 {@code null}
     */
    public IdeologyDoctrineDefinition getDoctrine(String doctrineId) {
        if (doctrineId == null) {
            return null;
        }
        return registeredDoctrines.get(IdeologyDoctrineDefinition.normalizeId(doctrineId));
    }

    /**
     * 按标识获取模因定义。
     *
     * @param memeId 模因标识
     * @return 模因定义；未注册时返回 {@code null}
     */
    public IdeologyMemeDefinition getMeme(String memeId) {
        if (memeId == null) {
            return null;
        }
        return registeredMemes.get(IdeologyMemeDefinition.normalizeId(memeId));
    }

    /**
     * 获取戒律的显示名称。
     *
     * @param doctrineId 戒律标识
     * @return 戒律显示标题；未注册时返回输入标识或空字符串
     */
    public String getDoctrineDisplayName(String doctrineId) {
        IdeologyDoctrineDefinition doctrine = getDoctrine(doctrineId);
        return doctrine == null ? (doctrineId == null ? "" : doctrineId) : doctrine.getDisplayTitle();
    }

    /**
     * 获取戒律的背景描述。
     *
     * @param doctrineId 戒律标识
     * @return 戒律描述；未注册时返回空字符串
     */
    public String getDoctrineLore(String doctrineId) {
        IdeologyDoctrineDefinition doctrine = getDoctrine(doctrineId);
        return doctrine == null ? "" : doctrine.getLore();
    }

    /**
     * 获取戒律态度的显示名称。
     *
     * @param doctrineId 戒律标识
     * @param attitudeId 态度标识
     * @return 态度显示标题；定义不存在时返回输入标识或空字符串
     */
    public String getDoctrineAttitudeDisplayName(String doctrineId, String attitudeId) {
        IdeologyDoctrineAttitudeDefinition attitude = getDoctrineAttitudeDefinition(doctrineId, attitudeId);
        return attitude == null ? (attitudeId == null ? "" : attitudeId) : attitude.getDisplayTitle();
    }

    /**
     * 获取戒律态度的背景描述。
     *
     * @param doctrineId 戒律标识
     * @param attitudeId 态度标识
     * @return 态度描述；定义不存在时返回空字符串
     */
    public String getDoctrineAttitudeLore(String doctrineId, String attitudeId) {
        IdeologyDoctrineAttitudeDefinition attitude = getDoctrineAttitudeDefinition(doctrineId, attitudeId);
        return attitude == null ? "" : attitude.getLore();
    }

    /**
     * 获取指定戒律的规范化态度定义。
     *
     * @param doctrineId 戒律标识
     * @param attitudeId 态度标识
     * @return 态度定义；戒律或态度未注册时返回 {@code null}
     */
    public IdeologyDoctrineAttitudeDefinition getDoctrineAttitudeDefinition(String doctrineId, String attitudeId) {
        IdeologyDoctrineDefinition doctrine = getDoctrine(doctrineId);
        if (doctrine == null || attitudeId == null) {
            return null;
        }
        String normalizedAttitudeId = normalizeAttitudeId(doctrine.getId(), attitudeId);
        return normalizedAttitudeId == null ? null : doctrine.getAttitude(normalizedAttitudeId);
    }

    /**
     * 获取指定戒律态度的心情权重。
     *
     * @param doctrineId 戒律标识
     * @param attitudeId 态度标识
     * @return 已配置权重；态度不存在时返回默认值一
     */
    public int getDoctrineMoodWeight(String doctrineId, String attitudeId) {
        IdeologyDoctrineAttitudeDefinition attitude = getDoctrineAttitudeDefinition(doctrineId, attitudeId);
        return attitude == null ? 1 : attitude.getMoodWeight();
    }

    /**
     * 获取每单位权重对应的心情变化值。
     *
     * @param doctrineId 戒律标识
     * @param attitudeId 态度标识
     * @param compliant 是否为遵守戒律的行为
     * @param instantAction 即时行为配置标识；为空时使用通用配置
     * @return 每单位权重的非负心情变化值
     */
    public int getDoctrineMoodChangePerWeight(String doctrineId, String attitudeId, boolean compliant,
                                              String instantAction) {
        IdeologyDoctrineAttitudeDefinition attitude = getDoctrineAttitudeDefinition(doctrineId, attitudeId);
        int attitudeOverride = attitude == null ? -1
                : compliant ? attitude.getCompliantMoodChange() : attitude.getViolationMoodChange();
        if (attitudeOverride >= 0) return attitudeOverride;

        String changeType = compliant ? "compliant" : "violation";
        var config = ((WorldDynamicsEngine) plugin).getIdeologyConfig();
        if (config == null) return 1;
        String sharedPath = "mood.changes." + changeType;
        int sharedDefault = Math.max(0, config.getInt(sharedPath, 1));
        if (instantAction == null) return sharedDefault;
        return Math.max(0, config.getInt("mood.instantActions." + instantAction + "." + changeType, sharedDefault));
    }

    /**
     * 初始化或校正宗教的戒律态度。
     *
     * @param religion 目标宗教
     * @return 宗教数据发生变更时为 {@code true}
     */
    public boolean initializeDoctrineAttitudes(WDEreligion religion) {
        return reconcileDoctrineAttitudes(religion);
    }

    /**
     * 将单个戒律态度从旧命名空间迁移到当前命名空间。
     *
     * @param religion 目标宗教
     * @param oldDoctrineId 旧戒律标识
     * @param currentDoctrineId 当前戒律标识
     * @return 宗教数据发生迁移时为 {@code true}
     */
    static boolean migrateDoctrineAttitudeNamespace(WDEreligion religion,
                                                    String oldDoctrineId,
                                                    String currentDoctrineId) {
        if (religion == null || oldDoctrineId == null || currentDoctrineId == null) return false;
        String oldAttitudeId = religion.getDoctrineAttitude(oldDoctrineId);
        if (oldAttitudeId == null) return false;
        if (religion.getDoctrineAttitude(currentDoctrineId) == null) {
            String oldAttitudePrefix = oldDoctrineId + "/";
            String migratedAttitudeId = oldAttitudeId.startsWith(oldAttitudePrefix)
                    ? currentDoctrineId + oldAttitudeId.substring(oldDoctrineId.length())
                    : currentDoctrineId + "/" + oldAttitudeId;
            religion.setDoctrineAttitude(currentDoctrineId, migratedAttitudeId);
        }
        religion.removeDoctrineAttitude(oldDoctrineId);
        return true;
    }

    /**
     * 迁移旧戒律标识，并确保宗教为每项已注册戒律保存可用态度。
     *
     * @param religion 目标宗教
     * @return 宗教数据发生变更时为 {@code true}
     */
    public boolean reconcileDoctrineAttitudes(WDEreligion religion) {
        if (religion == null) {
            return false;
        }

        boolean changed = false;
        for (IdeologyDoctrineDefinition doctrine : registeredDoctrines.values()) {
            String doctrineId = doctrine.getId();
            String newNamespace = "gardin233:wder/";
            if (!doctrineId.startsWith(newNamespace)) continue;

            String doctrinePath = doctrineId.substring(newNamespace.length());
            for (String oldNamespace : List.of("namespace:wder/", "namespace:wde/")) {
                String oldDoctrineId = oldNamespace + doctrinePath;
                changed |= migrateDoctrineAttitudeNamespace(religion, oldDoctrineId, doctrineId);
            }
        }

        for (IdeologyDoctrineDefinition doctrine : registeredDoctrines.values()) {
            String currentAttitudeId = religion.getDoctrineAttitude(doctrine.getId());
            if (currentAttitudeId == null || doctrine.getAttitude(currentAttitudeId) == null || !canUseDoctrineAttitude(religion, doctrine.getId(), currentAttitudeId)) {
                String resolvedAttitudeId = resolveDoctrineDefaultAttitude(religion, doctrine);
                if (!resolvedAttitudeId.equals(currentAttitudeId)) {
                    religion.setDoctrineAttitude(doctrine.getId(), resolvedAttitudeId);
                    changed = true;
                }
            }
        }
        return changed;
    }

    /**
     * 检查指定宗教是否可使用指定戒律态度。
     *
     * @param religion 目标宗教；为空时按定义本身校验
     * @param doctrineId 戒律标识
     * @param attitudeId 态度标识
     * @return 该态度符合模因限制时为 {@code true}
     */
    public boolean canUseDoctrineAttitude(WDEreligion religion, String doctrineId, String attitudeId) {
        return DoctrineAttitudePolicy.canUse(getDoctrine(doctrineId), attitudeId,
                religion == null ? null : getConfiguredMemes(religion.getMemes()));
    }

    /**
     * 检查给定模因组合能否使用非人化戒律态度。
     *
     * @param doctrineId 戒律标识
     * @param attitudeId 态度标识
     * @param configuredMemes 已配置模因标识
     * @return 该态度可用时为 {@code true}
     */
    public static boolean canUseNonhumanizationAttitude(
            String doctrineId, String attitudeId, Collection<String> configuredMemes) {
        return DoctrineAttitudePolicy.canUseNonhumanizationAttitude(doctrineId, attitudeId, configuredMemes);
    }

    /**
     * 设置宗教的戒律态度；请求值不可用时回退到默认态度。
     *
     * @param religion 目标宗教
     * @param doctrineId 戒律标识
     * @param requestedAttitudeId 请求设置的态度标识
     * @return 实际设置的规范态度标识；参数无效时返回 {@code null}
     */
    public String setDoctrineAttitude(WDEreligion religion, String doctrineId, String requestedAttitudeId) {
        if (religion == null) {
            return null;
        }

        IdeologyDoctrineDefinition doctrine = getDoctrine(doctrineId);
        if (doctrine == null) {
            return null;
        }

        String normalizedAttitudeId = normalizeAttitudeId(doctrine.getId(), requestedAttitudeId);
        if (normalizedAttitudeId == null || doctrine.getAttitude(normalizedAttitudeId) == null || !canUseDoctrineAttitude(religion, doctrine.getId(), normalizedAttitudeId)) {
            normalizedAttitudeId = resolveDoctrineDefaultAttitude(religion, doctrine);
        }

        religion.setDoctrineAttitude(doctrine.getId(), normalizedAttitudeId);
        ((WorldDynamicsEngine) plugin).refreshArmorDoctrineForReligion(religion.getReligionName());
        return normalizedAttitudeId;
    }

    /**
     * 根据宗教模因限制解析戒律默认态度。
     *
     * @param religion 目标宗教；为空时仅按戒律定义解析
     * @param doctrine 戒律定义
     * @return 可用的默认态度标识
     */
    public String resolveDoctrineDefaultAttitude(WDEreligion religion, IdeologyDoctrineDefinition doctrine) {
        return DoctrineAttitudePolicy.resolveDefault(doctrine,
                religion == null ? null : getConfiguredMemes(religion.getMemes()));
    }

    /**
     * 获取指定戒律态度注册的只读效果列表。
     *
     * @param doctrineId 戒律标识
     * @param attitudeId 态度标识
     * @return 对应效果列表；未注册时返回空列表
     */
    public List<IdeologyDoctrineAttitudeEffect> getDoctrineEffects(String doctrineId, String attitudeId) {
        IdeologyDoctrineDefinition doctrine = getDoctrine(doctrineId);
        String normalizedDoctrineId = doctrine == null ? null : doctrine.getId();
        String normalizedAttitudeId = doctrine == null ? null : normalizeAttitudeId(doctrine.getId(), attitudeId);
        List<IdeologyDoctrineAttitudeEffect> effects = normalizedDoctrineId == null || normalizedAttitudeId == null
                ? null
                : doctrineEffectsByAttitude.get(buildDoctrineAttitudeKey(normalizedDoctrineId, normalizedAttitudeId));
        return effects == null ? Collections.emptyList() : Collections.unmodifiableList(effects);
    }

    /**
     * 获取宗教当前所有有效戒律态度的效果。
     *
     * @param religion 目标宗教
     * @return 当前生效的戒律效果列表
     */
    public List<IdeologyDoctrineAttitudeEffect> getActiveDoctrineEffects(WDEreligion religion) {
        if (religion == null) {
            return Collections.emptyList();
        }

        List<IdeologyDoctrineAttitudeEffect> effects = new ArrayList<>();
        for (Map.Entry<String, String> entry : getConfiguredDoctrineAttitudes(religion).entrySet()) {
            effects.addAll(getDoctrineEffects(entry.getKey(), entry.getValue()));
        }
        return effects;
    }

    /** 启用宗教定时保存、治理轮询及空宗教清理任务。 */
    public void enableAutoSave() {
        new BukkitRunnable() {
            @Override
            public void run() {
                saveReligions();
            }
        }.runTaskTimer(plugin, 0L, 20L * 60 * 5);
        new BukkitRunnable() {
            @Override
            public void run() {
                tickGovernance();
            }
        }.runTaskTimer(plugin, 20L * 60, 20L * 60);
        Bukkit.getScheduler().runTask(plugin, this::dissolveEmptyReligions);
    }

    /** 推进宗教治理状态、选举期限及枢机资格校验。 */
    private synchronized void tickGovernance() {
        long now = System.currentTimeMillis();
        for (WDEreligion religion : new ArrayList<>(religions.values())) {
            if (eligibleFollowers(religion).isEmpty()) {
                removeReligion(religion);
                continue;
            }
            WDEreligion updated = copy(religion);
            boolean changed = reconcileCardinals(updated);
            if (updated.getGovernanceMode() != WDEreligion.GovernanceMode.CARDINAL) {
                if (changed) persistGovernanceUpdate(updated);
                continue;
            }

            if (updated.isElectionOpen()) {
                if (!isDeadlineActive(updated.getElectionDeadline())) {
                    resolveElection(updated, now);
                    persistGovernanceUpdate(updated);
                } else if (changed) {
                    persistGovernanceUpdate(updated);
                }
                continue;
            }

            Map<String, Object> nextElection = updated.getNextElection();
            if (nextElection.isEmpty()) {
                updated.setNextElection(createGovernanceDeadline(
                        Math.max(1, governanceConfig().getInt("elections.intervalDays", 90))));
                persistGovernanceUpdate(updated);
            } else if (!isDeadlineActive(nextElection)) {
                if (updated.getCardinals().isEmpty()) {
                    updated.setNextElection(createGovernanceDeadline(
                            Math.max(1, governanceConfig().getInt("elections.intervalDays", 90))));
                } else {
                    updated.openElection(createGovernanceDeadline(
                            Math.max(1, governanceConfig().getInt("elections.votingDays", 7))));
                }
                persistGovernanceUpdate(updated);
            } else if (changed) {
                persistGovernanceUpdate(updated);
            }
        }
    }

    /**
     * 统计选票、检查法定人数并确定选举结果及下一次选举期限。
     *
     * @param religion 正在结算选举的宗教
     * @param now 当前毫秒时间戳
     */
    private void resolveElection(WDEreligion religion, long now) {
        Map<UUID, Integer> tally = new LinkedHashMap<>();
        int validBallots = 0;
        int castBallots = 0;
        int abstentions = 0;
        for (Map.Entry<String, String> ballot : religion.getElectionBallots().entrySet()) {
            UUID voter;
            try {
                voter = UUID.fromString(ballot.getKey());
            } catch (IllegalArgumentException ignored) {
                continue;
            }
            if (!religion.isCardinal(voter) || !isEligibleFollower(religion, voter)) continue;
            castBallots++;
            if ("ABSTAIN".equals(ballot.getValue())) {
                abstentions++;
                continue;
            }
            try {
                UUID candidate = UUID.fromString(ballot.getValue());
                if (isEligibleCandidate(religion, candidate)) {
                    tally.merge(candidate, 1, Integer::sum);
                    validBallots++;
                }
            } catch (IllegalArgumentException ignored) {
                // 无效或新近失去资格的候选人不计入选举结果。
            }
        }

        int eligibleVoters = (int) religion.getCardinals().keySet().stream()
                .filter(key -> {
                    try {
                        return isEligibleFollower(religion, UUID.fromString(key));
                    } catch (IllegalArgumentException ignored) {
                        return false;
                    }
                }).count();
        double quorumRatio = clampRatio(governanceConfig().getDouble("elections.quorumRatio", 0.5D));
        double winnerRatio = clampRatio(governanceConfig().getDouble("elections.winnerMinimumRatio", 0.5D));
        int quorum = (int) Math.ceil(eligibleVoters * quorumRatio);
        boolean abstentionsCount = governanceConfig().getBoolean("elections.abstentionCountsTowardQuorum", true);
        int quorumParticipation = castBallots - (abstentionsCount ? 0 : abstentions);
        if (governanceConfig().getBoolean("elections.absenceCountsTowardQuorum", false)) {
            quorumParticipation = eligibleVoters - (abstentionsCount ? 0 : abstentions);
        }
        int minimumWinnerVotes = (int) Math.ceil(validBallots * winnerRatio);
        UUID winner = null;
        int highest = 0;
        boolean tied = false;
        for (Map.Entry<UUID, Integer> result : tally.entrySet()) {
            if (result.getValue() > highest) {
                winner = result.getKey();
                highest = result.getValue();
                tied = false;
            } else if (result.getValue() == highest) {
                tied = true;
            }
        }
        if (quorumParticipation < quorum || highest < minimumWinnerVotes || highest == 0) {
            winner = null;
        } else if (tied) {
            winner = "KEEP_INCUMBENT".equalsIgnoreCase(
                    governanceConfig().getString("elections.tiePolicy", "KEEP_INCUMBENT"))
                    ? religion.getPontiffUuid() : null;
        }

        if (winner != null && !winner.equals(religion.getPontiffUuid())
                && isEligibleCandidate(religion, winner)) {
            WDEresident elected = ((WorldDynamicsEngine) plugin).getResidentManager().getResident(winner);
            String name = elected == null ? religion.getCardinals().get(winner.toString()) : elected.getUsername();
            if (name != null && !name.isBlank()) {
                religion.transferLeadership(winner, name, "CARDINAL_ELECTION", now);
            }
        }
        Map<String, Integer> recordedTally = new LinkedHashMap<>();
        for (Map.Entry<UUID, Integer> entry : tally.entrySet()) {
            recordedTally.put(entry.getKey().toString(), entry.getValue());
        }
        religion.recordElectionResult(eligibleVoters, castBallots, recordedTally, winner, now);
        religion.closeElection();
        boolean retrySoon = winner == null && "RETRY_AFTER_DAYS".equalsIgnoreCase(
                governanceConfig().getString("elections.noWinnerPolicy", "RETRY_AFTER_DAYS"));
        int nextInterval = retrySoon
                ? governanceConfig().getInt("elections.noWinnerRetryDays", 30)
                : governanceConfig().getInt("elections.intervalDays", 90);
        religion.setNextElection(createGovernanceDeadline(Math.max(1, nextInterval)));
    }

    /**
     * 移除不再合格或超出席位上限的枢机。
     *
     * @param religion 待校验的宗教
     * @return 枢机记录发生变化时为 {@code true}
     */
    private boolean reconcileCardinals(WDEreligion religion) {
        boolean changed = false;
        for (Map.Entry<String, String> entry : religion.getCardinals().entrySet()) {
            UUID uuid;
            try {
                uuid = UUID.fromString(entry.getKey());
            } catch (IllegalArgumentException ignored) {
                religion.removeCardinalRecord(entry.getKey());
                changed = true;
                continue;
            }
            if (!isEligibleFollower(religion, uuid)) {
                religion.revokeCardinal(uuid);
                String reason = religion.isPlayerExcommunicated(uuid)
                        ? "EXCOMMUNICATED" : "MEMBERSHIP_CHANGED";
                religion.recordCardinalChange(uuid, entry.getValue(), false, System.currentTimeMillis(), reason);
                changed = true;
            }
        }
        int maximumSeats = getCardinalSeatLimit(religion);
        List<Map.Entry<String, String>> activeCardinals = new ArrayList<>(religion.getCardinals().entrySet());
        for (int index = activeCardinals.size() - 1; activeCardinals.size() > maximumSeats; index--) {
            Map.Entry<String, String> removed = activeCardinals.get(index);
            UUID uuid = UUID.fromString(removed.getKey());
            religion.revokeCardinal(uuid);
            religion.recordCardinalChange(uuid, removed.getValue(), false, System.currentTimeMillis(),
                    "SEAT_CAPACITY_REDUCED");
            activeCardinals.remove(index);
            changed = true;
        }
        return changed;
    }

    /**
     * 检查玩家是否为该宗教当前未遭逐出的信徒。
     *
     * @param religion 目标宗教
     * @param uuid 玩家 UUID
     * @return 玩家符合信徒资格时为 {@code true}
     */
    private boolean isEligibleFollower(WDEreligion religion, UUID uuid) {
        if (religion == null || uuid == null || religion.isPlayerExcommunicated(uuid)) return false;
        WDEresident resident = ((WorldDynamicsEngine) plugin).getResidentManager().getResident(uuid);
        return resident != null && religion.getReligionName().equalsIgnoreCase(resident.getReligionName());
    }

    /**
     * 检查玩家能否参加指定宗教的领导人选举。
     *
     * @param religion 目标宗教
     * @param uuid 候选人 UUID
     * @return 候选人符合信徒、选举范围及唯一领导权要求时为 {@code true}
     */
    private boolean isEligibleCandidate(WDEreligion religion, UUID uuid) {
        if (!isEligibleFollower(religion, uuid)) return false;
        if ("CARDINALS_ONLY".equalsIgnoreCase(
                governanceConfig().getString("elections.candidateScope", "ALL_FOLLOWERS"))
                && !religion.isCardinal(uuid)) return false;
        return religions.values().stream().noneMatch(other ->
                !other.getReligionName().equalsIgnoreCase(religion.getReligionName())
                && uuid.equals(other.getPontiffUuid()));
    }

    /**
     * 收集指定宗教所有未遭逐出的居民信徒。
     *
     * @param religion 目标宗教
     * @return 合格信徒列表
     */
    private List<WDEresident> eligibleFollowers(WDEreligion religion) {
        return ((WorldDynamicsEngine) plugin).getResidentManager().getAllResidents().stream()
                .filter(resident -> religion.getReligionName().equalsIgnoreCase(resident.getReligionName()))
                .filter(resident -> !religion.isPlayerExcommunicated(resident.getUserUUID()))
                .toList();
    }

    /**
     * 按治理时钟配置创建可持久化的期限记录。
     *
     * @param days 期限天数，至少按一天处理
     * @return 包含实时或游戏日历期限信息的记录
     */
    private Map<String, Object> createGovernanceDeadline(int days) {
        long safeDays = Math.max(1, days);
        Map<String, Object> deadline = new LinkedHashMap<>();
        deadline.put("endAt", Math.addExact(System.currentTimeMillis(),
                Math.multiplyExact(safeDays, TimeUnit.DAYS.toMillis(1))));
        FileConfiguration config = governanceConfig();
        if (!"REALISTIC_SEASONS".equalsIgnoreCase(config.getString("elections.clock", "REAL_TIME"))) {
            deadline.put("clock", "REAL_TIME");
            return deadline;
        }

        String world = config.getString("elections.world", "world");
        var clock = ((WorldDynamicsEngine) plugin).getWarTruceClock();
        var date = clock == null ? null : clock.currentDate(world);
        if (date == null) {
            deadline.put("clock", "REAL_TIME");
            return deadline;
        }
        deadline.put("clock", "REALISTIC_SEASONS");
        deadline.put("world", world);
        deadline.put("calendarSignature", date.calendarSignature());
        deadline.put("endDay", Math.addExact(date.dayNumber(), safeDays));
        return deadline;
    }

    /**
     * 判断治理期限是否尚未到期。
     *
     * @param deadline 已保存的期限记录
     * @return 期限仍有效时为 {@code true}
     */
    private boolean isDeadlineActive(Map<String, Object> deadline) {
        if (deadline == null || deadline.isEmpty()) return false;
        var clock = ((WorldDynamicsEngine) plugin).getWarTruceClock();
        if (clock != null) return clock.isActive(deadline);
        return deadline.get("endAt") instanceof Number endAt && endAt.longValue() > System.currentTimeMillis();
    }

    /** 获取意识形态配置中的治理设置。 */
    private FileConfiguration governanceConfig() {
        return ((WorldDynamicsEngine) plugin).getIdeologyConfig();
    }

    /**
     * 读取并校验宗教治理费用。
     *
     * @param path 治理费用配置路径
     * @return 非负且精度合法的费用金额
     * @throws IllegalStateException 配置金额格式错误或超出允许范围时抛出
     */
    private BigDecimal readGovernanceFee(String path) {
        try {
            BigDecimal amount = new BigDecimal(governanceConfig().getString(path, "0"));
            if (amount.signum() < 0 || amount.scale() > 8 || amount.compareTo(WDEreligion.MAX_FIXED_TITHE) > 0) {
                throw new NumberFormatException("out of range");
            }
            return amount;
        } catch (NumberFormatException ex) {
            throw new IllegalStateException("Invalid ideology governance fee configuration: " + path, ex);
        }
    }

    /**
     * 通过序列化创建宗教数据副本。
     *
     * @param religion 原宗教数据
     * @return 独立的宗教数据副本
     */
    private WDEreligion copy(WDEreligion religion) {
        return WDEreligion.deserialize(religion.serialize());
    }

    /**
     * 持久化治理变更，并在成功后更新内存及历史记录。
     *
     * @param updated 更新后的宗教数据
     */
    private void persistGovernanceUpdate(WDEreligion updated) {
        String key = updated.getReligionName().toLowerCase(Locale.ROOT);
        dataStorageManager.saveEntity(STORAGE_CATEGORY, key, updated);
        religions.put(key, updated);
        var history = ((WorldDynamicsEngine) plugin).getIdeologyHistoryManager();
        if (history != null) history.observeIdeology(updated);
    }

    /**
     * 将比例限制在零到一之间；非有限数值使用默认比例。
     *
     * @param value 待限制的比例
     * @return 有效范围内的比例
     */
    private double clampRatio(double value) {
        return Double.isFinite(value) ? Math.max(0D, Math.min(1D, value)) : 0.5D;
    }

    /**
     * 校验并登记扩展提供的戒律态度效果。
     *
     * @param effect 待登记的效果；为空时忽略
     */
    private void registerDoctrineEffect(IdeologyDoctrineAttitudeEffect effect) {
        if (effect == null) {
            return;
        }

        String doctrineId = IdeologyDoctrineDefinition.normalizeId(effect.getDoctrineId());
        IdeologyDoctrineDefinition doctrine = getDoctrine(doctrineId);
        if (doctrine == null) {
            plugin.getLogger().warning("Skipped doctrine effect for unknown doctrine: " + effect.getDoctrineId());
            return;
        }

        String attitudeId = normalizeAttitudeId(doctrineId, effect.getAttitudeId());
        if (attitudeId == null || doctrine.getAttitude(attitudeId) == null) {
            plugin.getLogger().warning("Skipped doctrine effect for unknown attitude: " + effect.getAttitudeId());
            return;
        }

        doctrineEffectsByAttitude.computeIfAbsent(buildDoctrineAttitudeKey(doctrineId, attitudeId), ignored -> new ArrayList<>()).add(effect);
    }

    /**
     * 规范化戒律态度标识。
     *
     * @param doctrineId 戒律标识
     * @param rawAttitudeId 原始态度标识
     * @return 规范化后的标识；无法解析时返回 {@code null}
     */
    private String normalizeAttitudeId(String doctrineId, String rawAttitudeId) {
        return DoctrineAttitudePolicy.normalizeAttitudeId(doctrineId, rawAttitudeId);
    }

    /**
     * 生成戒律与态度组合的内部索引键。
     *
     * @param doctrineId 戒律标识
     * @param attitudeId 态度标识
     * @return 组合索引键
     */
    private String buildDoctrineAttitudeKey(String doctrineId, String attitudeId) {
        return doctrineId + "|" + attitudeId;
    }

    /** 创建旧版模因标识对应的简体中文名称表。 */
    private static Map<String, String> createLegacyMemeNames() {
        Map<String, String> names = new LinkedHashMap<>();
        names.put("original_sin", "原罪主义");
        names.put("nature_primacy", "自然至上");
        names.put("proselytizer", "传教热忱");
        names.put("loyalty", "赤胆忠心");
        names.put("supremacist", "霸权主义");
        names.put("collectivist", "集体主义");
        names.put("ritualist", "仪式热忱");
        names.put("darkness", "黑暗亲和");
        names.put("tunneler", "地底之心");
        names.put("cannibal", "食人狂热");
        names.put("bloodfeeder", "汲血狂热");
        names.put("pain_is_virtue", "苦痛美德");
        names.put("nudist", "裸体主义");
        names.put("nonhuman_alienation", "非人异化");
        names.put("raider", "劫掠成性");
        names.put("individualist", "个人主义");
        names.put("animal_personhood", "动物平权");
        names.put("human_primacy", "人类至上");
        return Collections.unmodifiableMap(names);
    }
}
