package com.thatguycy.worlddynamicsengine.integration.quickshop;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.manager.organization.OrgManager;
import com.palmergames.bukkit.towny.TownyUniverse;
import com.palmergames.bukkit.towny.object.Resident;
import com.palmergames.bukkit.towny.object.Town;
import com.ghostchu.quickshop.api.event.economy.ShopPurchaseEvent;
import java.util.UUID;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

/** Applies a shared trade-alliance rate to QuickShop's transaction total before settlement. */
public final class QuickShopTradeAllianceDiscountListener implements Listener {
    private final WorldDynamicsEngine plugin;

    public QuickShopTradeAllianceDiscountListener(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onShopPurchase(ShopPurchaseEvent event) {
        if (!event.getShop().isSelling()) return;

        UUID buyerUuid = event.getPurchaser().getUniqueIdIfRealPlayer().orElse(null);
        UUID ownerUuid = event.getShop().getOwner().getUniqueIdIfRealPlayer().orElse(null);
        if (buyerUuid == null || ownerUuid == null || buyerUuid.equals(ownerUuid)) return;

        String buyerNation = getNationName(buyerUuid);
        String ownerNation = getNationName(ownerUuid);
        double discountRate = plugin.getOrgManager()
                .getSharedTradeAllianceShopDiscountRate(buyerNation, ownerNation);
        if (discountRate <= 0D || !Double.isFinite(event.getTotal()) || event.getTotal() <= 0D) {
            return;
        }

        event.setTotal(OrgManager.applyTradeShopDiscount(event.getTotal(), discountRate));
    }

    private String getNationName(UUID playerUuid) {
        try {
            Resident resident = TownyUniverse.getInstance().getResident(playerUuid);
            if (resident == null || !resident.hasTown()) return null;
            Town town = resident.getTownOrNull();
            var nation = town == null ? null : town.getNationOrNull();
            return nation == null ? null : nation.getName();
        } catch (Exception ignored) {
            return null;
        }
    }
}
