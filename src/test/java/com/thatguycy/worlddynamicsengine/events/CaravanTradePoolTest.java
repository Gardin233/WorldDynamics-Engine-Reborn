package com.thatguycy.worlddynamicsengine.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.util.List;
import java.util.Random;
import org.bukkit.Material;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

/**
 * 验证 {@code CaravanTradePool} 的预期行为及关键边界条件。
 */
class CaravanTradePoolTest {
    @BeforeAll
    static void startMockServer() {
        MockBukkit.mock();
    }

    @AfterAll
    static void stopMockServer() {
        MockBukkit.unmock();
    }

    @Test
    void defaultPoolHasEightIronForOneEmeraldTrade() {
        FileConfiguration config = YamlConfiguration.loadConfiguration(
                new File("src/main/resources/config/events/town-events/caravan.yml"));
        List<MerchantRecipe> defaultPool = CaravanTradePool.load(
                config.getConfigurationSection("caravan.custom-trades"));

        assertEquals(3, config.getInt("caravan.custom-trades.maximum-offers"));
        assertEquals(1, defaultPool.size());
        assertEquals(Material.EMERALD, defaultPool.getFirst().getResult().getType());
        assertEquals(1, defaultPool.getFirst().getResult().getAmount());
        assertEquals(Material.IRON_INGOT, defaultPool.getFirst().getIngredients().getFirst().getType());
        assertEquals(8, defaultPool.getFirst().getIngredients().getFirst().getAmount());
    }

    @Test
    void serializesCustomRecipesWithBothCostsAndReloadsThem() throws InvalidConfigurationException {
        MerchantRecipe recipe = recipe(Material.DIAMOND, Material.EMERALD, 5,
                Material.GOLD_INGOT, 2);
        YamlConfiguration config = new YamlConfiguration();
        config.set("caravan.custom-trades.entries", CaravanTradePool.serialize(List.of(recipe)));

        YamlConfiguration restored = new YamlConfiguration();
        restored.loadFromString(config.saveToString());
        List<MerchantRecipe> loaded = CaravanTradePool.load(
                restored.getConfigurationSection("caravan.custom-trades"));

        assertEquals(1, loaded.size());
        assertEquals(Material.EMERALD, loaded.getFirst().getIngredients().getFirst().getType());
        assertEquals(5, loaded.getFirst().getIngredients().getFirst().getAmount());
        assertEquals(Material.GOLD_INGOT, loaded.getFirst().getIngredients().get(1).getType());
        assertEquals(2, loaded.getFirst().getIngredients().get(1).getAmount());
        assertEquals(new ItemStack(Material.DIAMOND, 2), loaded.getFirst().getResult());
    }

    @Test
    void appendsRandomCustomOffersWithoutReplacingVanillaOffers() {
        MerchantRecipe vanilla = recipe(Material.EMERALD, Material.PAPER, 3, null, 0);
        List<MerchantRecipe> pool = List.of(
                recipe(Material.DIAMOND, Material.EMERALD, 1, null, 0),
                recipe(Material.GOLD_INGOT, Material.EMERALD, 2, null, 0),
                recipe(Material.IRON_INGOT, Material.EMERALD, 4, null, 0));

        List<MerchantRecipe> combined = CaravanTradePool.appendRandom(
                List.of(vanilla), pool, 2, new Random(17L));

        assertEquals(3, combined.size());
        assertEquals(Material.EMERALD, combined.getFirst().getResult().getType());
        assertEquals(Material.PAPER, combined.getFirst().getIngredients().getFirst().getType());
        assertEquals(3, combined.getFirst().getIngredients().getFirst().getAmount());
        assertTrue(combined.subList(1, combined.size()).stream()
                .allMatch(recipe -> pool.stream().anyMatch(custom ->
                        custom.getResult().getType() == recipe.getResult().getType())));
        assertEquals(2, combined.subList(1, combined.size()).stream()
                .map(recipe -> recipe.getResult().getType()).distinct().count());
    }

    private static MerchantRecipe recipe(Material result, Material firstCost, int firstAmount,
                                         Material secondCost, int secondAmount) {
        MerchantRecipe recipe = new MerchantRecipe(new ItemStack(result, 2), 12, 0, false);
        List<ItemStack> ingredients = new java.util.ArrayList<>();
        ingredients.add(new ItemStack(firstCost, firstAmount));
        if (secondCost != null) {
            ingredients.add(new ItemStack(secondCost, secondAmount));
        }
        recipe.setIngredients(ingredients);
        return recipe;
    }
}
