package com.thatguycy.worlddynamicsengine.events;

import com.palmergames.bukkit.towny.object.Resident;
import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.api.event.RandomEventContext;
import com.thatguycy.worlddynamicsengine.manager.economy.EconomyBridge;
import com.thatguycy.worlddynamicsengine.ideology.mood.DoctrineMoodEntry;
import com.thatguycy.worlddynamicsengine.model.WDEresident;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** 向城镇镇长提出原版食物、矿物或货币请求。 */
final class ChildrenRequestTextEvent extends RandomTextEvent {
    private static final String CONFIG_PATH = "random-text-events.children-request";
    private static final String KINDNESS_DOCTRINE = "gardin233:wder/kindness";
    private static final List<String> DEFAULT_MINERALS = List.of(
            "COAL", "CHARCOAL", "RAW_COPPER", "RAW_IRON", "RAW_GOLD",
            "COPPER_INGOT", "IRON_INGOT", "GOLD_INGOT", "DIAMOND", "EMERALD",
            "LAPIS_LAZULI", "REDSTONE", "QUARTZ", "AMETHYST_SHARD",
            "NETHERITE_SCRAP", "NETHERITE_INGOT");

    private final Map<UUID, Request> requests = new HashMap<>();

    ChildrenRequestTextEvent(WorldDynamicsEngine plugin) {
        super(plugin, "children_request", CONFIG_PATH, true, false);
    }

    @Override
    protected boolean canOffer(RandomEventContext context) {
        return !availableRequests().isEmpty();
    }

    @Override
    protected String dialogTitle(String personName, RandomEventContext context) {
        return message("title")
                .replace("%name%", personName)
                .replace("%town%", context.townName());
    }

    @Override
    protected String dialogBody(String personName, String generatedText,
                                String rewardSummary, String rewardMoney, String rewardItem,
                                RandomEventContext context) {
        Request request = requestFor(context);
        String requested = request == null ? "§c暂无可用请求" : request.description();
        return message("body")
                .replace("%name%", personName)
                .replace("%town%", context.townName())
                .replace("%story%", generatedText)
                .replace("%request%", requested);
    }

    @Override
    protected boolean onAccepted(RandomEventContext context) {
        return false;
    }

    @Override
    protected boolean onAccepted(RandomEventContext context, Player actor) {
        Request request = requests.get(context.eventId());
        if (request == null || actor == null || !actor.isOnline() || !pay(actor, request)) {
            return false;
        }
        applyTownKindnessMood(context, true);
        actor.sendMessage(message("accepted").replace("%request%", request.description()));
        return true;
    }

    @Override
    protected void onAcceptanceFailed(RandomEventContext context, Player actor) {
        Request request = requests.get(context.eventId());
        actor.sendMessage(message("cannot-pay").replace("%request%",
                request == null ? "" : request.description()));
    }

    @Override
    protected void onDeclined(RandomEventContext context) {
        applyTownKindnessMood(context, false);
        Player target = context.target();
        if (target != null && target.isOnline()) {
            Request request = requests.get(context.eventId());
            target.sendMessage(message("declined").replace("%request%",
                    request == null ? "" : request.description()));
        }
    }

    @Override
    protected void onFinished(RandomEventContext context, boolean successful) {
        requests.remove(context.eventId());
    }

    private Request requestFor(RandomEventContext context) {
        return requests.computeIfAbsent(context.eventId(), ignored -> rollRequest(context));
    }

    private Request rollRequest(RandomEventContext context) {
        Random random = new Random(context.eventId().getMostSignificantBits()
                ^ context.eventId().getLeastSignificantBits());
        List<WeightedRequest> choices = availableRequests();
        if (choices.isEmpty()) {
            return null;
        }
        WeightedRequest selected = choose(choices, random);
        if (selected.type() == RequestType.CURRENCY) {
            EconomyBridge economy = plugin.getEconomyBridge();
            BigDecimal amount = rollCurrencyAmount(
                    selected.config(), random, context.strengthPoints());
            return new Request(selected.type(), null, 0, amount, selected.currency(),
                    formatCurrency(amount, economy, selected.currency()));
        }
        Material material = selected.materials().get(random.nextInt(selected.materials().size()));
        int amount = rollItemAmount(selected.config(), material, random, context.strengthPoints());
        return new Request(selected.type(), material, amount, BigDecimal.ZERO, "",
                amount + " 个" + materialName(material));
    }

