package com.thatguycy.worlddynamicsengine.manager.ideology.governance;

import com.palmergames.bukkit.towny.TownyAPI;
import com.palmergames.bukkit.towny.object.Resident;
import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.manager.governance.ResidentManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.mood.MoodManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.religion.ReligionManager;
import com.thatguycy.worlddynamicsengine.manager.storage.DataStorageManager;
import com.thatguycy.worlddynamicsengine.model.WDEChurch;
import com.thatguycy.worlddynamicsengine.model.WDEreligion;
import com.thatguycy.worlddynamicsengine.model.WDEresident;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerItemBreakEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/** Guaranteed, treasury-funded cultural actions and consecrated-item mood effects. */
public final class IdeologyActionManager implements Listener {
    private static final String RELIGIONS_CATEGORY = "religions";
    private static final String CHURCHES_CATEGORY = "ideology_churches";
    private static final String RESIDENTS_CATEGORY = "residents";
    private static final String RELIC_MOOD_PREFIX = "culture_relic|";
    private static final String RELIC_MOOD_SOURCE = RELIC_MOOD_PREFIX + "held";
    private static final Set<String> EXCOMMUNICATION_MEMES =
            Set.of("collectivist", "loyalty", "proselytizer");
    private static final long MAX_BLESSING_MINUTES = 365L * 24L * 60L;

    public record ActionResult(String action, String ideologyName, String targetName,
                              String relicItemName, String treasuryName, BigDecimal cost,
                              int moodChange, int durationMinutes) {}

    private record Funding(WDEreligion ideology, WDEChurch church) {
        String treasuryName() {
            return church == null ? ideology.getReligionName() : church.getChurchName();
        }
    }

    private record ActionTransaction(WDEreligion ideology, Map<UUID, WDEChurch> churches) {}

    private final WorldDynamicsEngine plugin;
    private final DataStorageManager storage;
    private final ReligionManager religions;
    private final ResidentManager residents;
    private final IdeologyChurchManager churches;
    private final MoodManager moods;
    private final NamespacedKey relicKey;
    private final Set<UUID> pendingRefreshes = new LinkedHashSet<>();

    public IdeologyActionManager(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
        storage = plugin.getDataStorageManager();
        religions = plugin.getReligionManager();
        residents = plugin.getResidentManager();
        churches = plugin.getIdeologyChurchManager();
        moods = plugin.getMoodManager();
        relicKey = new NamespacedKey(plugin, "consecrated_relic");
    }

    public ActionResult consecrate(Player actor) {
        requireActionsEnabled();
        Funding funding = resolveFunding(actor);
        ItemStack held = actor.getInventory().getItemInMainHand();
        if (held == null || held.getType().isAir()) fail("religion_action_item_required");

        ItemStack consecrated = held.clone();
        ItemMeta meta = consecrated.getItemMeta();
        if (meta == null) fail("religion_action_item_invalid");
        var data = meta.getPersistentDataContainer();
        if (data.has(relicKey, PersistentDataType.STRING)) {
            fail("religion_action_already_consecrated");
        }
        String relicId = funding.ideology().getIdeologyUuid() + "|" + UUID.randomUUID();
        data.set(relicKey, PersistentDataType.STRING, relicId);
        List<String> lore = meta.hasLore() && meta.getLore() != null
                ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
        lore.add(ChatColor.GOLD + plugin.formatLocaleMessage(
                "religion_action_relic_lore", funding.ideology().getReligionName()));
        meta.setLore(lore);
        consecrated.setItemMeta(meta);

        BigDecimal cost = configuredCost("actions.consecrate.cost");
        ActionTransaction transaction = preparePayment(actor, funding, cost);
        persist(transaction, List.of());
        actor.getInventory().setItemInMainHand(consecrated);
        refreshPlayer(actor);
        return new ActionResult("consecrate", funding.ideology().getReligionName(), "",
                held.getType().name(), funding.treasuryName(), cost,
                Math.max(0, config().getInt("actions.consecrate.heldMoodBonus", 8)), 0);
    }

