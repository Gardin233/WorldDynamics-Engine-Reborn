package com.thatguycy.worlddynamicsengine.manager;

import com.palmergames.bukkit.towny.TownyAPI;
import com.palmergames.bukkit.towny.object.Government;
import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.object.economy.BankAccount;
import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.manager.economy.EconomyBridge;
import com.thatguycy.worlddynamicsengine.manager.storage.DataStorageManager;
import com.thatguycy.worlddynamicsengine.model.BannerDesign;
import com.thatguycy.worlddynamicsengine.model.WDEGuild;
import com.thatguycy.worlddynamicsengine.model.WDEGuildOrder;
import com.thatguycy.worlddynamicsengine.model.WDEtown;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

/** 行会系统领域服务：管理会籍、成长、技能树、订单与独立金库。 */
public final class GuildManager {
    private static final String GUILDS_CATEGORY = "guilds";
    private static final String ORDERS_CATEGORY = "guild_orders";
    private static final int MAX_MONEY_SCALE = 2;
    private static final int MAX_AI_ORDER_AMOUNT = 2304;
    private static final double DEVELOPMENT_CRITICAL_CHANCE = 0.05D;
    private static final BigDecimal DEVELOPMENT_CRITICAL_MULTIPLIER = BigDecimal.valueOf(2L);

    public record DevelopmentResult(BigDecimal cost, BigDecimal experience, int criticalHits,
                                   int levelsGained, int newLevel, BigDecimal currentExperience,
                                   BigDecimal experienceToNextLevel, int skillPoints) {}
    private record ExperienceRoll(BigDecimal experience, int criticalHits) {}

    private final WorldDynamicsEngine plugin;
    private final DataStorageManager storage;
    private final EconomyBridge economy;
    private final Map<UUID, WDEGuild> guilds = new LinkedHashMap<>();
    private final Map<UUID, WDEGuildOrder> orders = new LinkedHashMap<>();
    private final Map<UUID, UUID> guildByMember = new LinkedHashMap<>();
    private FileConfiguration config;
    private BukkitTask aiOrderTask;

    public GuildManager(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
        storage = plugin.getDataStorageManager();
        economy = plugin.getEconomyBridge();
        loadConfiguration();
        loadState();
    }

    public synchronized void start() {
        stop();
        long intervalSeconds = Math.max(30L, config.getLong("ai-orders.interval-seconds", 7200L));
        aiOrderTask = plugin.getServer().getScheduler().runTaskTimer(plugin,
                this::rollAiOrders, intervalSeconds * 20L, intervalSeconds * 20L);
    }

    public synchronized void stop() {
        if (aiOrderTask != null) {
            aiOrderTask.cancel();
            aiOrderTask = null;
        }
    }

    public synchronized void reloadConfiguration() {
        loadConfiguration();
        start();
    }

