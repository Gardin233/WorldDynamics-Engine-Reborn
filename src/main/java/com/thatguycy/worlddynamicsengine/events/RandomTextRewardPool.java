package com.thatguycy.worlddynamicsengine.events;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;

/** 抽取随机文本事件选项中的货币和物品奖励。 */
final class RandomTextRewardPool {
    private static final Set<Material> NON_SURVIVAL_ITEMS = EnumSet.of(
            Material.BEDROCK,
            Material.BARRIER,
            Material.CHAIN_COMMAND_BLOCK,
            Material.COMMAND_BLOCK,
            Material.COMMAND_BLOCK_MINECART,
            Material.DEBUG_STICK,
            Material.END_GATEWAY,
            Material.END_PORTAL_FRAME,
            Material.JIGSAW,
            Material.KNOWLEDGE_BOOK,
            Material.LIGHT,
            Material.REPEATING_COMMAND_BLOCK,
            Material.SPAWNER,
            Material.STRUCTURE_BLOCK,
            Material.STRUCTURE_VOID);

    private RandomTextRewardPool() {
    }

    static Reward roll(ConfigurationSection rewards, Plugin plugin, Random random) {
        return rollSingle(rewards, plugin, "mixed", random);
    }

    static Reward rollSingle(ConfigurationSection rewards, Plugin plugin,
                             String configuredType, Random random) {
        Random source = random == null ? new Random() : random;
        String type = configuredType == null ? "mixed" : configuredType.trim().toLowerCase(Locale.ROOT);
        if ("random".equals(type)) {
            type = switch (source.nextInt(3)) {
                case 0 -> "money";
                case 1 -> "items";
                default -> "mixed";
            };
        } else if (!"money".equals(type) && !"items".equals(type) && !"mixed".equals(type)) {
            type = "mixed";
        }

        BigDecimal rolledMoney = "items".equals(type) ? BigDecimal.ZERO : rollMoney(rewards, source);
        List<ItemStack> items = "money".equals(type) ? List.of() : configuredItemPool(rewards, plugin);
        ItemStack item = items.isEmpty() ? null : items.get(source.nextInt(items.size())).clone();
        return new Reward(rolledMoney, item == null ? List.of() : List.of(item));
    }

    static List<Choice> rollThreeChoices(ConfigurationSection rewards, Plugin plugin, Random random) {
        Random source = random == null ? new Random() : random;
        List<ItemStack> itemPool = configuredItemPool(rewards, plugin);
        List<Choice> choices = new ArrayList<>(3);
        for (int index = 0; index < 3; index++) {
            Category category = Category.values()[source.nextInt(Category.values().length)];
            Reward reward = switch (category) {
                case ITEMS -> new Reward(BigDecimal.ZERO, rollItems(itemPool, 5, 3, source));
                case MONEY -> new Reward(rollCappedMoney(100, source), List.of());
                case MIXED -> new Reward(rollCappedMoney(50, source), rollItems(itemPool, 3, 2, source));
            };
            choices.add(new Choice(category, reward));
        }
        return List.copyOf(choices);
    }

    private static List<ItemStack> configuredItemPool(ConfigurationSection rewards, Plugin plugin) {
        ConfigurationSection itemConfig = rewards == null ? null : rewards.getConfigurationSection("items");
        List<ItemStack> items = itemPool(itemConfig);
        if (itemConfig != null) {
            for (String configuredMaterial : itemConfig.getStringList("additional-materials")) {
                Material material = Material.matchMaterial(configuredMaterial);
                if (material != null && material.isItem() && !material.isAir()) {
                    addMaterial(items, material);
                }
            }
            // CraftEngine 物品始终加入许可名单，不受过滤模式限制。
            for (String itemId : itemConfig.getStringList("craft-engine-items")) {
                ItemStack customItem = createCraftEngineItem(plugin, itemId);
                if (customItem != null) {
                    items.add(customItem);
                }
            }
        }
        return items;
    }

