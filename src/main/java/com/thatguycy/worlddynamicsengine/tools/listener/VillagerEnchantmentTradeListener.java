package com.thatguycy.worlddynamicsengine.tools.listener;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.tools.ToolsConfiguration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import org.bukkit.Material;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.VillagerAcquireTradeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;

/** Replaces librarian offers containing configured enchantments with other tradeable books. */
public final class VillagerEnchantmentTradeListener implements Listener {
    private static final String ENABLED_PATH = "villager-enchantment-trades.enabled";
    private static final String BLOCKED_PATH = "villager-enchantment-trades.blocked-enchantments";

    private final WorldDynamicsEngine plugin;

    public VillagerEnchantmentTradeListener(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onVillagerAcquireTrade(VillagerAcquireTradeEvent event) {
        if (!(event.getEntity() instanceof Villager villager)) return;
        var config = plugin.getToolsYamlConfig();
        if (config == null || !config.getBoolean(ENABLED_PATH, true)) return;

        Set<String> blocked = new HashSet<>();
        for (String enchantment : config.getStringList(BLOCKED_PATH)) {
            String normalized = ToolsConfiguration.normalizeEnchantmentId(enchantment);
            if (!normalized.isBlank()) blocked.add(normalized);
        }
        if (blocked.isEmpty()) return;

        MerchantRecipe original = event.getRecipe();
        if (!hasBlockedEnchantment(original, blocked)) return;

        Set<String> alreadyOffered = collectOtherOfferedEnchantments(
                villager.getRecipes(), original);
        List<Enchantment> pool = Registry.ENCHANTMENT.stream()
                .filter(Enchantment::isTradeable)
                .toList();
        MerchantRecipe replacement = replaceBlockedTrade(
                original, pool, blocked, alreadyOffered, ThreadLocalRandom.current());
        if (replacement == null) {
            event.setCancelled(true);
        } else {
            event.setRecipe(replacement);
        }
    }

    static MerchantRecipe replaceBlockedTrade(MerchantRecipe original,
                                               Collection<Enchantment> pool,
                                               Set<String> blockedEnchantments,
                                               Set<String> alreadyOffered,
                                               Random random) {
        if (!hasBlockedEnchantment(original, blockedEnchantments)) return original;
        if (pool == null || pool.isEmpty()) return null;

        List<Enchantment> candidates = eligibleCandidates(
                pool, blockedEnchantments, alreadyOffered);
        if (candidates.isEmpty()) {
            candidates = eligibleCandidates(pool, blockedEnchantments, Set.of());
        }
        if (candidates.isEmpty()) return null;

        Random source = random == null ? ThreadLocalRandom.current() : random;
        Enchantment replacement = candidates.get(source.nextInt(candidates.size()));
        ItemStack result = createReplacementBook(
                original.getResult(), replacement, source);
        if (result == null) return null;

        MerchantRecipe recipe = new MerchantRecipe(result, original.getUses(),
                original.getMaxUses(), original.hasExperienceReward(),
                original.getVillagerExperience(), original.getPriceMultiplier(),
                original.getDemand(), original.getSpecialPrice(),
                original.shouldIgnoreDiscounts());
        recipe.setIngredients(original.getIngredients().stream()
                .map(ItemStack::clone).toList());
        return recipe;
    }

    static boolean hasBlockedEnchantment(MerchantRecipe recipe, Set<String> blockedEnchantments) {
        if (recipe == null || recipe.getResult() == null
                || recipe.getResult().getType() != Material.ENCHANTED_BOOK
                || blockedEnchantments == null || blockedEnchantments.isEmpty()) {
            return false;
        }
        ItemMeta meta = recipe.getResult().getItemMeta();
        return meta instanceof EnchantmentStorageMeta bookMeta
                && bookMeta.getStoredEnchants().keySet().stream().anyMatch(enchantment ->
                blockedEnchantments.contains(ToolsConfiguration.normalizeEnchantmentId(
                        enchantment.getKey().toString())));
    }

    private static List<Enchantment> eligibleCandidates(Collection<Enchantment> pool,
                                                         Set<String> blocked,
                                                         Set<String> alreadyOffered) {
        return pool.stream().filter(enchantment -> enchantment != null
                        && enchantment.isTradeable()
                        && !blocked.contains(enchantment.getKey().toString().toLowerCase(Locale.ROOT))
                        && !alreadyOffered.contains(enchantment.getKey().toString().toLowerCase(Locale.ROOT)))
                .toList();
    }

    private static Set<String> collectOtherOfferedEnchantments(List<MerchantRecipe> recipes,
                                                                MerchantRecipe current) {
        Set<String> offered = new HashSet<>();
        if (recipes == null) return offered;
        for (MerchantRecipe recipe : recipes) {
            if (recipe == current || recipe == null || recipe.getResult() == null
                    || recipe.getResult().getType() != Material.ENCHANTED_BOOK) {
                continue;
            }
            ItemMeta meta = recipe.getResult().getItemMeta();
            if (!(meta instanceof EnchantmentStorageMeta bookMeta)) continue;
            bookMeta.getStoredEnchants().keySet().forEach(enchantment ->
                    offered.add(ToolsConfiguration.normalizeEnchantmentId(
                            enchantment.getKey().toString())));
        }
        return offered;
    }

    private static ItemStack createReplacementBook(ItemStack original,
                                                   Enchantment replacement,
                                                   Random random) {
        if (original == null || original.getType() != Material.ENCHANTED_BOOK
                || replacement == null) {
            return null;
        }
        ItemStack result = original.clone();
        ItemMeta rawMeta = result.getItemMeta();
        if (!(rawMeta instanceof EnchantmentStorageMeta bookMeta)) return null;
        for (Enchantment enchantment : new ArrayList<>(bookMeta.getStoredEnchants().keySet())) {
            bookMeta.removeStoredEnchant(enchantment);
        }
        int minimumLevel = Math.max(1, replacement.getStartLevel());
        int maximumLevel = Math.max(minimumLevel, replacement.getMaxLevel());
        int level = minimumLevel + random.nextInt(maximumLevel - minimumLevel + 1);
        bookMeta.addStoredEnchant(replacement, level, true);
        result.setItemMeta(bookMeta);
        return result;
    }
}