    public ActionResult bless(Player actor, String targetToken) {
        requireActionsEnabled();
        Funding funding = resolveFunding(actor);
        WDEresident target = resolveResident(targetToken);
        if (target == null) fail("religion_action_player_not_found");

        int moodChange = Math.max(1, Math.min(100,
                config().getInt("actions.bless.moodBonus", 8)));
        int durationMinutes = Math.max(1, Math.min((int) MAX_BLESSING_MINUTES,
                config().getInt("actions.bless.durationMinutes", 60)));
        long now = System.currentTimeMillis();
        long durationMillis = Math.multiplyExact((long) durationMinutes, TimeUnit.MINUTES.toMillis(1));
        WDEresident updatedTarget = copy(target);
        updatedTarget.addMoodChange("culture_action|blessing|" + UUID.randomUUID(),
                moodChange, Math.addExact(now, durationMillis));

        BigDecimal cost = configuredCost("actions.bless.cost");
        ActionTransaction transaction = preparePayment(actor, funding, cost);
        persist(transaction, List.of(updatedTarget));
        return new ActionResult("bless", funding.ideology().getReligionName(), target.getUsername(),
                "", funding.treasuryName(), cost, moodChange, durationMinutes);
    }

    public ActionResult excommunicate(Player actor, String targetToken) {
        return excommunicate(actor, targetToken, null);
    }

    public ActionResult excommunicate(Player actor, String targetToken, String expectedIdeologyName) {
        requireActionsEnabled();
        Funding funding = resolveFunding(actor);
        WDEreligion ideology = funding.ideology();
        if (expectedIdeologyName != null
                && !ideology.getReligionName().equalsIgnoreCase(expectedIdeologyName.trim())) {
            fail("religion_action_wrong_ideology");
        }
        WDEresident target = resolveResident(targetToken);
        if (target == null) fail("religion_action_player_not_found");
        if (!ideology.getReligionName().equalsIgnoreCase(target.getReligionName())) {
            fail("religion_action_target_not_follower");
        }
        if (ideology.getPontiffUuid().equals(target.getUserUUID())
                || isActiveChurchHead(ideology, target.getUserUUID())) {
            fail("religion_action_target_is_leader");
        }
        if (ideology.isPlayerExcommunicated(target.getUserUUID())) {
            fail("religion_action_target_already_excommunicated");
        }

        BigDecimal cost = configuredCost("actions.excommunicate.cost");
        ActionTransaction transaction = preparePayment(actor, funding, cost);
        WDEreligion updatedIdeology = transaction.ideology();
        updatedIdeology.excommunicatePlayer(target.getUserUUID(), target.getUsername());

        WDEresident updatedTarget = copy(target);
        updatedTarget.setReligionName("None");
        updatedTarget.setReligionChosen(true);
        updatedTarget.setBetrayedReligionName("");
        List<WDEresident> changedResidents = new ArrayList<>();
        changedResidents.add(updatedTarget);

        WDEChurch targetChurch = churches.getActiveChurchForResident(target, ideology);
        if (targetChurch != null) {
            WDEChurch updatedChurch = transaction.churches()
                    .computeIfAbsent(targetChurch.getChurchUuid(), ignored -> copy(targetChurch));
            updatedChurch.removeMember(target.getUserUUID(), System.currentTimeMillis());
        }

        int moodPenalty = receivesExcommunicationMood(
                religions.getConfiguredMemes(ideology.getMemes()),
                config().getStringList("actions.excommunicate.affectedMemes"))
                ? excommunicationMoodPenalty() : 0;
        changedResidents.addAll(prepareExcommunicationMoodChanges(
                ideology, target.getUserUUID(), moodPenalty));
        persist(transaction, changedResidents);
        religions.onResidentIdeologyChanged(target.getUserUUID());
        churches.onResidentIdeologyChanged(target.getUserUUID());
        religions.reconcileExcommunicationMoodEffects(updatedIdeology);
        return new ActionResult("excommunicate", ideology.getReligionName(), target.getUsername(),
                "", funding.treasuryName(), cost, moodPenalty, 0);
    }