    private static List<ItemStack> rollItems(List<ItemStack> pool, int maximumTotal,
                                              int maximumTypes, Random random) {
        Map<Material, ItemStack> byMaterial = new LinkedHashMap<>();
        for (ItemStack item : pool) {
            byMaterial.putIfAbsent(item.getType(), item);
        }
        List<ItemStack> candidates = new ArrayList<>(byMaterial.values());
        Collections.shuffle(candidates, random);
        int typeCount = Math.min(1 + random.nextInt(maximumTypes), candidates.size());
        if (typeCount == 0) {
            return List.of();
        }

        List<ItemStack> selected = new ArrayList<>(candidates.subList(0, typeCount));
        int total = typeCount + random.nextInt(maximumTotal - typeCount + 1);
        int[] amounts = new int[typeCount];
        java.util.Arrays.fill(amounts, 1);
        for (int remaining = total - typeCount; remaining > 0; remaining--) {
            List<Integer> expandable = new ArrayList<>();
            for (int index = 0; index < typeCount; index++) {
                if (amounts[index] < selected.get(index).getType().getMaxStackSize()) {
                    expandable.add(index);
                }
            }
            if (expandable.isEmpty()) {
                break;
            }
            amounts[expandable.get(random.nextInt(expandable.size()))]++;
        }

        List<ItemStack> result = new ArrayList<>(typeCount);
        for (int index = 0; index < typeCount; index++) {
            ItemStack stack = selected.get(index).clone();
            stack.setAmount(amounts[index]);
            result.add(stack);
        }
        return List.copyOf(result);
    }

    private static BigDecimal rollCappedMoney(int maximum, Random random) {
        return BigDecimal.valueOf(1L + random.nextInt(maximum * 100), 2);
    }

    static String configuredCurrency(ConfigurationSection rewards, String defaultCurrency) {
        String configured = rewards == null ? null : rewards.getString("money.currency");
        if (configured == null || configured.isBlank()
                || "default".equalsIgnoreCase(configured.trim())) {
            return defaultCurrency == null ? "" : defaultCurrency.trim();
        }
        return configured.trim();
    }

