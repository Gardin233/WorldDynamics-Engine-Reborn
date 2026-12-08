package com.thatguycy.worlddynamicsengine.manager.ideology.inspiration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thatguycy.worlddynamicsengine.model.WDEresident;
import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

class LoyaltyTradeRefundTest {
    private boolean startedMockServer;

    @AfterEach
    void tearDown() {
        if (startedMockServer) {
            MockBukkit.unmock();
            startedMockServer = false;
        }
    }

    @Test
    void dehumanizedResidentsCanReceiveOtherInspirationsButNotTaming() {
        WDEresident resident = new WDEresident(UUID.randomUUID(), "Player");
        resident.setDehumanized(true);

        assertFalse(InspirationManager.canReceiveInspiration(
                resident, InspirationManager.ANIMAL_TAMING));
        assertTrue(InspirationManager.canReceiveInspiration(
                resident, InspirationManager.ARROW_ARMOR_PIERCING));
    }

    @Test
    void configuredInspirationDurationsAreCappedAtTenMinutes() {
        assertEquals(1, InspirationManager.clampDurationMinutes(0));
        assertEquals(7, InspirationManager.clampDurationMinutes(7));
        assertEquals(10, InspirationManager.clampDurationMinutes(10));
        assertEquals(10, InspirationManager.clampDurationMinutes(99));
    }

    @Test
    void halvesPaidItemCountsRoundingDown() {
        assertEquals(0, LoyaltyTradeRefund.halfAmount(0));
        assertEquals(0, LoyaltyTradeRefund.halfAmount(1));
        assertEquals(1, LoyaltyTradeRefund.halfAmount(2));
        assertEquals(1, LoyaltyTradeRefund.halfAmount(3));
        assertEquals(2, LoyaltyTradeRefund.halfAmount(5));
        assertEquals(0, LoyaltyTradeRefund.halfAmount(-1));
    }

    @Test
    void returnsHalfOfEachTradeIngredient() {
        startedMockServer = Bukkit.getServer() == null;
        if (startedMockServer) MockBukkit.mock();
        MerchantRecipe trade = new MerchantRecipe(new ItemStack(Material.BREAD), 4);
        trade.setIngredients(List.of(
                new ItemStack(Material.EMERALD, 5),
                new ItemStack(Material.WHEAT, 3)));

        List<ItemStack> refund = LoyaltyTradeRefund.calculate(trade);

        assertEquals(List.of(2, 1), refund.stream().map(ItemStack::getAmount).toList());
        assertEquals(List.of(Material.EMERALD, Material.WHEAT),
                refund.stream().map(ItemStack::getType).toList());
    }
}
