package com.thatguycy.worlddynamicsengine.manager.ideology.mood;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.FoodProperties;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

class MentalCollapseBingeFoodTest {
    private boolean startedMockServer;

    @BeforeEach
    void startMockServerIfNeeded() {
        startedMockServer = Bukkit.getServer() == null;
        if (startedMockServer) MockBukkit.mock();
    }

    @AfterEach
    void stopMockServerIfStarted() {
        if (startedMockServer) MockBukkit.unmock();
    }

    @Test
    void bingeFoodRequiresBothNutritionAndSaturation() {
        assertTrue(MentalCollapseManager.isBingeFood(1, 0.1F));
        assertFalse(MentalCollapseManager.isBingeFood(0, 1.0F));
        assertFalse(MentalCollapseManager.isBingeFood(4, 0F));
        assertFalse(MentalCollapseManager.isBingeFood(-1, -1F));
    }

    @Test
    void identifiesFoodsFromPaperItemMetadata() {
        assertTrue(MentalCollapseManager.isBingeFood(new ItemStack(Material.APPLE)));
        assertFalse(MentalCollapseManager.isBingeFood(new ItemStack(Material.STICK)));

        ItemStack customFood = new ItemStack(Material.STICK);
        customFood.setData(DataComponentTypes.FOOD,
                FoodProperties.food().nutrition(4).saturation(2.0F).build());
        assertTrue(MentalCollapseManager.isBingeFood(customFood));

        ItemStack noSaturationFood = new ItemStack(Material.APPLE);
        noSaturationFood.setData(DataComponentTypes.FOOD,
                FoodProperties.food().nutrition(4).saturation(0F).build());
        assertFalse(MentalCollapseManager.isBingeFood(noSaturationFood));
    }

}
