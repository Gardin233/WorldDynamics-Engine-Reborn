package com.thatguycy.worlddynamicsengine.tools.listener;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thatguycy.worlddynamicsengine.tools.ToolsConfiguration;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

class VillagerEnchantmentTradeListenerTest {
    @Test
    void replacesBlockedBookWithAnotherTradeableEnchantmentAndKeepsTradeTerms() {
        boolean startedServer = Bukkit.getServer() == null;
        if (startedServer) MockBukkit.mock();
        try {
            Enchantment mending = enchantment("mending");
            Enchantment sharpness = enchantment("sharpness");
            MerchantRecipe original = mendingRecipe(mending);

            MerchantRecipe replacement = VillagerEnchantmentTradeListener.replaceBlockedTrade(
                    original, List.of(sharpness), Set.of("minecraft:mending"),
                    Set.of(), new Random(4));

            assertNotNull(replacement);
            assertEquals(1, replacement.getResult().getItemMeta() instanceof EnchantmentStorageMeta meta
                    ? meta.getStoredEnchants().size() : 0);
            EnchantmentStorageMeta resultMeta =
                    (EnchantmentStorageMeta) replacement.getResult().getItemMeta();
            assertFalse(resultMeta.hasStoredEnchant(mending));
            assertTrue(resultMeta.hasStoredEnchant(sharpness));
            assertEquals(original.getIngredients(), replacement.getIngredients());
            assertEquals(original.getUses(), replacement.getUses());
            assertEquals(original.getMaxUses(), replacement.getMaxUses());
            assertEquals(original.getVillagerExperience(), replacement.getVillagerExperience());
            assertEquals(original.getDemand(), replacement.getDemand());
            assertEquals(original.getSpecialPrice(), replacement.getSpecialPrice());
            assertEquals(original.getPriceMultiplier(), replacement.getPriceMultiplier());
            assertEquals(original.hasExperienceReward(), replacement.hasExperienceReward());
            assertEquals(original.shouldIgnoreDiscounts(), replacement.shouldIgnoreDiscounts());
        } finally {
            if (startedServer) MockBukkit.unmock();
        }
    }

    @Test
    void removesBlockedOfferWhenNoAlternativeEnchantmentExists() {
        boolean startedServer = Bukkit.getServer() == null;
        if (startedServer) MockBukkit.mock();
        try {
            Enchantment mending = enchantment("mending");
            MerchantRecipe original = mendingRecipe(mending);

            MerchantRecipe replacement = VillagerEnchantmentTradeListener.replaceBlockedTrade(
                    original, List.of(mending), Set.of("minecraft:mending"),
                    Set.of(), new Random(1));

            assertNull(replacement);
        } finally {
            if (startedServer) MockBukkit.unmock();
        }
    }

    private static Enchantment enchantment(String key) {
        Enchantment enchantment = Registry.ENCHANTMENT.get(NamespacedKey.minecraft(key));
        assertNotNull(enchantment);
        return enchantment;
    }

    private static MerchantRecipe mendingRecipe(Enchantment mending) {
        ItemStack result = new ItemStack(Material.ENCHANTED_BOOK);
        EnchantmentStorageMeta meta = (EnchantmentStorageMeta) result.getItemMeta();
        meta.addStoredEnchant(mending, 1, true);
        result.setItemMeta(meta);

        MerchantRecipe recipe = new MerchantRecipe(result, 0, 12, false);
        recipe.setIngredients(List.of(new ItemStack(Material.EMERALD, 24),
                new ItemStack(Material.BOOK)));
        recipe.setUses(2);
        recipe.setVillagerExperience(5);
        recipe.setExperienceReward(true);
        recipe.setPriceMultiplier(0.2F);
        recipe.setDemand(3);
        recipe.setSpecialPrice(1);
        recipe.setIgnoreDiscounts(true);
        return recipe;
    }
}