    private List<WeightedRequest> availableRequests() {
        List<WeightedRequest> choices = new ArrayList<>();
        var config = plugin.getEventManager().getConfig();

        var foodConfig = config.getConfigurationSection(CONFIG_PATH + ".request.food");
        List<Material> foods = java.util.Arrays.stream(Material.values())
                .filter(Material::isEdible)
                .filter(material -> !material.isAir())
                .filter(material -> !isExcluded(material, foodConfig == null
                        ? List.of() : foodConfig.getStringList("excluded-materials")))
                .toList();
        addItemChoice(choices, RequestType.FOOD, foods, foodConfig);

        var mineralConfig = config.getConfigurationSection(CONFIG_PATH + ".request.mineral");
        List<String> configuredMinerals = mineralConfig == null
                ? DEFAULT_MINERALS : mineralConfig.getStringList("materials");
        if (configuredMinerals.isEmpty()) {
            configuredMinerals = DEFAULT_MINERALS;
        }
        List<Material> minerals = configuredMinerals.stream()
                .map(Material::matchMaterial)
                .filter(java.util.Objects::nonNull)
                .filter(Material::isItem)
                .filter(material -> !material.isAir())
                .distinct()
                .toList();
        addItemChoice(choices, RequestType.MINERAL, minerals, mineralConfig);

        var currencyConfig = config.getConfigurationSection(CONFIG_PATH + ".request.currency");
        EconomyBridge economy = plugin.getEconomyBridge();
        String currency = configuredCurrency(currencyConfig, economy);
        if (positiveWeight(currencyConfig) > 0.0D && economy != null
                && economy.supportsExactCurrency(currency)
                && maximumAmount(currencyConfig) > 0.0D) {
            choices.add(new WeightedRequest(RequestType.CURRENCY, List.of(), currencyConfig, currency,
                    positiveWeight(currencyConfig)));
        }

        if (choices.isEmpty()) {
            return List.of();
        }
        return List.copyOf(choices);
    }

    private void addItemChoice(List<WeightedRequest> choices, RequestType type,
                               List<Material> materials, org.bukkit.configuration.ConfigurationSection section) {
        double weight = positiveWeight(section);
        if (weight > 0.0D && !materials.isEmpty()) {
            choices.add(new WeightedRequest(type, materials, section, "", weight));
        }
    }

    private WeightedRequest choose(List<WeightedRequest> choices, Random random) {
        double maximumWeight = choices.stream().mapToDouble(WeightedRequest::weight).max().orElse(1.0D);
        double totalWeight = choices.stream().mapToDouble(choice -> choice.weight() / maximumWeight).sum();
        double selection = random.nextDouble() * totalWeight;
        for (WeightedRequest choice : choices) {
            selection -= choice.weight() / maximumWeight;
            if (selection < 0.0D) {
                return choice;
            }
        }
        return choices.get(choices.size() - 1);
    }

    private void applyTownKindnessMood(RandomEventContext context, boolean helped) {
        if (!plugin.religionEnabled || plugin.getReligionManager().getDoctrine(KINDNESS_DOCTRINE) == null) {
            return;
        }
        var religions = plugin.getReligionManager();
        for (Resident townResident : context.town().getResidents()) {
            try {
                UUID residentId = townResident == null ? null : townResident.getUUID();
                WDEresident resident = residentId == null
                        ? null : plugin.getResidentManager().getResident(residentId);
                if (resident == null || resident.isDehumanized()) {
                    continue;
                }
                String attitude = religions.getMoodDoctrineAttitude(resident, KINDNESS_DOCTRINE);
                if (attitude == null) {
                    continue;
                }
                int weight = religions.getDoctrineMoodWeight(KINDNESS_DOCTRINE, attitude);
                int perWeight = religions.getDoctrineMoodChangePerWeight(
                        KINDNESS_DOCTRINE, attitude, helped, null);
                int delta = KindnessRequestMoodCalculator.delta(weight, perWeight, helped);
                if (delta == 0) {
                    continue;
                }
                String source = new DoctrineMoodEntry(
                        KINDNESS_DOCTRINE, attitude, helped, Math.abs(delta)).source();
                plugin.getMoodManager().applyTemporaryMoodChange(residentId, source, delta);
            } catch (RuntimeException exception) {
                plugin.getLogger().warning("Could not apply kindness request mood for a resident of "
                        + context.townName() + ": " + exception.getMessage());
            }
        }
    }

    private boolean pay(Player actor, Request request) {
        if (request.type() == RequestType.CURRENCY) {
            EconomyBridge economy = plugin.getEconomyBridge();
            if (economy == null || !economy.supportsExactCurrency(request.currency())
                    || economy.getBalance(actor.getUniqueId(), actor.getWorld().getName(),
                    request.currency()).compareTo(request.money()) < 0) {
                return false;
            }
            return economy.withdrawExact(actor.getUniqueId(), actor.getWorld().getName(),
                    economy.charge(request.money(), request.currency())).success();
        }

        var inventory = actor.getInventory();
        ItemStack[] contents = inventory.getStorageContents();
        int available = 0;
        for (ItemStack item : contents) {
            if (item != null && item.getType() == request.material()) {
                available += item.getAmount();
            }
        }
        if (available < request.amount()) {
            return false;
        }
        int remaining = request.amount();
        for (int slot = 0; slot < contents.length && remaining > 0; slot++) {
            ItemStack item = inventory.getItem(slot);
            if (item == null || item.getType() != request.material()) {
                continue;
            }
            int removed = Math.min(remaining, item.getAmount());
            int countAfterPayment = item.getAmount() - removed;
            inventory.setItem(slot, countAfterPayment == 0 ? null : new ItemStack(
                    request.material(), countAfterPayment));
            remaining -= removed;
        }
        return remaining == 0;
    }