    static BigDecimal rollMoney(ConfigurationSection rewards, Random random) {
        Random source = random == null ? new Random() : random;
        ConfigurationSection money = rewards == null ? null : rewards.getConfigurationSection("money");
        double minimum = finiteNonNegative(money == null ? 0.0D : money.getDouble("minimum", 0.0D));
        double maximum = finiteNonNegative(money == null ? minimum : money.getDouble("maximum", minimum));
        if (minimum > maximum) {
            double swap = minimum;
            minimum = maximum;
            maximum = swap;
        }
        double amount = minimum == maximum
                ? minimum : minimum + source.nextDouble() * (maximum - minimum);
        return BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP);
    }

    private static List<ItemStack> itemPool(ConfigurationSection itemConfig) {
        String mode = itemConfig == null ? "blacklist" : itemConfig.getString("filter-mode", "blacklist");
        List<String> entries = itemConfig == null ? List.of() : itemConfig.getStringList("filter-materials");
        if ("whitelist".equalsIgnoreCase(mode == null ? "" : mode.trim())) {
            List<ItemStack> items = new ArrayList<>();
            for (String entry : entries) {
                if (entry != null && (entry.indexOf('*') >= 0 || entry.indexOf('?') >= 0)) {
                    for (Material material : Material.values()) {
                        if (material.isItem() && !material.isAir() && material.getMaxStackSize() > 0
                                && matchesFilter(material, entry)) {
                            addMaterial(items, material);
                        }
                    }
                } else {
                    Material material = Material.matchMaterial(entry);
                    if (material != null) {
                        addMaterial(items, material);
                    }
                }
            }
            return items;
        }

        List<ItemStack> items = vanillaItems();
        if (!entries.isEmpty()) {
            items.removeIf(item -> matchesAnyFilter(item.getType(), entries));
        }
        return items;
    }

    static boolean matchesFilter(Material material, String filter) {
        if (material == null || filter == null || filter.isBlank()) {
            return false;
        }
        String normalized = filter.trim().toUpperCase(Locale.ROOT);
        Material exactMatch = Material.matchMaterial(normalized);
        if (exactMatch != null) {
            return exactMatch == material;
        }
        return matchesPattern(material.name(), normalized);
    }

    static boolean matchesPattern(String value, String pattern) {
        if (value == null || value.isBlank() || pattern == null || pattern.isBlank()) {
            return false;
        }
        String normalizedValue = value.trim().toUpperCase(Locale.ROOT);
        String normalizedPattern = pattern.trim().toUpperCase(Locale.ROOT);
        if (normalizedValue.equals(normalizedPattern)) {
            return true;
        }
        if (normalizedPattern.indexOf('*') < 0 && normalizedPattern.indexOf('?') < 0) {
            return false;
        }
        return matchesGlob(normalizedValue, normalizedPattern);
    }

    private static boolean matchesAnyFilter(Material material, List<String> filters) {
        for (String filter : filters) {
            if (matchesFilter(material, filter)) {
                return true;
            }
        }
        return false;
    }

    private static boolean matchesGlob(String value, String pattern) {
        int valueIndex = 0;
        int patternIndex = 0;
        int lastStar = -1;
        int starMatchIndex = 0;
        while (valueIndex < value.length()) {
            if (patternIndex < pattern.length()
                    && (pattern.charAt(patternIndex) == '?'
                    || pattern.charAt(patternIndex) == value.charAt(valueIndex))) {
                valueIndex++;
                patternIndex++;
            } else if (patternIndex < pattern.length() && pattern.charAt(patternIndex) == '*') {
                lastStar = patternIndex++;
                starMatchIndex = valueIndex;
            } else if (lastStar >= 0) {
                patternIndex = lastStar + 1;
                valueIndex = ++starMatchIndex;
            } else {
                return false;
            }
        }
        while (patternIndex < pattern.length() && pattern.charAt(patternIndex) == '*') {
            patternIndex++;
        }
        return patternIndex == pattern.length();
    }

    private static List<ItemStack> vanillaItems() {
        List<ItemStack> items = new ArrayList<>();
        for (Material material : Material.values()) {
            if (material.isItem() && !material.isAir()
                    && material.getMaxStackSize() > 0 && !NON_SURVIVAL_ITEMS.contains(material)) {
                items.add(new ItemStack(material));
            }
        }
        return items;
    }

    private static void addMaterial(List<ItemStack> items, Material material) {
        if (items.stream().noneMatch(item -> item.getType() == material)) {
            items.add(new ItemStack(material));
        }
    }

    private static ItemStack createCraftEngineItem(Plugin plugin, String itemId) {
        if (plugin == null || itemId == null || itemId.isBlank()) {
            return null;
        }
        Plugin craftEngine = plugin.getServer().getPluginManager().getPlugin("CraftEngine");
        if (craftEngine == null || !craftEngine.isEnabled()) {
            return null;
        }
        try {
            Class<?> itemsApi = Class.forName(
                    "net.momirealms.craftengine.bukkit.api.CraftEngineItems",
                    true, craftEngine.getClass().getClassLoader());
            Method byId = itemsApi.getMethod("byId", String.class);
            Object definition = byId.invoke(null, itemId.trim());
            if (definition == null) {
                return null;
            }
            Method build = definition.getClass().getMethod("buildBukkitItem", org.bukkit.entity.Player.class);
            Object result = build.invoke(definition, new Object[] {null});
            return result instanceof ItemStack stack ? stack.clone() : null;
        } catch (ReflectiveOperationException | LinkageError exception) {
            plugin.getLogger().warning("Could not create configured CraftEngine reward '"
                    + itemId + "': " + exception.getMessage());
            return null;
        }
    }

    private static double finiteNonNegative(double value) {
        return Double.isFinite(value) ? Math.max(0.0D, value) : 0.0D;
    }

    /**
     * 定义随机文本奖励中物品所属的类别。
     */
    enum Category {
        ITEMS,
        MONEY,
        MIXED
    }

    /**
     * 封装一次奖励抽取结果中的选项和权重。
     */
    record Choice(Category category, Reward reward) {
    }

    /**
     * 保存单项货币或物品奖励的完整数据。
     */
    record Reward(BigDecimal money, List<ItemStack> items, String weaponText) {
        Reward {
            money = money == null ? BigDecimal.ZERO : money.max(BigDecimal.ZERO)
                    .setScale(2, RoundingMode.HALF_UP);
            items = items == null ? List.of()
                    : items.stream().filter(item -> item != null && !item.getType().isAir())
                    .map(ItemStack::clone).toList();
            weaponText = weaponText == null ? "" : weaponText.trim();
        }

        Reward(BigDecimal money, List<ItemStack> items) {
            this(money, items, "");
        }

        Reward(BigDecimal money, ItemStack item) {
            this(money, item == null ? List.of() : List.of(item), "");
        }

        @Override
        public List<ItemStack> items() {
            return items.stream().map(ItemStack::clone).toList();
        }

        ItemStack item() {
            return items.isEmpty() ? null : items.get(0).clone();
        }

        String itemName() {
            if (items.isEmpty()) {
                return "无";
            }
            List<String> names = new ArrayList<>();
            for (ItemStack item : items) {
                ItemMeta meta = item.getItemMeta();
                String name;
                if (meta != null && meta.hasDisplayName() && !meta.getDisplayName().isBlank()) {
                    name = meta.getDisplayName();
                } else {
                    name = RandomTextItemText.translatableName(item.getType().translationKey());
                }
                names.add(item.getAmount() + "x " + name);
            }
            String itemNames = String.join(", ", names);
            return weaponText.isBlank() ? itemNames : itemNames + " - " + weaponText;
        }
    }
}
