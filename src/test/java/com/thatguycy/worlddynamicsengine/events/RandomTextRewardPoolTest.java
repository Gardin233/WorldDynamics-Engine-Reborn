package com.thatguycy.worlddynamicsengine.events;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.List;
import java.util.Random;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TranslatableComponent;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

/**
 * 验证 {@code RandomTextRewardPool} 的预期行为及关键边界条件。
 */
class RandomTextRewardPoolTest {
    @BeforeAll
    static void startMockServer() {
        MockBukkit.mock();
    }

    @Test
    void rewardItemNamesRemainClientLocalizedTranslatableComponents() {
        RandomTextRewardPool.Reward reward = new RandomTextRewardPool.Reward(
                BigDecimal.ZERO, new org.bukkit.inventory.ItemStack(Material.DIAMOND, 3));

        String encodedName = reward.itemName();
        Component rendered = RandomTextItemText.component(encodedName);

        assertTrue(rendered.children().stream()
                .filter(TranslatableComponent.class::isInstance)
                .map(TranslatableComponent.class::cast)
                .anyMatch(component -> Material.DIAMOND.translationKey().equals(component.key())));
        assertFalse(encodedName.contains("Diamond"));
    }

    @AfterAll
    static void stopMockServer() {
        MockBukkit.unmock();
    }

    @Test
    void rewardCurrencyCanBeConfiguredOrFallsBackToTheEconomyDefault() {
        YamlConfiguration config = new YamlConfiguration();
        ConfigurationSection rewards = config.createSection("rewards");

        assertEquals("coins", RandomTextRewardPool.configuredCurrency(rewards, "coins"));

        config.set("rewards.money.currency", "silver");
        assertEquals("silver", RandomTextRewardPool.configuredCurrency(rewards, "coins"));

        config.set("rewards.money.currency", "default");
        assertEquals("coins", RandomTextRewardPool.configuredCurrency(rewards, "coins"));
    }

    @Test
    void roundsConfiguredCurrencyToTwoDecimalPlaces() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("rewards.money.minimum", 123.456D);
        config.set("rewards.money.maximum", 123.456D);
        ConfigurationSection rewards = config.getConfigurationSection("rewards");

        BigDecimal money = RandomTextRewardPool.rollMoney(rewards, new Random(11L));