    private String configuredCurrency(org.bukkit.configuration.ConfigurationSection section,
                                      EconomyBridge economy) {
        String configured = section == null ? "default" : section.getString("currency", "default");
        if (configured == null || configured.isBlank() || "default".equalsIgnoreCase(configured.trim())) {
            return economy == null ? "" : economy.getDefaultCurrency();
        }
        return configured.trim();
    }

    private String formatCurrency(BigDecimal amount, EconomyBridge economy, String currency) {
        String formatted = economy.format(amount, currency);
        if (formatted.toLowerCase(java.util.Locale.ROOT).contains(currency.toLowerCase(java.util.Locale.ROOT))) {
            return formatted;
        }
        return formatted + " (" + currency + ")";
    }

    private static double positiveWeight(org.bukkit.configuration.ConfigurationSection section) {
        double weight = section == null ? 1.0D : section.getDouble("weight", 1.0D);
        return Double.isFinite(weight) ? Math.max(0.0D, weight) : 0.0D;
    }

    private static double maximumAmount(org.bukkit.configuration.ConfigurationSection section) {
        double minimum = section == null ? 0.0D : section.getDouble("minimum", 0.0D);
        double maximum = section == null ? minimum : section.getDouble("maximum", minimum);
        return Double.isFinite(maximum) ? Math.max(minimum, maximum) : 0.0D;
    }

    private static BigDecimal rollCurrencyAmount(
            org.bukkit.configuration.ConfigurationSection section, Random random, int strengthPoints) {
        double minimum = section == null ? 1.0D : section.getDouble("minimum", 1.0D);
        double maximum = section == null ? minimum : section.getDouble("maximum", minimum);
        if (!Double.isFinite(minimum) || minimum < 0.0D) {
            minimum = 0.0D;
        }
        if (!Double.isFinite(maximum) || maximum < minimum) {
            maximum = minimum;
        }
        double amount = minimum == maximum ? minimum : minimum + random.nextDouble() * (maximum - minimum);
        return BigDecimal.valueOf(amount)
                .multiply(BigDecimal.valueOf(Math.max(1, strengthPoints)))
                .setScale(2, RoundingMode.HALF_UP);
    }

    private static int rollItemAmount(org.bukkit.configuration.ConfigurationSection section,
                                      Material material, Random random, int strengthPoints) {
        long scale = Math.max(1, strengthPoints);
        int baseMinimum = Math.max(1, section == null ? 1 : section.getInt("minimum", 1));
        int baseMaximum = Math.max(baseMinimum,
                section == null ? baseMinimum : section.getInt("maximum", baseMinimum));
        long minimum = (long) baseMinimum * scale;
        long maximum = (long) baseMaximum * scale;
        long stackLimit = (long) material.getMaxStackSize() * 16L;
        minimum = Math.min(minimum, stackLimit);
        maximum = Math.max(minimum, Math.min(maximum, stackLimit));
        int minAmount = (int) minimum;
        int range = (int) (maximum - minimum);
        return range == 0 ? minAmount : minAmount + random.nextInt(range + 1);
    }

    private static boolean isExcluded(Material material, List<String> exclusions) {
        return exclusions.stream()
                .map(Material::matchMaterial)
                .anyMatch(excluded -> excluded == material);
    }

    private static String materialName(Material material) {
        StringBuilder name = new StringBuilder();
        for (String word : material.name().toLowerCase(java.util.Locale.ROOT).split("_")) {
            if (name.length() > 0) {
                name.append(' ');
            }
            name.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return name.toString();
    }

    private String message(String key) {
        return plugin.getEventManager().getConfig().getString(CONFIG_PATH + ".messages." + key, "");
    }

    /**
     * 定义孩子请求事件可提出的物资或货币请求种类。
     */
    private enum RequestType {
        FOOD,
        MINERAL,
        CURRENCY
    }

    /**
     * 封装可配置的请求内容及其随机权重。
     */
    private record WeightedRequest(RequestType type, List<Material> materials,
                                   org.bukkit.configuration.ConfigurationSection config,
                                   String currency, double weight) {
    }

    /**
     * 保存一次已经生成的请求类型、数量和奖励后果。
     */
    private record Request(RequestType type, Material material, int amount, BigDecimal money,
                           String currency, String description) {
    }
}