    public static boolean receivesExcommunicationMood(Collection<String> memeIds) {
        return receivesExcommunicationMood(memeIds, EXCOMMUNICATION_MEMES);
    }

    private static boolean receivesExcommunicationMood(Collection<String> memeIds,
                                                       Collection<String> configuredMemeIds) {
        if (memeIds == null) return false;
        Set<String> normalizedConfigured = new LinkedHashSet<>();
        if (configuredMemeIds != null) {
            configuredMemeIds.stream().filter(java.util.Objects::nonNull)
                    .map(id -> id.trim().toLowerCase(Locale.ROOT))
                    .forEach(normalizedConfigured::add);
        }
        if (normalizedConfigured.isEmpty()) normalizedConfigured.addAll(EXCOMMUNICATION_MEMES);
        return memeIds.stream().filter(java.util.Objects::nonNull)
                .map(id -> id.trim().toLowerCase(Locale.ROOT))
                .anyMatch(normalizedConfigured::contains);
    }

    private List<WDEresident> prepareExcommunicationMoodChanges(
            WDEreligion ideology, UUID excommunicatedUuid, int penalty) {
        List<WDEresident> changed = new ArrayList<>();
        if (penalty >= 0 || !receivesExcommunicationMood(
                religions.getConfiguredMemes(ideology.getMemes()),
                config().getStringList("actions.excommunicate.affectedMemes"))) {
            return changed;
        }
        String prefix = excommunicationMoodPrefix(ideology.getIdeologyUuid(), excommunicatedUuid);
        String source = prefix + "follower";
        for (WDEresident resident : residents.getAllResidents()) {
            if (resident.getUserUUID().equals(excommunicatedUuid)
                    || !ideology.getReligionName().equalsIgnoreCase(resident.getReligionName())
                    || ideology.isPlayerExcommunicated(resident.getUserUUID())
                    || isMoodExempt(resident.getUserUUID())) {
                continue;
            }
            WDEresident updated = copy(resident);
            if (updated.replacePersistentMoodChanges(prefix, source, penalty)) changed.add(updated);
        }
        return changed;
    }

    private Funding resolveFunding(Player actor) {
        if (actor == null) fail("common_only_players");
        WDEreligion ledIdeology = religions.getLedIdeology(actor.getUniqueId());
        if (ledIdeology != null && ledIdeology.getPontiffUuid().equals(actor.getUniqueId())) {
            return new Funding(ledIdeology, null);
        }

        List<Funding> churchFundings = new ArrayList<>();
        for (WDEreligion ideology : religions.getAllReligions()) {
            for (WDEChurch church : churches.getChurches(ideology.getReligionName())) {
                if (church.isActive() && actor.getUniqueId().equals(church.getHeadUuid())
                        && isEligibleChurchHead(actor, ideology, church)) {
                    if (church.isSanctioned(System.currentTimeMillis())) {
                        fail("religion_action_church_sanctioned");
                    }
                    churchFundings.add(new Funding(ideology, church));
                }
            }
        }
        if (churchFundings.size() == 1) return churchFundings.getFirst();
        if (churchFundings.size() > 1) fail("religion_action_multiple_churches");
        fail("religion_action_leader_only");
        throw new IllegalStateException("Unreachable");
    }

    private boolean isEligibleChurchHead(Player actor, WDEreligion ideology, WDEChurch church) {
        WDEresident resident = residents.getResident(actor.getUniqueId());
        return resident != null
                && ideology.getGovernanceMode() == WDEreligion.GovernanceMode.SYNODAL
                && ideology.getReligionName().equalsIgnoreCase(resident.getReligionName())
                && church.isMember(actor.getUniqueId())
                && church.getChurchUuid().equals(resident.getChurchUuid())
                && !ideology.isPlayerExcommunicated(actor.getUniqueId());
    }

