package com.thatguycy.worlddynamicsengine.manager.ideology.inspiration;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;

final class LoyaltyTradeRefund {
    private LoyaltyTradeRefund() {
    }

    static List<ItemStack> calculate(MerchantRecipe trade) {
        if (trade == null) return List.of();
        List<ItemStack> ingredients = trade.getIngredients();
        List<ItemStack> refund = new ArrayList<>(ingredients.size());
        for (int index = 0; index < ingredients.size(); index++) {
            ItemStack paid = index == 0 ? trade.getAdjustedIngredient1() : ingredients.get(index);
            if (paid == null || paid.getType() == Material.AIR) continue;
            int amount = halfAmount(paid.getAmount());
            if (amount <= 0) continue;
            ItemStack returned = paid.clone();
            returned.setAmount(amount);
            refund.add(returned);
        }
        return List.copyOf(refund);
    }

    static int halfAmount(int paidAmount) {
        return Math.max(0, paidAmount) / 2;
    }
}
