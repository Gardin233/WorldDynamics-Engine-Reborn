package com.thatguycy.worlddynamicsengine.listener.towny;

import com.palmergames.bukkit.towny.event.economy.TownyPreTransactionEvent;
import com.palmergames.bukkit.towny.event.NewDayEvent;
import com.palmergames.bukkit.towny.event.SpawnEvent;
import com.palmergames.bukkit.towny.TownyAPI;
import com.palmergames.bukkit.towny.event.time.dailytaxes.NewDayTaxAndUpkeepPreCollectionEvent;
import com.palmergames.bukkit.towny.event.town.toggle.TownToggleNeutralEvent;
import com.palmergames.bukkit.towny.object.economy.Account;
import com.palmergames.bukkit.towny.object.economy.transaction.Transaction;
import com.palmergames.bukkit.towny.object.Town;
import com.thatguycy.worlddynamicsengine.manager.economy.EconomyBridge;
import com.thatguycy.worlddynamicsengine.manager.governance.TownManager;
import com.thatguycy.worlddynamicsengine.manager.organization.OrgManager;
import com.thatguycy.worlddynamicsengine.model.WDEorg;
import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import java.math.BigDecimal;
import java.util.List;
import java.util.Random;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

/**
 * 衔接 Towny 与玩家战斗事件，处理有效击杀计分和防守方复活冻结等战争联动。
 */
public class TownyEventListener implements Listener {

    private final WorldDynamicsEngine plugin;
    private final OrgManager orgManager;
    private final EconomyBridge economyBridge;
    private final Random random = new Random();
    private boolean residentTaxCollectionActive = false;
    private boolean handlingResidentTaxOverride = false;

