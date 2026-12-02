package com.thatguycy.worlddynamicsengine.manager.event;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;

/** Reads, writes, and samples the administrator-defined caravan trade pool. */
final class CaravanTradePool {
    private CaravanTradePool() {
    }

    static List<MerchantRecipe> load(ConfigurationSection section) {
        if (section == null) {
            return List.of();
        }
        List<MerchantRecipe> recipes = new ArrayList<>();
        for (Map<?, ?> entry : section.getMapList("entries")) {
            Object rawResult = entry.get("result");
            if (!(rawResult instanceof ItemStack result)
                    || result.getType().isAir() || result.getAmount() <= 0) {
                continue;
            }

            Object rawIngredients = entry.get("ingredients");
            if (!(rawIngredients instanceof List<?> ingredientList)
                    || ingredientList.isEmpty() || ingredientList.size() > 2) {
                continue;
            }
            List<ItemStack> ingredients = new ArrayList<>(ingredientList.size());
            for (Object ingredient : ingredientList) {
                if (!(ingredient instanceof ItemStack item)
                        || item.getType().isAir() || item.getAmount() <= 0) {
                    ingredients.clear();
                    break;
                }
                ingredients.add(item.clone());
            }
            if (ingredients.isEmpty()) {
                continue;
            }

            int maxUses = Math.max(1, Math.min(1000, number(entry.get("max-uses"), 12)));
            MerchantRecipe recipe = new MerchantRecipe(result.clone(), maxUses, 0, false);
            recipe.setIngredients(ingredients);
            recipes.add(recipe);
        }
        return List.copyOf(recipes);
    }

    static List<Map<String, Object>> serialize(List<MerchantRecipe> recipes) {
        List<Map<String, Object>> entries = new ArrayList<>(recipes.size());
        for (MerchantRecipe recipe : recipes) {
            if (recipe == null || recipe.getResult() == null || recipe.getResult().getType().isAir()
                    || recipe.getIngredients().isEmpty() || recipe.getIngredients().size() > 2
                    || recipe.getIngredients().stream().anyMatch(item -> item == null
                    || item.getType().isAir() || item.getAmount() <= 0)) {
                throw new IllegalArgumentException("Invalid caravan trade recipe.");
            }
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("result", recipe.getResult().clone());
            entry.put("ingredients", recipe.getIngredients().stream().map(ItemStack::clone).toList());
            entry.put("max-uses", Math.max(1, Math.min(1000, recipe.getMaxUses())));
            entries.add(entry);
        }
        return List.copyOf(entries);
    }

    static List<MerchantRecipe> appendRandom(List<MerchantRecipe> vanilla,
                                             List<MerchantRecipe> pool,
                                             int maximumOffers, Random random) {
        List<MerchantRecipe> combined = new ArrayList<>();
        if (vanilla != null) {
            vanilla.stream().filter(java.util.Objects::nonNull)
                    .map(MerchantRecipe::new).forEach(combined::add);
        }
        if (pool == null || pool.isEmpty() || maximumOffers <= 0) {
            return List.copyOf(combined);
        }

        List<MerchantRecipe> remaining = new ArrayList<>(pool);
        int offers = Math.min(maximumOffers, remaining.size());
        Random source = random == null ? new Random() : random;
        for (int index = 0; index < offers; index++) {
            MerchantRecipe selected = remaining.remove(source.nextInt(remaining.size()));
            combined.add(new MerchantRecipe(selected));
        }
        return List.copyOf(combined);
    }

    private static int number(Object value, int fallback) {
        return value instanceof Number number ? number.intValue() : fallback;
    }
}