    public synchronized List<WDEGuild> getGuilds() {
        return guilds.values().stream()
                .sorted(Comparator.comparing(WDEGuild::getName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    public synchronized List<WDEGuildOrder> getOrders(UUID guildUuid, boolean openOnly) {
        return orders.values().stream()
                .filter(order -> order.getGuildUuid().equals(guildUuid))
                .filter(order -> !openOnly || order.getState() == WDEGuildOrder.State.OPEN)
                .sorted(Comparator.comparingLong(WDEGuildOrder::getCreatedAt))
                .toList();
    }

    public synchronized WDEGuild getGuild(UUID guildUuid) {
        return guildUuid == null ? null : guilds.get(guildUuid);
    }

    public synchronized WDEGuild getGuild(String token) {
        if (token == null || token.isBlank()) return null;
        String query = token.trim();
        WDEGuild exactName = guilds.values().stream()
                .filter(guild -> guild.getName().equalsIgnoreCase(query)).findFirst().orElse(null);
        if (exactName != null) return exactName;
        List<WDEGuild> matches = guilds.values().stream()
                .filter(guild -> guild.getGuildUuid().toString().startsWith(query.toLowerCase(Locale.ROOT)))
                .toList();
        return matches.size() == 1 ? matches.getFirst() : null;
    }

    public synchronized WDEGuild getPlayerGuild(UUID playerUuid) {
        UUID guildUuid = guildByMember.get(playerUuid);
        return guildUuid == null ? null : guilds.get(guildUuid);
    }

    public synchronized List<String> getTypeIds() {
        ConfigurationSection section = config.getConfigurationSection("types");
        return section == null ? List.of() : section.getKeys(false).stream().sorted().toList();
    }

    public synchronized String getTypeName(String typeId) {
        return config.getString("types." + typeId + ".name", typeId);
    }

    public synchronized WDEGuild createGuild(Player player, String typeId, String name) {
        if (getPlayerGuild(player.getUniqueId()) != null) {
            throw new IllegalArgumentException("already_member");
        }
        if (!config.isConfigurationSection("types." + typeId)) {
            throw new IllegalArgumentException("invalid_type");
        }
        if (isMercenaryGuildType(typeId) && isConscript(player)) {
            throw new IllegalArgumentException("conscript_cannot_join_mercenary");
        }
        validateGuildName(name);
        if (guilds.values().stream().anyMatch(guild -> guild.getName().equalsIgnoreCase(name.trim()))) {
            throw new IllegalArgumentException("name_taken");
        }
        WDEGuild guild = new WDEGuild(UUID.randomUUID(), typeId, name.trim(), player.getUniqueId(),
                System.currentTimeMillis());
        storage.saveEntity(GUILDS_CATEGORY, guild.getGuildUuid().toString(), guild);
        guilds.put(guild.getGuildUuid(), guild);
        guildByMember.put(player.getUniqueId(), guild.getGuildUuid());
        return guild;
    }

    public synchronized WDEGuild joinGuild(Player player, String token) {
        if (getPlayerGuild(player.getUniqueId()) != null) {
            throw new IllegalArgumentException("already_member");
        }
        WDEGuild guild = requireGuild(token);
        String nationName = playerNationName(player);
        if (guild.isOutlawedInNation(nationName)) {
            throw new IllegalArgumentException("guild_outlawed_in_nation");
        }
        if (isMercenaryGuild(guild) && isConscript(player)) {
            throw new IllegalArgumentException("conscript_cannot_join_mercenary");
        }
        guild.addMember(player.getUniqueId());
        persistGuild(guild);
        guildByMember.put(player.getUniqueId(), guild.getGuildUuid());
        return guild;
    }

    public synchronized boolean isMercenaryMember(UUID playerUuid) {
        WDEGuild guild = getPlayerGuild(playerUuid);
        return isMercenaryGuild(guild);
    }

    public synchronized boolean isMercenaryGuild(WDEGuild guild) {
        return guild != null && isMercenaryGuildType(guild.getTypeId());
    }

    public synchronized void setNationIllegal(String guildToken, String nationName, boolean illegal) {
        if (nationName == null || nationName.isBlank()) {
            throw new IllegalArgumentException("invalid_nation");
        }
        WDEGuild guild = requireGuild(guildToken);
        if (illegal && guild.isEmployedBy(employerKey(true, nationName), System.currentTimeMillis())) {
            throw new IllegalArgumentException("guild_employed_by_nation");
        }
        boolean previouslyIllegal = guild.isOutlawedInNation(nationName);
        guild.setOutlawedByNation(nationName, illegal);
        try {
            persistGuild(guild);
        } catch (RuntimeException ex) {
            guild.setOutlawedByNation(nationName, previouslyIllegal);
            throw ex;
        }
    }

    public synchronized boolean isIllegalInNation(UUID guildUuid, String nationName) {
        WDEGuild guild = getGuild(guildUuid);
        return guild != null && guild.isOutlawedInNation(nationName);
    }

    public synchronized boolean isEmployedByNation(UUID guildUuid, String nationName) {
        WDEGuild guild = getGuild(guildUuid);
        return guild != null && isMercenaryGuild(guild)
                && guild.isEmployedBy(employerKey(true, nationName), System.currentTimeMillis());
    }

    public synchronized boolean isEmployedByTown(UUID guildUuid, String townName) {
        WDEGuild guild = getGuild(guildUuid);
        return guild != null && isMercenaryGuild(guild)
                && guild.isEmployedBy(employerKey(false, townName), System.currentTimeMillis());
    }

    public synchronized long hire(Player actor, String guildToken, Government employer, boolean national) {
        WDEGuild guild = requireGuild(guildToken);
        if (!isMercenaryGuild(guild)) throw new IllegalArgumentException("only_mercenary_guild");
        if (national != (employer instanceof Nation) || !national && !(employer instanceof Town)) {
            throw new IllegalArgumentException("invalid_employer");
        }
        String employerName = employer.getName();
        String nationName = employer instanceof Nation nation ? nation.getName()
                : ((Town) employer).getNationOrNull() == null ? null : ((Town) employer).getNationOrNull().getName();
        if (guild.isOutlawedInNation(nationName)) {
            throw new IllegalArgumentException("guild_outlawed_in_nation");
        }
        BigDecimal fee = configuredMoney("employment.fees." + (national ? "nation" : "town"), "0");
        long durationDays = Math.max(1L, config.getLong("employment.contract-days", 30L));
        if (durationDays > 36500L) throw new IllegalArgumentException("invalid_contract_duration");
        long now = System.currentTimeMillis();
        long contractMillis = Math.multiplyExact(durationDays, 86_400_000L);
        String key = employerKey(national, employerName);
        long oldExpiry = guild.getEmploymentEnd(key);
        long contractStart = Math.max(now, oldExpiry);
        if (contractStart > Long.MAX_VALUE - contractMillis) {
            throw new IllegalArgumentException("invalid_contract_duration");
        }
        long newExpiry = contractStart + contractMillis;

        BankAccount account = employer.getAccount();
        double amount = fee.doubleValue();
        if (amount > 0D && (account == null || !account.canPayFromHoldings(amount)
                || !account.withdraw(amount, "WDER mercenary guild hiring: " + guild.getName()))) {
            throw new IllegalArgumentException("employer_insufficient_funds");
        }
        boolean guildCredited = false;
        boolean contractUpdated = false;
        try {
            saveGovernment(employer);
            if (fee.signum() > 0) {
                guild.creditTreasury(fee);
                guildCredited = true;
            }
            guild.setEmployment(key, newExpiry);
            contractUpdated = true;
            persistGuild(guild);
        } catch (RuntimeException ex) {
            if (contractUpdated) guild.setEmployment(key, oldExpiry);
            if (guildCredited) guild.debitTreasury(fee);
            refundGovernment(employer, account, fee, actor, ex);
            throw new IllegalStateException("guild_hiring_storage_failed", ex);
        }
        return newExpiry;
    }

    public synchronized boolean endEmployment(String guildToken, boolean national, String employerName) {
        WDEGuild guild = requireGuild(guildToken);
        String key = employerKey(national, employerName);
        long oldExpiry = guild.getEmploymentEnd(key);
        if (oldExpiry <= 0L) return false;
        guild.setEmployment(key, 0L);
        try {
            persistGuild(guild);
        } catch (RuntimeException ex) {
            guild.setEmployment(key, oldExpiry);
            throw ex;
        }
        return true;
    }

    public synchronized void endEmploymentByLeader(Player player, boolean national, String employerName) {
        WDEGuild guild = requirePlayerGuild(player);
        requireLeader(guild, player);
        if (!endEmployment(guild.getGuildUuid().toString(), national, employerName)) {
            throw new IllegalArgumentException("employment_not_active");
        }
    }

    public synchronized List<Map.Entry<String, Long>> getActiveEmployments(UUID guildUuid) {
        WDEGuild guild = getGuild(guildUuid);
        if (guild == null) return List.of();
        long now = System.currentTimeMillis();
        return guild.getEmploymentContracts().entrySet().stream()
                .filter(entry -> entry.getValue() > now)
                .sorted(Map.Entry.comparingByKey())
                .toList();
    }

    public synchronized BigDecimal getMercenaryRallySurcharge() {
        return configuredMoney("mercenary.rally-surcharge", "0");
    }

    public synchronized BigDecimal creditRallyKickback(UUID playerUuid, boolean national,
                                                        String employerName, BigDecimal surcharge) {
        WDEGuild guild = getPlayerGuild(playerUuid);
        String key = employerKey(national, employerName);
        if (!isMercenaryGuild(guild) || guild == null
                || !guild.isEmployedBy(key, System.currentTimeMillis()) || surcharge == null
                || surcharge.signum() <= 0) return BigDecimal.ZERO;
        double percent = config.getDouble("mercenary.surcharge-kickback-percent", 50D);
        BigDecimal kickback = calculateRallyKickback(surcharge, percent);
        if (kickback.signum() <= 0) return BigDecimal.ZERO;
        guild.creditTreasury(kickback);
        try {
            persistGuild(guild);
            return kickback;
        } catch (RuntimeException ex) {
            guild.debitTreasury(kickback);
            plugin.getLogger().severe("Failed to credit mercenary guild rally kickback for "
                    + playerUuid + ": " + ex.getMessage());
            return BigDecimal.ZERO;
        }
    }

    public synchronized void leaveGuild(Player player) {
        WDEGuild guild = getPlayerGuild(player.getUniqueId());
        if (guild == null) throw new IllegalArgumentException("not_member");
        if (guild.isLeader(player.getUniqueId())) throw new IllegalArgumentException("leader_cannot_leave");
        guild.removeMember(player.getUniqueId());
        persistGuild(guild);
        guildByMember.remove(player.getUniqueId());
    }

    public synchronized boolean forceLeaveOutlawedGuildAfterNationKill(Player killer, Player victim) {
        if (killer == null || victim == null || killer.equals(victim)) return false;
        String nationName = playerNationName(victim);
        String killerNation = playerNationName(killer);
        if (!isSameNationExecution(killerNation, nationName)) return false;
        WDEGuild guild = getPlayerGuild(victim.getUniqueId());
        if (guild == null || !guild.isOutlawedInNation(nationName)) return false;

        UUID oldLeader = guild.getLeaderUuid();
        if (guild.isLeader(victim.getUniqueId())) {
            UUID successor = guild.getMembers().stream()
                    .filter(member -> !member.equals(victim.getUniqueId()))
                    .min(UUID::compareTo)
                    .orElse(null);
            if (successor == null) {
                return dissolveGuildAfterNationExecution(guild, victim, nationName);
            }
            guild.setLeaderUuid(successor);
        }
        guild.removeMember(victim.getUniqueId());
        try {
            persistGuild(guild);
        } catch (RuntimeException exception) {
            guild.addMember(victim.getUniqueId());
            guild.setLeaderUuid(oldLeader);
            plugin.getLogger().warning("Could not remove outlawed guild member "
                    + victim.getUniqueId() + ": " + exception.getMessage());
            return false;
        }
        guildByMember.remove(victim.getUniqueId());
        victim.sendMessage(plugin.formatLocaleMessage(plugin.userLang,
                "guild_forced_out_by_nation", guild.getName(), nationName));
        return true;
    }

    private boolean dissolveGuildAfterNationExecution(WDEGuild guild, Player victim, String nationName) {
        List<WDEGuildOrder> guildOrders = orders.values().stream()
                .filter(order -> order.getGuildUuid().equals(guild.getGuildUuid()))
                .toList();
        List<WDEGuildOrder> refundableOrders = guildOrders.stream()
                .filter(order -> order.getKind() == WDEGuildOrder.Kind.PLAYER
                        && order.getState() == WDEGuildOrder.State.OPEN)
                .toList();
        refundableOrders.forEach(WDEGuildOrder::cancel);

        List<DataStorageManager.EntityWrite> writes = refundableOrders.stream()
                .map(order -> new DataStorageManager.EntityWrite(
                        ORDERS_CATEGORY, order.getOrderUuid().toString(), order))
                .toList();
        List<DataStorageManager.EntityKey> deletions = new ArrayList<>();
        deletions.add(new DataStorageManager.EntityKey(
                GUILDS_CATEGORY, guild.getGuildUuid().toString()));
        guildOrders.stream().filter(order -> !refundableOrders.contains(order))
                .map(order -> new DataStorageManager.EntityKey(
                        ORDERS_CATEGORY, order.getOrderUuid().toString()))
                .forEach(deletions::add);

        try {
            storage.saveAndDeleteEntities(writes, deletions);
        } catch (RuntimeException exception) {
            refundableOrders.forEach(WDEGuildOrder::reopen);
            plugin.getLogger().severe("Could not dissolve outlawed guild " + guild.getGuildUuid()
                    + " after its sole leader was killed: " + exception.getMessage());
            return false;
        }

        guilds.remove(guild.getGuildUuid());
        for (UUID member : guild.getMembers()) {
            guildByMember.remove(member, guild.getGuildUuid());
        }
        guildOrders.stream().filter(order -> !refundableOrders.contains(order))
                .map(WDEGuildOrder::getOrderUuid)
                .forEach(orders::remove);

        for (WDEGuildOrder order : refundableOrders) {
            UUID publisherUuid = order.getPublisherUuid();
            if (publisherUuid == null) {
                plugin.getLogger().severe("Cannot refund guild order without publisher UUID: "
                        + order.getOrderUuid());
                continue;
            }
            String refundCurrency = order.getEscrowCurrencyName().isBlank()
                    ? economy.getDefaultCurrency() : order.getEscrowCurrencyName();
            EconomyBridge.TransactionResult refund = economy.depositExact(publisherUuid,
                    order.getPublisherWorldName(),
                    economy.charge(order.getReward(), refundCurrency));
            if (!refund.success()) {
                plugin.getLogger().severe("Guild dissolution refund failed for order "
                        + order.getOrderUuid() + " and publisher " + publisherUuid
                        + "; the cancelled order was retained for reconciliation.");
                continue;
            }
            try {
                storage.deleteEntities(List.of(new DataStorageManager.EntityKey(
                        ORDERS_CATEGORY, order.getOrderUuid().toString())));
                orders.remove(order.getOrderUuid());
            } catch (RuntimeException exception) {
                plugin.getLogger().severe("Refunded dissolution order " + order.getOrderUuid()
                        + " but could not remove its cancellation record: " + exception.getMessage());
            }
        }

        victim.sendMessage(plugin.formatLocaleMessage(plugin.userLang,
                "guild_dissolved_by_nation", guild.getName(), nationName));
        return true;
    }

    static boolean isSameNationExecution(String killerNation, String victimNation) {
        return killerNation != null && !killerNation.isBlank()
                && victimNation != null && !victimNation.isBlank()
                && killerNation.equalsIgnoreCase(victimNation);
    }

    public synchronized void transferLeadership(Player player, UUID targetUuid) {
        WDEGuild guild = requirePlayerGuild(player);
        requireLeader(guild, player);
        if (targetUuid == null || !guild.isMember(targetUuid)) {
            throw new IllegalArgumentException("leader_target_not_member");
        }
        guild.setLeaderUuid(targetUuid);
        persistGuild(guild);
    }

    public synchronized void renameGuild(Player player, String name) {
        WDEGuild guild = requirePlayerGuild(player);
        requireLeader(guild, player);
        validateGuildName(name);
        if (guilds.values().stream().anyMatch(other -> !other.getGuildUuid().equals(guild.getGuildUuid())
                && other.getName().equalsIgnoreCase(name.trim()))) {
            throw new IllegalArgumentException("name_taken");
        }
        guild.setName(name.trim());
        persistGuild(guild);
    }

    public synchronized void setBanner(Player player, BannerDesign banner) {
        WDEGuild guild = requirePlayerGuild(player);
        requireLeader(guild, player);
        guild.setBanner(banner);
        persistGuild(guild);
    }

    public synchronized BigDecimal deposit(Player player, BigDecimal amount) {
        validateAmount(amount);
        WDEGuild guild = requirePlayerGuild(player);
        EconomyBridge.Charge charge = economy.charge(amount, economy.getDefaultCurrency());
        if (!economy.has(player, charge) || !economy.withdraw(player, charge).success()) {
            throw new IllegalArgumentException("insufficient_personal_funds");
        }
        guild.creditTreasury(amount);
        try {
            persistGuild(guild);
        } catch (RuntimeException ex) {
            guild.debitTreasury(amount);
            refund(player, charge);
            throw ex;
        }
        return guild.getTreasury();
    }

    public synchronized BigDecimal withdraw(Player player, BigDecimal amount) {
        validateAmount(amount);
        WDEGuild guild = requirePlayerGuild(player);
        requireLeader(guild, player);
        guild.debitTreasury(amount);
        try {
            persistGuild(guild);
        } catch (RuntimeException ex) {
            guild.creditTreasury(amount);
            throw ex;
        }
        EconomyBridge.TransactionResult paid = economy.deposit(player, amount);
        if (!paid.success()) {
            guild.creditTreasury(amount);
            persistGuild(guild);
            throw new IllegalStateException("wallet_payout_failed");
        }
        return guild.getTreasury();
    }

    public synchronized DevelopmentResult donateForDevelopment(Player player, int contributions) {
        validateContributionCount(contributions);
        WDEGuild guild = requirePlayerGuild(player);
        BigDecimal unitCost = developmentCost();
        BigDecimal totalCost = unitCost.multiply(BigDecimal.valueOf(contributions));
        ExperienceRoll roll = rollDevelopmentExperience(contributions);
        EconomyBridge.Charge charge = economy.charge(totalCost, economy.getDefaultCurrency());
        if (!economy.has(player, charge) || !economy.withdraw(player, charge).success()) {
            throw new IllegalArgumentException("insufficient_personal_funds");
        }
        WDEGuild.Progress previous = guild.snapshotProgress();
        int levelsGained;
        try {
            levelsGained = addExperience(guild, roll.experience());
            persistGuild(guild);
        } catch (RuntimeException ex) {
            guild.restoreProgress(previous);
            refund(player, charge);
            throw new IllegalStateException("guild_development_storage_failed", ex);
        }
        return developmentResult(guild, totalCost, roll, levelsGained);
    }

    public synchronized DevelopmentResult buildWithTreasury(Player player, int contributions) {
        validateContributionCount(contributions);
        WDEGuild guild = requirePlayerGuild(player);
        requireLeader(guild, player);
        BigDecimal totalCost = developmentCost().multiply(BigDecimal.valueOf(contributions));
        ExperienceRoll roll = rollDevelopmentExperience(contributions);
        WDEGuild.Progress previous = guild.snapshotProgress();
        guild.debitTreasury(totalCost);
        int levelsGained;
        try {
            levelsGained = addExperience(guild, roll.experience());
            persistGuild(guild);
        } catch (RuntimeException ex) {
            guild.restoreProgress(previous);
            guild.creditTreasury(totalCost);
            throw new IllegalStateException("guild_development_storage_failed", ex);
        }
        return developmentResult(guild, totalCost, roll, levelsGained);
    }

    public synchronized BigDecimal experienceRequiredForNextLevel(int level) {
        BigDecimal base = configuredExperience("progression.base-experience-per-level", "100.0");
        BigDecimal increase = configuredExperience("progression.experience-increase-per-level", "25.0");
        if (base.signum() <= 0) throw new IllegalArgumentException("invalid_guild_development_config");
        return base.add(increase.multiply(BigDecimal.valueOf(Math.max(0, level - 1L))))
                .setScale(1, RoundingMode.HALF_UP);
    }

    public synchronized BigDecimal getConstructionOfferingCost() {
        return developmentCost();
    }

    public synchronized WDEGuildOrder createPlayerOrder(Player publisher, String guildToken, Material material,
                                                         int amount, BigDecimal reward) {
        validateOrder(material, amount, reward);
        WDEGuild guild = requireGuild(guildToken);
        long activeOrders = getOrders(guild.getGuildUuid(), true).size();
        if (activeOrders >= Math.max(1, config.getInt("orders.maximum-active-per-guild", 24))) {
            throw new IllegalArgumentException("guild_order_board_full");
        }
        EconomyBridge.Charge escrow = economy.charge(reward, economy.getDefaultCurrency());
        if (!economy.has(publisher, escrow) || !economy.withdraw(publisher, escrow).success()) {
            throw new IllegalArgumentException("insufficient_personal_funds");
        }
        WDEGuildOrder order = new WDEGuildOrder(UUID.randomUUID(), guild.getGuildUuid(),
                WDEGuildOrder.Kind.PLAYER, material.name(), amount, reward,
                BigDecimal.ZERO,
                publisher.getUniqueId(), publisher.getName(), publisher.getWorld().getName(),
                escrow.currency(), System.currentTimeMillis());
        try {
            persistOrder(order);
        } catch (RuntimeException ex) {
            refund(publisher, escrow);
            throw ex;
        }
        orders.put(order.getOrderUuid(), order);
        return order;
    }

    public synchronized WDEGuildOrder findOrder(String token) {
        if (token == null || token.isBlank()) return null;
        String query = token.trim().toLowerCase(Locale.ROOT);
        List<WDEGuildOrder> matches = orders.values().stream()
                .filter(order -> order.getOrderUuid().toString().startsWith(query)
                        || order.getShortId().equalsIgnoreCase(query))
                .toList();
        return matches.size() == 1 ? matches.getFirst() : null;
    }

    public synchronized void completeOrder(Player player, String orderToken) {
        WDEGuildOrder order = findOrder(orderToken);
        if (order == null || order.getState() != WDEGuildOrder.State.OPEN) {
            throw new IllegalArgumentException("order_not_open");
        }
        WDEGuild guild = guilds.get(order.getGuildUuid());
        if (guild == null || !guild.isMember(player.getUniqueId())) {
            throw new IllegalArgumentException("not_member");
        }
        if (player.getUniqueId().equals(order.getPublisherUuid())) {
            throw new IllegalArgumentException("cannot_complete_own_order");
        }
        Material material = Material.matchMaterial(order.getMaterial());
        if (material == null || countItems(player, material) < order.getAmount()) {
            throw new IllegalArgumentException("missing_items");
        }
        if (order.getKind() == WDEGuildOrder.Kind.AI
                && guild.getTreasury().compareTo(order.getReward()) < 0) {
            throw new IllegalArgumentException("guild_treasury_insufficient");
        }

        BigDecimal reward = order.getReward();
        WDEGuild.Progress previousProgress = guild.snapshotProgress();
        order.complete(player.getUniqueId());
        try {
            if (order.getKind() == WDEGuildOrder.Kind.AI) guild.debitTreasury(reward);
            if (order.getKind() == WDEGuildOrder.Kind.AI) {
                addExperience(guild, order.getExperienceReward());
            }
            storage.saveEntities(List.of(
                    new DataStorageManager.EntityWrite(GUILDS_CATEGORY, guild.getGuildUuid().toString(), guild),
                    new DataStorageManager.EntityWrite(ORDERS_CATEGORY, order.getOrderUuid().toString(), order)));
        } catch (RuntimeException ex) {
            reopenAfterFailedCompletion(guild, order, reward, previousProgress, ex);
            throw ex;
        }

        EconomyBridge.TransactionResult payment = economy.deposit(player, reward);
        if (!payment.success()) {
            reopenAfterFailedCompletion(guild, order, reward,
                    previousProgress, new IllegalStateException("Order reward could not be paid."));
            throw new IllegalStateException("wallet_payout_failed");
        }
        player.getInventory().removeItem(new ItemStack(material, order.getAmount()));
    }

    public synchronized void cancelOrder(Player player, String orderToken) {
        WDEGuildOrder order = findOrder(orderToken);
        if (order == null || order.getState() != WDEGuildOrder.State.OPEN) {
            throw new IllegalArgumentException("order_not_open");
        }
        WDEGuild guild = guilds.get(order.getGuildUuid());
        boolean publisher = player.getUniqueId().equals(order.getPublisherUuid());
        if (order.getKind() != WDEGuildOrder.Kind.PLAYER
                || (!publisher && (guild == null || !guild.isLeader(player.getUniqueId())))) {
            throw new IllegalArgumentException("cannot_cancel_order");
        }
        order.cancel();
        try {
            persistOrder(order);
        } catch (RuntimeException ex) {
            order.reopen();
            throw ex;
        }
        String refundWorld = order.getPublisherWorldName().isBlank()
                ? player.getWorld().getName() : order.getPublisherWorldName();
        String refundCurrency = order.getEscrowCurrencyName().isBlank()
                ? economy.getDefaultCurrency() : order.getEscrowCurrencyName();
        EconomyBridge.TransactionResult refund = economy.depositExact(order.getPublisherUuid(),
                refundWorld, economy.charge(order.getReward(), refundCurrency));
        if (!refund.success()) {
            order.reopen();
            persistOrder(order);
            throw new IllegalStateException("order_refund_failed");
        }
        orders.put(order.getOrderUuid(), order);
    }

    public synchronized void upgradeSkill(Player player, String skillId) {
        WDEGuild guild = requirePlayerGuild(player);
        requireLeader(guild, player);
        String path = skillPath(guild.getTypeId(), skillId);
        if (path == null) throw new IllegalArgumentException("skill_unknown");
        if (guild.hasSkill(skillId)) throw new IllegalArgumentException("skill_unlocked");
        String prerequisite = config.getString(path + ".requires", "");
        if (!prerequisite.isBlank() && !guild.hasSkill(prerequisite)) {
            throw new IllegalArgumentException("skill_prerequisite");
        }
        int cost = Math.max(1, config.getInt(path + ".skill-points", 1));
        guild.spendSkillPoints(cost);
        guild.unlockSkill(skillId);
        try {
            persistGuild(guild);
        } catch (RuntimeException ex) {
            guild.lockSkill(skillId);
            guild.addSkillPoints(cost);
            throw ex;
        }
    }

    public synchronized List<String> skillIds(String guildType) {
        ConfigurationSection nodes = config.getConfigurationSection(
                "types." + guildType + ".skill-tree.nodes");
        return nodes == null ? List.of() : nodes.getKeys(false).stream().sorted().toList();
    }

    public synchronized String skillName(String guildType, String skillId) {
        String path = "types." + guildType + ".skill-tree.nodes." + skillId + ".name";
        return config.getString(path, skillId);
    }

    public synchronized String skillDescription(String guildType, String skillId) {
        String path = "types." + guildType + ".skill-tree.nodes." + skillId + ".description";
        return config.getString(path, "");
    }

    public synchronized int skillCost(String guildType, String skillId) {
        return config.getInt("types." + guildType + ".skill-tree.nodes." + skillId + ".skill-points", 0);
    }

    public synchronized boolean skillRequires(String guildType, String skillId) {
        return !config.getString("types." + guildType + ".skill-tree.nodes."
                + skillId + ".requires", "").isBlank();
    }

    public synchronized String skillRequirement(String guildType, String skillId) {
        return config.getString("types." + guildType + ".skill-tree.nodes."
                + skillId + ".requires", "");
    }

    public synchronized double fertilizerChance(WDEGuild guild, String chancePath) {
        return fertilizerChance(guild, chancePath, config);
    }

    static double fertilizerChance(WDEGuild guild, String chancePath, FileConfiguration config) {
        if (guild == null || !"farmers".equals(guild.getTypeId())
                || chancePath == null || !chancePath.matches("[A-Za-z0-9_:/.-]+") || config == null) {
            return 0D;
        }
        double chance = 0D;
        String skillsPath = "types.farmers.skill-tree.nodes.";
        for (String skill : guild.getUnlockedSkills()) {
            chance += Math.max(0D, config.getDouble(skillsPath + skill
                    + ".fertilizer-bonus." + chancePath, 0D));
        }
        return Math.min(1D, chance);
    }

    private synchronized void rollAiOrders() {
        if (!config.getBoolean("ai-orders.enabled", true)) return;
        for (WDEGuild guild : guilds.values()) {
            long activeOrders = orders.values().stream().filter(order ->
                    order.getGuildUuid().equals(guild.getGuildUuid())
                            && order.getKind() == WDEGuildOrder.Kind.AI
                            && order.getState() == WDEGuildOrder.State.OPEN).count();
            int maximum = Math.max(0, config.getInt("ai-orders.maximum-active-per-guild", 5));
            if (activeOrders < maximum) createAiOrder(guild);
        }
    }

    private void createAiOrder(WDEGuild guild) {
        String path = "types." + guild.getTypeId();
        List<String> materialNames = config.getStringList(path + ".ai-materials");
        List<Material> materials = materialNames.stream().map(Material::matchMaterial)
                .filter(material -> material != null && material.isItem()).toList();
        if (materials.isEmpty()) return;
        Material material = materials.get(ThreadLocalRandom.current().nextInt(materials.size()));
        BigDecimal demandIncrease = decimalConfig(
                "ai-orders.level-scaling.demand-increase-per-level", "0.10");
        int baseMinAmount = Math.max(1, config.getInt(path + ".ai-amount-min", 8));
        int baseMaxAmount = Math.max(baseMinAmount, config.getInt(path + ".ai-amount-max", baseMinAmount));
        int minAmount = scaleAiOrderAmount(baseMinAmount, guild.getLevel(), demandIncrease);
        int maxAmount = Math.max(minAmount,
                scaleAiOrderAmount(baseMaxAmount, guild.getLevel(), demandIncrease));
        BigDecimal minReward = decimalConfig(path + ".ai-reward-min", "20");
        BigDecimal maxReward = decimalConfig(path + ".ai-reward-max", minReward.toPlainString())
                .max(minReward);
        BigDecimal rewardIncrease = decimalConfig(
                "ai-orders.level-scaling.reward-increase-per-level", "0.05");
        BigDecimal levelRewardMultiplier = aiOrderLevelMultiplier(guild.getLevel(), rewardIncrease);
        double rewardScale = 1D;
        for (String skill : guild.getUnlockedSkills()) {
            rewardScale += Math.max(0D, config.getDouble(path + ".skill-tree.nodes."
                    + skill + ".ai-reward-bonus", 0D));
        }
        int amount = (int) ThreadLocalRandom.current().nextLong(minAmount, (long) maxAmount + 1L);
        BigDecimal reward = minReward.add(maxReward.subtract(minReward)
                .multiply(BigDecimal.valueOf(ThreadLocalRandom.current().nextDouble())))
                .multiply(levelRewardMultiplier).multiply(BigDecimal.valueOf(rewardScale))
                .setScale(MAX_MONEY_SCALE, RoundingMode.HALF_UP);
        BigDecimal experience = decimalConfig(path + ".ai-experience-reward", "10.0")
                .multiply(levelRewardMultiplier).setScale(1, RoundingMode.HALF_UP);
        WDEGuildOrder order = new WDEGuildOrder(UUID.randomUUID(), guild.getGuildUuid(),
                WDEGuildOrder.Kind.AI, material.name(), amount, reward, experience,
                null, "AI", System.currentTimeMillis());
        try {
            persistOrder(order);
            orders.put(order.getOrderUuid(), order);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("Could not persist AI guild order for " + guild.getGuildUuid()
                    + ": " + ex.getMessage());
        }
    }

    static int scaleAiOrderAmount(int baseAmount, int level, BigDecimal increasePerLevel) {
        BigDecimal scaled = BigDecimal.valueOf(Math.max(1, baseAmount))
                .multiply(aiOrderLevelMultiplier(level, increasePerLevel))
                .setScale(0, RoundingMode.CEILING);
        return scaled.min(BigDecimal.valueOf(MAX_AI_ORDER_AMOUNT)).intValue();
    }

    static BigDecimal aiOrderLevelMultiplier(int level, BigDecimal increasePerLevel) {
        BigDecimal perLevel = increasePerLevel == null
                ? BigDecimal.ZERO : increasePerLevel.max(BigDecimal.ZERO);
        return BigDecimal.ONE.add(perLevel.multiply(
                BigDecimal.valueOf(Math.max(0L, (long) level - 1L))));
    }

    private void reopenAfterFailedCompletion(WDEGuild guild, WDEGuildOrder order, BigDecimal reward,
                                              WDEGuild.Progress previousProgress, RuntimeException cause) {
        try {
            if (order.getState() == WDEGuildOrder.State.COMPLETED) {
                order.reopen();
                if (order.getKind() == WDEGuildOrder.Kind.AI) guild.creditTreasury(reward);
                guild.restoreProgress(previousProgress);
                storage.saveEntities(List.of(
                        new DataStorageManager.EntityWrite(GUILDS_CATEGORY, guild.getGuildUuid().toString(), guild),
                        new DataStorageManager.EntityWrite(ORDERS_CATEGORY, order.getOrderUuid().toString(), order)));
            }
        } catch (RuntimeException rollbackFailure) {
            cause.addSuppressed(rollbackFailure);
            plugin.getLogger().severe("CRITICAL: Guild order completion rollback failed for "
                    + order.getOrderUuid() + "; manual reconciliation is required.");
        }
    }

    private void loadConfiguration() {
        config = GuildConfigurationLoader.load(plugin.getDataFolder(), plugin::getResource,
                message -> plugin.getLogger().warning(message));
    }

    static boolean migrateLegacyProgressionConfiguration(FileConfiguration config) {
        boolean changed = false;
        if (config.contains("ai-orders.chance-per-interval")) {
            config.set("ai-orders.chance-per-interval", null);
            config.set("ai-orders.interval-seconds", 7200);
            changed = true;
        }
        if (config.contains("orders.player-technology-points")
                || config.contains("orders.player-experience-reward")) {
            config.set("orders.player-technology-points", null);
            config.set("orders.player-experience-reward", null);
            changed = true;
        }

        ConfigurationSection types = config.getConfigurationSection("types");
        if (types == null) return changed;
        for (String typeId : types.getKeys(false)) {
            String typePath = "types." + typeId;
            String oldOrderRewardPath = typePath + ".ai-technology-points";
            if (config.contains(oldOrderRewardPath)) {
                int points = Math.max(0, config.getInt(oldOrderRewardPath, 5));
                String newRewardPath = typePath + ".ai-experience-reward";
                if (!config.contains(newRewardPath)) {
                    config.set(newRewardPath,
                            BigDecimal.valueOf(points).multiply(BigDecimal.valueOf(2)).setScale(1).toPlainString());
                }
                config.set(oldOrderRewardPath, null);
                changed = true;
            }

            String oldTreePath = typePath + ".technology.nodes";
            String newTreePath = typePath + ".skill-tree.nodes";
            ConfigurationSection oldNodes = config.getConfigurationSection(oldTreePath);
            if (oldNodes != null && !config.isConfigurationSection(newTreePath)) {
                for (String skillId : oldNodes.getKeys(false)) {
                    ConfigurationSection oldSkill = oldNodes.getConfigurationSection(skillId);
                    if (oldSkill == null) continue;
                    String newSkillPath = newTreePath + "." + skillId;
                    for (String key : oldSkill.getKeys(false)) {
                        if ("cost".equals(key)) {
                            int oldCost = Math.max(1, oldSkill.getInt(key, 10));
                            config.set(newSkillPath + ".skill-points",
                                    Math.max(1, Math.min(3, (oldCost + 9) / 10)));
                        } else {
                            config.set(newSkillPath + "." + key, oldSkill.get(key));
                        }
                    }
                }
                changed = true;
            }
            if (config.contains(typePath + ".technology")) {
                config.set(typePath + ".technology", null);
                changed = true;
            }
        }
        return changed;
    }

    private BigDecimal developmentCost() {
        BigDecimal cost = configuredMoney("progression.construction-offering-cost", "100");
        if (cost.signum() <= 0) throw new IllegalArgumentException("invalid_guild_development_config");
        return cost;
    }

    private ExperienceRoll rollDevelopmentExperience(int contributions) {
        BigDecimal minimum = configuredExperience("progression.experience-min", "1.0");
        BigDecimal maximum = configuredExperience("progression.experience-max", "3.0");
        if (minimum.signum() <= 0 || maximum.compareTo(minimum) < 0) {
            throw new IllegalArgumentException("invalid_guild_development_config");
        }
        long minimumTenths = minimum.movePointRight(1).longValueExact();
        long maximumTenths = maximum.movePointRight(1).longValueExact();
        BigDecimal total = BigDecimal.ZERO;
        int criticalHits = 0;
        for (int attempt = 0; attempt < contributions; attempt++) {
            long tenths = ThreadLocalRandom.current().nextLong(minimumTenths, maximumTenths + 1L);
            BigDecimal gain = BigDecimal.valueOf(tenths, 1);
            if (ThreadLocalRandom.current().nextDouble() < DEVELOPMENT_CRITICAL_CHANCE) {
                gain = gain.multiply(DEVELOPMENT_CRITICAL_MULTIPLIER)
                        .setScale(1, RoundingMode.HALF_UP);
                criticalHits++;
            }
            total = total.add(gain);
        }
        return new ExperienceRoll(total.setScale(1, RoundingMode.HALF_UP), criticalHits);
    }

    private BigDecimal configuredExperience(String path, String fallback) {
        BigDecimal value;
        try {
            value = new BigDecimal(config.getString(path, fallback));
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("invalid_guild_development_config", exception);
        }
        if (value.signum() < 0 || value.scale() > 1
                || value.compareTo(new BigDecimal("1000000.0")) > 0) {
            throw new IllegalArgumentException("invalid_guild_development_config");
        }
        return value;
    }

    private int addExperience(WDEGuild guild, BigDecimal experience) {
        if (experience == null || experience.signum() <= 0) return 0;
        BigDecimal gained = experience.setScale(1, RoundingMode.HALF_UP);
        BigDecimal available = guild.getExperience().add(gained);
        BigDecimal base = configuredExperience("progression.base-experience-per-level", "100.0");
        BigDecimal increase = configuredExperience("progression.experience-increase-per-level", "25.0");
        if (base.signum() <= 0) throw new IllegalArgumentException("invalid_guild_development_config");
        long maximumLevels = Integer.MAX_VALUE - (long) guild.getLevel();
        long low = 0L;
        long high = maximumLevels;
        while (low < high) {
            long middle = low + (high - low + 1L) / 2L;
            if (experienceCostForLevels(guild.getLevel(), middle, base, increase)
                    .compareTo(available) <= 0) {
                low = middle;
            } else {
                high = middle - 1L;
            }
        }
        guild.addExperience(gained);
        if (low > 0L) {
            guild.subtractExperience(experienceCostForLevels(
                    guild.getLevel(), low, base, increase));
            guild.addLevels(Math.toIntExact(low));
        }
        return Math.toIntExact(low);
    }

    private static BigDecimal experienceCostForLevels(int currentLevel, long levels,
                                                       BigDecimal base, BigDecimal increase) {
        if (levels <= 0L) return BigDecimal.ZERO;
        BigDecimal count = BigDecimal.valueOf(levels);
        BigDecimal startingOffset = BigDecimal.valueOf(Math.max(0L, currentLevel - 1L));
        BigDecimal levelOffsetSum = count.multiply(startingOffset)
                .add(count.multiply(BigDecimal.valueOf(levels - 1L))
                        .divide(BigDecimal.valueOf(2L)));
        return count.multiply(base).add(levelOffsetSum.multiply(increase));
    }

    private DevelopmentResult developmentResult(WDEGuild guild, BigDecimal cost,
                                                  ExperienceRoll roll, int levelsGained) {
        return new DevelopmentResult(cost, roll.experience(), roll.criticalHits(), levelsGained,
                guild.getLevel(), guild.getExperience(),
                experienceRequiredForNextLevel(guild.getLevel()), guild.getSkillPoints());
    }

    private boolean isConscript(Player player) {
        Town town = TownyAPI.getInstance().getTown(player);
        WDEtown townData = town == null ? null : plugin.getTownManager().getTown(town.getName());
        return townData != null && townData.isConscript(player.getName());
    }

    private String playerNationName(Player player) {
        Town town = TownyAPI.getInstance().getTown(player);
        Nation nation = town == null ? null : town.getNationOrNull();
        return nation == null ? null : nation.getName();
    }

    private BigDecimal configuredMoney(String path, String fallback) {
        BigDecimal amount;
        try {
            amount = new BigDecimal(config.getString(path, fallback));
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("invalid_guild_economy_config", exception);
        }
        if (amount.signum() < 0 || amount.scale() > MAX_MONEY_SCALE
                || amount.compareTo(new BigDecimal("1000000000000")) > 0) {
            throw new IllegalArgumentException("invalid_guild_economy_config");
        }
        return amount;
    }

    private static boolean isMercenaryGuildType(String typeId) {
        return typeId != null && typeId.equalsIgnoreCase("mercenaries");
    }

    private static String employerKey(boolean national, String employerName) {
        if (employerName == null || employerName.isBlank()) {
            throw new IllegalArgumentException("invalid_employer");
        }
        return (national ? "nation:" : "town:")
                + employerName.trim().toLowerCase(Locale.ROOT);
    }

    private static void saveGovernment(Government government) {
        if (government instanceof Nation nation) nation.save();
        else if (government instanceof Town town) town.save();
        else throw new IllegalArgumentException("Unsupported guild employer.");
    }

    private void refundGovernment(Government government, BankAccount account, BigDecimal fee,
                                  Player actor, RuntimeException cause) {
        if (account == null || fee == null || fee.signum() <= 0) return;
        try {
            if (!account.deposit(fee.doubleValue(), "WDER mercenary hiring refund")) {
                throw new IllegalStateException("Towny refused the hiring refund.");
            }
            saveGovernment(government);
        } catch (RuntimeException refundFailure) {
            cause.addSuppressed(refundFailure);
            plugin.getLogger().severe("CRITICAL: Failed to refund guild hiring fee "
                    + fee.toPlainString() + " to " + government.getName() + " after hiring failure; actor="
                    + (actor == null ? "unknown" : actor.getUniqueId()));
        }
    }

    public static BigDecimal calculateRallyKickback(BigDecimal surcharge, double percent) {
        if (surcharge == null || surcharge.signum() <= 0 || !Double.isFinite(percent)) {
            return BigDecimal.ZERO.setScale(2);
        }
        double boundedPercent = Math.max(0D, Math.min(100D, percent));
        return surcharge.multiply(BigDecimal.valueOf(boundedPercent))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }

    private void loadState() {
        guilds.clear();
        orders.clear();
        guildByMember.clear();
        guilds.putAll(storage.loadUuidKeyed(GUILDS_CATEGORY, WDEGuild.class));
        orders.putAll(storage.loadUuidKeyed(ORDERS_CATEGORY, WDEGuildOrder.class));
        for (WDEGuild guild : guilds.values()) {
            for (UUID member : guild.getMembers()) {
                UUID previous = guildByMember.putIfAbsent(member, guild.getGuildUuid());
                if (previous != null) {
                    guild.removeMember(member);
                    plugin.getLogger().warning("Player " + member + " had duplicate guild memberships; kept "
                            + previous + " and removed " + guild.getGuildUuid() + ".");
                }
            }
        }
    }

    private WDEGuild requirePlayerGuild(Player player) {
        WDEGuild guild = getPlayerGuild(player.getUniqueId());
        if (guild == null) throw new IllegalArgumentException("not_member");
        return guild;
    }

    private WDEGuild requireGuild(String token) {
        WDEGuild guild = getGuild(token);
        if (guild == null) throw new IllegalArgumentException("guild_not_found");
        return guild;
    }

    private void requireLeader(WDEGuild guild, Player player) {
        if (!guild.isLeader(player.getUniqueId())) throw new IllegalArgumentException("leader_only");
    }

    private void persistGuild(WDEGuild guild) {
        storage.saveEntity(GUILDS_CATEGORY, guild.getGuildUuid().toString(), guild);
        guilds.put(guild.getGuildUuid(), guild);
    }

    private void persistOrder(WDEGuildOrder order) {
        storage.saveEntity(ORDERS_CATEGORY, order.getOrderUuid().toString(), order);
        orders.put(order.getOrderUuid(), order);
    }

    private String skillPath(String typeId, String skillId) {
        String path = "types." + typeId + ".skill-tree.nodes." + skillId;
        return config.isConfigurationSection(path) ? path : null;
    }

    private int countItems(Player player, Material material) {
        int count = 0;
        ItemStack plainItem = new ItemStack(material);
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (item != null && item.getType() == material && plainItem.isSimilar(item)) {
                count += item.getAmount();
            }
        }
        return count;
    }

    private void refund(Player player, EconomyBridge.Charge charge) {
        if (player == null || charge == null || charge.isFree()) return;
        EconomyBridge.TransactionResult result = economy.depositExact(player.getUniqueId(),
                player.getWorld().getName(), charge);
        if (!result.success()) {
            plugin.getLogger().severe("CRITICAL: Failed to refund guild transaction to "
                    + player.getUniqueId() + ": " + charge.amount().toPlainString());
        }
    }

    private static void validateGuildName(String name) {
        if (name == null || name.trim().length() < 3 || name.trim().length() > 32) {
            throw new IllegalArgumentException("invalid_name");
        }
    }

    private static void validateAmount(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0 || amount.scale() > MAX_MONEY_SCALE
                || amount.compareTo(new BigDecimal("1000000000000")) > 0) {
            throw new IllegalArgumentException("invalid_amount");
        }
    }

    private static void validateContributionCount(int contributions) {
        if (contributions != 1 && contributions != 10) {
            throw new IllegalArgumentException("invalid_contribution_count");
        }
    }

    private static void validateOrder(Material material, int amount, BigDecimal reward) {
        if (material == null || !material.isItem() || material.isAir() || amount < 1 || amount > 2304) {
            throw new IllegalArgumentException("invalid_order");
        }
        validateAmount(reward);
    }

    private BigDecimal decimalConfig(String path, String fallback) {
        try {
            BigDecimal value = new BigDecimal(config.getString(path, fallback));
            return value.signum() < 0 ? BigDecimal.ZERO : value;
        } catch (NumberFormatException ignored) {
            return new BigDecimal(fallback);
        }
    }
}
