package com.thatguycy.worlddynamicsengine.manager.organization;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class TradeShopDiscountTest {
    @Test
    void validatesConfiguredDiscountRange() {
        assertTrue(OrgManager.isValidTradeShopDiscountPercent(0D));
        assertTrue(OrgManager.isValidTradeShopDiscountPercent(95D));
        assertFalse(OrgManager.isValidTradeShopDiscountPercent(-0.01D));
        assertFalse(OrgManager.isValidTradeShopDiscountPercent(95.01D));
        assertFalse(OrgManager.isValidTradeShopDiscountPercent(Double.NaN));
    }

    @Test
    void appliesDiscountToTheSettledTotalWithoutAddingCurrency() {
        assertEquals(75D, OrgManager.applyTradeShopDiscount(100D, 0.25D), 0.000001D);
        assertEquals(5D, OrgManager.applyTradeShopDiscount(100D, 1D), 0.000001D);
        assertEquals(100D, OrgManager.applyTradeShopDiscount(100D, -0.5D), 0.000001D);
    }

    @Test
    void usesStrictMajorityToApproveAndHalfToReject() {
        assertEquals(OrgManager.TradeShopDiscountVoteStatus.RECORDED,
                OrgManager.evaluateTradeShopDiscountVote(50D, 0D, 100D));
        assertEquals(OrgManager.TradeShopDiscountVoteStatus.APPROVED,
                OrgManager.evaluateTradeShopDiscountVote(50.01D, 0D, 100D));
        assertEquals(OrgManager.TradeShopDiscountVoteStatus.REJECTED,
                OrgManager.evaluateTradeShopDiscountVote(0D, 50D, 100D));
        assertEquals(OrgManager.TradeShopDiscountVoteStatus.NO_VOTING_WEIGHT,
                OrgManager.evaluateTradeShopDiscountVote(0D, 0D, 0D));
    }
}