    public TownyEventListener(WorldDynamicsEngine plugin, OrgManager orgManager, EconomyBridge economyBridge) {
        this.plugin = plugin;
        this.orgManager = orgManager;
        this.economyBridge = economyBridge;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTownySpawn(SpawnEvent event) {
        Town town = TownyAPI.getInstance().getTown(event.getPlayer());
        var nation = town == null ? null : town.getNationOrNull();
        if (town == null || !(town.hasActiveWar() || plugin.getWarManager().isTownInActiveWar(town.getName())
                || nation != null && plugin.getWarManager().isNationInActiveWar(nation.getName()))) return;
        event.setCancelled(true);
        event.setCancelMessage(plugin.getLocaleMessage("war_towny_spawn_blocked"));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onTaxCollectionStart(NewDayTaxAndUpkeepPreCollectionEvent event) {
        TownManager townManager = plugin.getTownManager();
        for (var town : townManager.getAllTowns()) {
            Town townyTown = com.palmergames.bukkit.towny.TownyAPI.getInstance().getTown(town.getTownName());
            if (townyTown != null) {
                townManager.syncTownTaxPolicy(townyTown);
            }
        }
        townManager.saveTowns();
        residentTaxCollectionActive = true;
        Bukkit.getScheduler().runTask(plugin, () -> residentTaxCollectionActive = false);
    }

    @EventHandler
    public void onTownyNewDay(NewDayEvent event) {
        residentTaxCollectionActive = false;

        List<WDEorg> orgs = orgManager.getAllOrganizations();
        for (WDEorg org : orgs) {
            double percentageChange = random.nextDouble(-0.1D, 0.3D);
            double modifier = 1 + percentageChange;
            double newBalance = org.getBalance() * modifier;
            orgManager.updateBalance(org, newBalance);
        }

        plugin.getWarManager().processPeaceTreatyTributes(plugin.getNationManager());
        orgManager.saveOrganizations();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTownyResidentTax(TownyPreTransactionEvent event) {
        if (!residentTaxCollectionActive || handlingResidentTaxOverride) {
            return;
        }

        Transaction transaction = event.getTransaction();
        if (transaction == null || transaction.getAmount() <= 0 || !transaction.hasSenderAccount() || !transaction.hasReceiverAccount()) {
            return;
        }

        Account sendingAccount = transaction.getSendingAccount();
        Account receivingAccount = transaction.getReceivingAccount();
        if (sendingAccount == null || receivingAccount == null || !sendingAccount.isPlayerAccount()) {
            return;
        }
        if (!(receivingAccount.getEconomyHandler() instanceof Town town)) {
            return;
        }
        if (town.isTaxPercentage()) {
            event.setCancelled(true);
            town.setTaxPercentage(false);
            town.setTaxes(0D);
            try {
                town.save();
            } catch (Exception e) {
                plugin.getLogger().warning("Failed to clear legacy proportional resident tax for "
                        + town.getName() + ": " + e.getMessage());
            }
            return;
        }
        if (economyBridge == null || !economyBridge.hasModernEconomy()
                || !plugin.getConfig().getBoolean("economy.townyResidentTaxOverride.enabled", true)) {
            return;
        }

        TownManager townManager = plugin.getTownManager();
        String senderPlayerName = resolvePlayerName(sendingAccount);
        if (townManager != null && senderPlayerName != null && townManager.isConscriptTaxExempt(town.getName(), senderPlayerName)) {
            event.setCancelled(true);
            return;
        }

        event.setCancelled(true);

        BigDecimal requestedDefault = BigDecimal.valueOf(transaction.getAmount()).max(BigDecimal.ZERO);
        handlingResidentTaxOverride = true;
        try {
            EconomyBridge.CollectionResult result = economyBridge.collectMaximumAsDefault(
                    sendingAccount.getUUID(),
                    resolveWorldName(sendingAccount),
                    requestedDefault,
                    plugin.getCurrencyExchangeRates().keySet()
            );

            if (!result.collectedAnything()) {
                return;
            }

            receivingAccount.deposit(result.collectedDefault().doubleValue(), "WorldDynamicsEngine resident multi-currency tax");
            town.save();

            if (plugin.getConfig().getBoolean("economy.townyResidentTaxOverride.logPartialCollection", true)
                    && result.collectedDefault().compareTo(requestedDefault) < 0) {
                plugin.getLogger().info("Collected partial resident tax for town " + town.getName()
                        + ": requested " + economyBridge.format(requestedDefault)
                        + ", collected " + economyBridge.format(result.collectedDefault()) + ".");
            }
        } finally {
            handlingResidentTaxOverride = false;
        }
    }

    private String resolveWorldName(Account sendingAccount) {
        try {
            return sendingAccount.getWorld() != null ? sendingAccount.getWorld().getName() : "";
        } catch (Exception ignored) {
            return "";
        }
    }

    private String resolvePlayerName(Account sendingAccount) {
        try {
            if (sendingAccount.getUUID() == null) {
                return null;
            }
            com.palmergames.bukkit.towny.object.Resident resident = com.palmergames.bukkit.towny.TownyAPI.getInstance().getResident(sendingAccount.getUUID());
            return resident != null ? resident.getName() : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        Player killer = victim.getKiller();
        if (killer == null || killer.equals(victim)) {
            return;
        }
        if (plugin.getGuildManager() != null) {
            plugin.getGuildManager().forceLeaveOutlawedGuildAfterNationKill(killer, victim);
        }
        plugin.getWarManager().recordUnifiedWarKill(killer, victim);
    }

    @EventHandler
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        if (!plugin.getWarManager().isWarDefender(event.getPlayer())) {
            return;
        }

        plugin.getWarManager().registerRespawnLock(event.getPlayer().getUniqueId());
        event.getPlayer().sendMessage(plugin.formatLocaleMessage(plugin.userLang, "war_defender_respawn_locked",
                plugin.getWarManager().getIndependenceWarRespawnLockSeconds()));
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        if (!plugin.getWarManager().isRespawnLocked(event.getPlayer().getUniqueId()) || event.getTo() == null) {
            return;
        }

        if (event.getFrom().getX() != event.getTo().getX()
                || event.getFrom().getY() != event.getTo().getY()
                || event.getFrom().getZ() != event.getTo().getZ()) {
            event.setTo(event.getFrom());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTownToggleNeutral(TownToggleNeutralEvent event) {
        if (plugin.isRegularTownWarParticipationAllowed() || event.getFutureState()) {
            return;
        }

        event.setCancelled(true);
        if (event.getSender() != null) {
            event.getSender().sendMessage(plugin.formatLocaleMessage("town_regular_war_disabled"));
        }
    }

    private boolean isPlayerTownNeutral(Player player) {
        var resident = com.palmergames.bukkit.towny.TownyAPI.getInstance().getResident(player);
        return resident != null && resident.hasTown() && resident.getTownOrNull() != null
                && resident.getTownOrNull().isNeutral();
    }

    private String resolvePlayerNationName(Player player) {
        try {
            com.palmergames.bukkit.towny.object.Resident resident = com.palmergames.bukkit.towny.TownyAPI.getInstance().getResident(player);
            if (resident == null || !resident.hasTown()) {
                return null;
            }

            Town town = resident.getTown();
            if (!town.hasNation()) {
                return null;
            }
            return town.getNation().getName();
        } catch (Exception ignored) {
            return null;
        }
    }
}