    private boolean isActiveChurchHead(WDEreligion ideology, UUID playerUuid) {
        return churches.getChurches(ideology.getReligionName()).stream()
                .anyMatch(church -> church.isActive() && playerUuid.equals(church.getHeadUuid()));
    }

    private ActionTransaction preparePayment(Player actor, Funding funding, BigDecimal cost) {
        if (plugin.getIdeologyTreasuryManager() == null
                || !plugin.getIdeologyTreasuryManager().treasuryEnabled()) {
            fail("religion_action_treasury_disabled");
        }
        if (funding.church() == null
                && funding.ideology().getTreasuryBalance().compareTo(cost) < 0
                || funding.church() != null
                && funding.church().getTreasuryBalance().compareTo(cost) < 0) {
            fail("religion_action_treasury_insufficient");
        }

        WDEreligion updatedIdeology = copy(funding.ideology());
        Map<UUID, WDEChurch> updatedChurches = new LinkedHashMap<>();
        if (funding.church() == null) {
            updatedIdeology.debitGovernanceFee(cost);
        } else {
            WDEChurch updatedChurch = copy(funding.church());
            updatedChurch.debitTreasury(cost, UUID.randomUUID(), actor.getUniqueId().toString(),
                    System.currentTimeMillis());
            updatedChurches.put(updatedChurch.getChurchUuid(), updatedChurch);
        }
        return new ActionTransaction(updatedIdeology, updatedChurches);
    }

    private void persist(ActionTransaction transaction, Collection<WDEresident> changedResidents) {
        List<DataStorageManager.EntityWrite> writes = new ArrayList<>();
        writes.add(write(RELIGIONS_CATEGORY, religionKey(transaction.ideology()), transaction.ideology()));
        for (WDEChurch church : transaction.churches().values()) {
            writes.add(write(CHURCHES_CATEGORY, church.getChurchUuid().toString(), church));
        }
        if (changedResidents != null) {
            for (WDEresident resident : changedResidents) {
                writes.add(write(RESIDENTS_CATEGORY, resident.getUserUUID().toString(), resident));
            }
        }
        try {
            storage.saveEntities(writes);
        } catch (RuntimeException exception) {
            throw new IllegalStateException("religion_action_storage_failed", exception);
        }

        religions.publishPersistedReligion(transaction.ideology());
        for (WDEChurch church : transaction.churches().values()) {
            churches.publishPersistedChurch(church);
        }
        residents.publishResidents(changedResidents);
        var history = plugin.getIdeologyHistoryManager();
        if (history != null) {
            history.observeIdeology(transaction.ideology());
            transaction.churches().values().forEach(history::observeChurch);
        }
        var goldenBulls = plugin.getGoldenBullManager();
        if (goldenBulls != null) goldenBulls.refreshReligion(transaction.ideology());
    }

    private WDEresident resolveResident(String token) {
        if (token == null || token.isBlank()) return null;
        String query = token.trim();
        try {
            WDEresident byUuid = residents.getResident(UUID.fromString(query));
            if (byUuid != null) return byUuid;
        } catch (IllegalArgumentException ignored) {
            // Resolve by Towny resident name below.
        }
        Resident townyResident = TownyAPI.getInstance().getResident(query);
        if (townyResident == null) return null;
        return residents.getResident(townyResident.getUUID());
    }

    private BigDecimal configuredCost(String path) {
        BigDecimal cost;
        try {
            cost = new BigDecimal(config().getString(path, "250.00"));
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("religion_action_invalid_config", exception);
        }
        if (cost.signum() <= 0 || cost.scale() > 8
                || cost.compareTo(WDEreligion.MAX_FIXED_TITHE) > 0) {
            fail("religion_action_invalid_config");
        }
        return cost;
    }

    private int excommunicationMoodPenalty() {
        long configured = config().getInt("actions.excommunicate.memberMoodPenalty", -8);
        return -(int) Math.min(100L, Math.abs(configured));
    }