        assertEquals(new BigDecimal("123.46"), money);
    }

    @Test
    void moneyRollIsDeterministicAndBounded() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("rewards.money.minimum", 100.0D);
        config.set("rewards.money.maximum", 200.0D);
        ConfigurationSection rewards = config.getConfigurationSection("rewards");
        BigDecimal first = RandomTextRewardPool.rollMoney(rewards, new Random(42L));
        BigDecimal repeated = RandomTextRewardPool.rollMoney(rewards, new Random(42L));

        assertEquals(first, repeated);
        assertTrue(first.compareTo(new BigDecimal("100.00")) >= 0);
        assertTrue(first.compareTo(new BigDecimal("200.00")) <= 0);
    }

    @Test
    void singleRewardSupportsMoneyItemsAndMixedTypes() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("rewards.money.minimum", 25.0D);
        config.set("rewards.money.maximum", 25.0D);
        config.set("rewards.items.filter-mode", "whitelist");
        config.set("rewards.items.filter-materials", List.of("DIAMOND"));
        ConfigurationSection rewards = config.getConfigurationSection("rewards");

        RandomTextRewardPool.Reward money = RandomTextRewardPool.rollSingle(
                rewards, null, "money", new Random(7L));
        RandomTextRewardPool.Reward items = RandomTextRewardPool.rollSingle(
                rewards, null, "items", new Random(7L));
        RandomTextRewardPool.Reward mixed = RandomTextRewardPool.rollSingle(
                rewards, null, "mixed", new Random(7L));

        assertEquals(new BigDecimal("25.00"), money.money());
        assertTrue(money.items().isEmpty());
        assertEquals(BigDecimal.ZERO.setScale(2), items.money());
        assertEquals(1, items.items().size());
        assertTrue(mixed.money().compareTo(BigDecimal.ZERO) > 0);
        assertEquals(1, mixed.items().size());
    }

    @Test
    void randomSingleRewardCanRollEachType() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("rewards.money.minimum", 25.0D);
        config.set("rewards.money.maximum", 25.0D);
        config.set("rewards.items.filter-mode", "whitelist");
        config.set("rewards.items.filter-materials", List.of("DIAMOND"));
        ConfigurationSection rewards = config.getConfigurationSection("rewards");
        boolean moneyOnly = false;
        boolean itemsOnly = false;
        boolean mixed = false;

        for (long seed = 0; seed < 100; seed++) {
            RandomTextRewardPool.Reward reward = RandomTextRewardPool.rollSingle(
                    rewards, null, "random", new Random(seed));
            moneyOnly |= reward.money().signum() > 0 && reward.items().isEmpty();
            itemsOnly |= reward.money().signum() == 0 && !reward.items().isEmpty();
            mixed |= reward.money().signum() > 0 && !reward.items().isEmpty();
        }

        assertTrue(moneyOnly);
        assertTrue(itemsOnly);
        assertTrue(mixed);
    }

    @Test
    void materialFilterSupportsCaseInsensitiveWildcards() {
        assertTrue(RandomTextRewardPool.matchesFilter(Material.CREEPER_SPAWN_EGG, "*_SPAWN_EGG"));
        assertTrue(RandomTextRewardPool.matchesFilter(Material.OAK_LOG, "OAK_LO?"));
        assertTrue(RandomTextRewardPool.matchesFilter(Material.CREEPER_SPAWN_EGG, "*_spawn_egg"));
        assertFalse(RandomTextRewardPool.matchesFilter(Material.DIAMOND, "*_SPAWN_EGG"));
    }

    @Test
    void threeChoiceRewardsRespectTypeAndAmountCaps() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("rewards.items.filter-mode", "whitelist");
        config.set("rewards.items.filter-materials",
                List.of("DIAMOND", "IRON_INGOT", "GOLD_INGOT", "EMERALD"));
        ConfigurationSection rewards = config.getConfigurationSection("rewards");

        for (long seed = 0; seed < 500; seed++) {
            List<RandomTextRewardPool.Choice> choices = RandomTextRewardPool.rollThreeChoices(
                    rewards, null, new Random(seed));
            assertEquals(3, choices.size());
            for (RandomTextRewardPool.Choice choice : choices) {
                RandomTextRewardPool.Reward reward = choice.reward();
                int typeLimit = choice.category() == RandomTextRewardPool.Category.MIXED ? 2 : 3;
                int quantityLimit = choice.category() == RandomTextRewardPool.Category.MIXED ? 3 : 5;
                if (choice.category() == RandomTextRewardPool.Category.MONEY) {
                    assertTrue(reward.money().signum() > 0);
                    assertTrue(reward.money().compareTo(new BigDecimal("100.00")) <= 0);
                    assertTrue(reward.items().isEmpty());
                    continue;
                }
                int totalItems = reward.items().stream().mapToInt(item -> item.getAmount()).sum();
                assertTrue(reward.items().size() >= 1);
                assertTrue(reward.items().size() <= typeLimit);
                assertTrue(totalItems <= quantityLimit);
                if (choice.category() == RandomTextRewardPool.Category.MIXED) {
                    assertTrue(reward.money().signum() > 0);
                    assertTrue(reward.money().compareTo(new BigDecimal("50.00")) <= 0);
                } else {
                    assertEquals(BigDecimal.ZERO.setScale(2), reward.money());
                }
                assertEquals(reward.items().size(),
                        (int) reward.items().stream().map(item -> item.getType()).distinct().count());
            }
        }
    }

    @Test
    void threeChoiceCategoriesCanRepeat() {
        YamlConfiguration config = new YamlConfiguration();
        config.set("rewards.items.filter-mode", "whitelist");
        config.set("rewards.items.filter-materials", List.of("DIAMOND", "IRON_INGOT", "GOLD_INGOT"));
        ConfigurationSection rewards = config.getConfigurationSection("rewards");

        boolean repeatedCategoryFound = false;
        for (long seed = 0; seed < 100 && !repeatedCategoryFound; seed++) {
            List<RandomTextRewardPool.Choice> choices = RandomTextRewardPool.rollThreeChoices(
                    rewards, null, new Random(seed));
            repeatedCategoryFound = choices.stream().map(RandomTextRewardPool.Choice::category)
                    .distinct().count() < choices.size();
        }

        assertTrue(repeatedCategoryFound);
    }
}