    private void requireActionsEnabled() {
        if (!plugin.religionEnabled || !config().getBoolean("actions.enabled", true)) {
            fail("religion_action_disabled");
        }
    }

    private FileConfiguration config() {
        return plugin.getIdeologyConfig();
    }

    private WDEresident copy(WDEresident resident) {
        return WDEresident.deserialize(resident.serialize());
    }

    private WDEreligion copy(WDEreligion ideology) {
        return WDEreligion.deserialize(ideology.serialize());
    }

    private WDEChurch copy(WDEChurch church) {
        return WDEChurch.deserialize(church.serialize());
    }

    private DataStorageManager.EntityWrite write(String category, String key,
            org.bukkit.configuration.serialization.ConfigurationSerializable value) {
        return new DataStorageManager.EntityWrite(category, key, value);
    }

    private String religionKey(WDEreligion religion) {
        return religion.getReligionName().toLowerCase(Locale.ROOT);
    }

    private String excommunicationMoodPrefix(UUID ideologyUuid, UUID targetUuid) {
        return "excommunication|" + ideologyUuid + "|" + targetUuid + "|";
    }

    private boolean isMoodExempt(UUID residentUuid) {
        Player player = Bukkit.getPlayer(residentUuid);
        return player != null
                ? moods.isMoodExempt(player)
                : Bukkit.getOfflinePlayer(residentUuid).isOp();
    }

    private void scheduleRefresh(Player player) {
        UUID uuid = player.getUniqueId();
        if (!pendingRefreshes.add(uuid)) return;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            pendingRefreshes.remove(uuid);
            if (player.isOnline()) refreshPlayer(player);
        });
    }

    private void refreshPlayer(Player player) {
        if (player == null || !player.isOnline()) return;
        boolean hasRelicInInventory = plugin.religionEnabled
                && hasConsecratedRelicInInventory(player.getInventory());
        int moodBonus = Math.max(0, Math.min(100,
                config().getInt("actions.consecrate.heldMoodBonus", 8)));
        moods.replacePersistentMoodModifier(player.getUniqueId(), RELIC_MOOD_PREFIX,
                hasRelicInInventory && moodBonus > 0 ? RELIC_MOOD_SOURCE : null,
                hasRelicInInventory ? moodBonus : 0);
    }

    /** Checks all carried inventory, not only the selected hotbar slot. */
    private boolean hasConsecratedRelicInInventory(PlayerInventory inventory) {
        for (ItemStack item : inventory.getStorageContents()) {
            if (isActiveRelic(item)) return true;
        }
        for (ItemStack item : inventory.getArmorContents()) {
            if (isActiveRelic(item)) return true;
        }
        return isActiveRelic(inventory.getItemInOffHand());
    }

    private boolean isActiveRelic(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta()) return false;
        String stored = item.getItemMeta().getPersistentDataContainer()
                .get(relicKey, PersistentDataType.STRING);
        if (stored == null) return false;
        int separator = stored.indexOf('|');
        if (separator <= 0 || separator == stored.length() - 1) return false;
        try {
            UUID ideologyUuid = UUID.fromString(stored.substring(0, separator));
            UUID.fromString(stored.substring(separator + 1));
            return religions.getReligion(ideologyUuid) != null;
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    private static void fail(String key) {
        throw new IllegalArgumentException(key);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player) scheduleRefresh(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getWhoClicked() instanceof Player player) scheduleRefresh(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        scheduleRefresh(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player) scheduleRefresh(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onItemBreak(PlayerItemBreakEvent event) {
        scheduleRefresh(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onItemConsume(PlayerItemConsumeEvent event) {
        scheduleRefresh(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSwapHands(PlayerSwapHandItemsEvent event) {
        scheduleRefresh(event.getPlayer());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        scheduleRefresh(event.getPlayer());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        scheduleRefresh(event.getEntity());
    }
}
