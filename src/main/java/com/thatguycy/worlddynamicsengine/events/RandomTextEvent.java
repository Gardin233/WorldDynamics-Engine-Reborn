package com.thatguycy.worlddynamicsengine.events;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.api.event.RandomEventContext;
import com.thatguycy.worlddynamicsengine.integration.craftengine.CraftEngineIntegration;
import com.thatguycy.worlddynamicsengine.manager.economy.EconomyBridge;
import com.palmergames.bukkit.towny.object.Resident;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** 封装随机文本事件共用的对话、超时、Tynan 文本和奖励逻辑。 */
abstract class RandomTextEvent implements GameEvent {
    protected final WorldDynamicsEngine plugin;
    private final String eventId;
    private final String configPath;
    private final boolean requiresStrengthPoints;
    private final boolean scaleStrengthWithOnlinePopulation;

    RandomTextEvent(WorldDynamicsEngine plugin, String eventId, String configPath) {
        this(plugin, eventId, configPath, true);
    }

    RandomTextEvent(WorldDynamicsEngine plugin, String eventId, String configPath,
                    boolean requiresStrengthPoints) {
        this(plugin, eventId, configPath, requiresStrengthPoints, true);
    }

    RandomTextEvent(WorldDynamicsEngine plugin, String eventId, String configPath,
                    boolean requiresStrengthPoints, boolean scaleStrengthWithOnlinePopulation) {
        this.plugin = plugin;
        this.eventId = eventId;
        this.configPath = configPath;
        this.requiresStrengthPoints = requiresStrengthPoints;
        this.scaleStrengthWithOnlinePopulation = scaleStrengthWithOnlinePopulation;
    }

    @Override
    public final String id() {
        return eventId;
    }

    @Override
    public final boolean requiresStrengthPoints() {
        return requiresStrengthPoints;
    }

    final boolean scalesStrengthForOnlinePopulation() {
        return scaleStrengthWithOnlinePopulation;
    }

    @Override
    public final double strengthMultiplier() {
        return 1.0D;
    }

    final double rollStrengthMultiplier(Random random) {
        String path = configPath + ".strength";
        double minimum = plugin.getEventManager().getConfig().getDouble(path + ".minimum-multiplier", 0.75D);
        double maximum = plugin.getEventManager().getConfig().getDouble(path + ".maximum-multiplier", 1.25D);
        return RandomTextStrengthMultiplier.roll(minimum, maximum, random);
    }

    @Override
    public final boolean isEligible(RandomEventContext context) {
        return canOffer(context);
    }

    protected boolean canOffer(RandomEventContext context) {
        return true;
    }

    /** 向目标展示选项前，准备事件专属实体。 */
    protected boolean prepareOffer(RandomEventContext context, String personName) {
        return true;
    }

    @Override
    public final EventOccurrence execute(RandomEventContext context) {
        Player mayor = context.target();
        try {
            String language = mayor.getLocale().toLowerCase(java.util.Locale.ROOT).startsWith("en") ? "en" : "zh";
            long seed = new Random().nextLong();
            List<String> localPlayerNames = localPlayerNames(context);
            String personName = plugin.getTynanTextCompositionManager()
                    .generateRandomPersonName(language, seed);
            if (!prepareOffer(context, personName)) {
                onFinished(context, false);
                return null;
            }
            var eventConfig = plugin.getEventManager().getConfig().getConfigurationSection(configPath);
            var rewardConfig = eventConfig == null ? null : eventConfig.getConfigurationSection("rewards");
            String rewardSelection = eventConfig == null
                    ? "single" : eventConfig.getString("reward-selection", "single");
            String singleRewardType = eventConfig == null
                    ? "mixed" : eventConfig.getString("single-reward-type", "mixed");
            Random rewardRandom = new Random(seed ^ 31L);
            boolean threeChoice = "three-choice".equalsIgnoreCase(rewardSelection)
                    || ("random".equalsIgnoreCase(rewardSelection) && rewardRandom.nextBoolean());
            EconomyBridge economy = plugin.getEconomyBridge();
            String currency = RandomTextRewardPool.configuredCurrency(
                    rewardConfig, economy == null ? "" : economy.getDefaultCurrency());
            boolean currencyAvailable = economy != null && economy.supportsExactCurrency(currency);

            RandomTextRewardPool.Reward reward = null;
            List<RandomTextRewardPool.Choice> rewardChoices = List.of();
            if (threeChoice) {
                rewardChoices = RandomTextRewardPool.rollThreeChoices(rewardConfig, plugin, rewardRandom);
                if (!currencyAvailable) {
                    rewardChoices = rewardChoices.stream()
                            .map(choice -> new RandomTextRewardPool.Choice(choice.category(),
                                    new RandomTextRewardPool.Reward(BigDecimal.ZERO, choice.reward().items(),
                                            choice.reward().weaponText())))
                            .toList();
                }
                List<RandomTextRewardPool.Choice> generatedChoices = new ArrayList<>(rewardChoices.size());
                for (RandomTextRewardPool.Choice choice : rewardChoices) {
                    generatedChoices.add(new RandomTextRewardPool.Choice(choice.category(),
                            generateWeaponText(choice.reward(), language, rewardRandom.nextLong(),
                                    localPlayerNames)));
                }
                rewardChoices = List.copyOf(generatedChoices);
            } else {
                reward = RandomTextRewardPool.rollSingle(
                        rewardConfig, plugin, singleRewardType, rewardRandom);
                if (!currencyAvailable) {
                    reward = new RandomTextRewardPool.Reward(BigDecimal.ZERO, reward.items(),
                            reward.weaponText());
                }
                reward = generateWeaponText(reward, language, rewardRandom.nextLong(), localPlayerNames);
            }
            String rewardMoney = formatMoney(
                    reward == null ? BigDecimal.ZERO : reward.money(), economy, currency);
            String rewardItem = reward == null ? "" : reward.itemName();
            String rewardSummary = threeChoice
                    ? plugin.getLocaleMessage(mayor.getLocale(), "random_text_reward_three_summary")
                    : singleRewardSummary(mayor, reward, rewardMoney);
            if (threeChoice) {
                rewardMoney = rewardSummary;
                rewardItem = plugin.getLocaleMessage(
                        mayor.getLocale(), "random_text_reward_three_item_hint");
            }
            String generatedText;
            try {
                var eventTextRules = plugin.getEventManager().getConfig()
                        .getConfigurationSection(configPath + ".text-generation.quest");
                generatedText = plugin.getTynanTextCompositionManager()
                        .generateRandomEventText(language, eventId, Map.of(
                                "PERSON", personName,
                                "TOWN", context.townName(),
                                "REWARD", rewardSummary), seed, eventTextRules).text();
                if (generatedText == null || generatedText.isBlank()) {
                    throw new IllegalStateException("Generated event text is empty.");
                }
            } catch (RuntimeException exception) {
                plugin.getLogger().warning("Could not generate story for random text event '"
                        + eventId + "': " + exception.getMessage());
                generatedText = plugin.getLocaleMessage(
                        mayor.getLocale(), "random_text_event_text_fallback");
            }
            TextOffer offer = new TextOffer(context, mayor, currency);
            String title = dialogTitle(personName, context);
            String body = dialogBody(personName, generatedText, rewardSummary,
                    rewardMoney, rewardItem, context);
            var expiryConfig = eventConfig == null
                    ? null : eventConfig.getConfigurationSection("task-expiry");
            var taskManager = plugin.getEventManager().getRandomTextTaskManager();
            List<RandomTextTaskManager.TaskChoice> taskChoices = new ArrayList<>();
            if (threeChoice) {
                for (RandomTextRewardPool.Choice choice : rewardChoices) {
                    taskChoices.add(new RandomTextTaskManager.TaskChoice(
                            choiceLabel(choice, economy, currency),
                            clicker -> resolveOffer(clicker, offer, choice.reward())));
                }
            }
            RandomTextRewardPool.Reward singleReward = reward;
            taskManager.add(context.eventId(), mayor, context.townName(), title, body,
                    context.town().getWorld(), expiryConfig, taskChoices,
                    clicker -> resolveOffer(clicker, offer, singleReward),
                    clicker -> resolveOffer(clicker, offer, null),
                    () -> expireOffer(offer));
            present(mayor, title, body + "\n\n" + taskManager.expiryLine(context.eventId(), mayor), offer);
            return offer;
        } catch (RuntimeException exception) {
            plugin.getEventManager().getRandomTextTaskManager().remove(context.eventId());
            onFinished(context, false);
            plugin.getLogger().warning("Could not create random text event '" + eventId
                    + "': " + exception.getMessage());
            return null;
        }
    }

    protected abstract String dialogTitle(String personName, RandomEventContext context);

    protected abstract String dialogBody(String personName, String generatedText,
                                         String rewardSummary, String rewardMoney, String rewardItem,
                                         RandomEventContext context);

    /** 启动事件专属操作；返回 false 时奖励不会被领取。 */
    protected abstract boolean onAccepted(RandomEventContext context);

    protected boolean onAccepted(RandomEventContext context, Player actor) {
        return onAccepted(context);
    }

    /** 目标明确拒绝选项时应用事件专属后果。 */
    protected void onDeclined(RandomEventContext context) {
    }

    protected void onFinished(RandomEventContext context, boolean successful) {
    }

    protected void onAcceptanceFailed(Player actor) {
        actor.sendMessage(plugin.formatLocaleMessage(
                actor.getLocale(), "random_text_event_start_failed"));
    }

    protected void onAcceptanceFailed(RandomEventContext context, Player actor) {
        onAcceptanceFailed(actor);
    }

    private void present(Player mayor, String title, String body, TextOffer offer) {
        DialogBase base = DialogBase.builder(component(title))
                .body(List.of(DialogBody.plainMessage(
                        component(body), 420)))
                .canCloseWithEscape(true)
                .afterAction(DialogBase.DialogAfterAction.CLOSE)
                .build();
        long callbackSeconds = Math.max(30L, Math.min(86_400L,
                plugin.getEventManager().getConfig().getLong(configPath + ".duration-seconds", 300L)));
        Duration callbackLifetime = Duration.ofSeconds(callbackSeconds);
        ActionButton accept = button(
                plugin.getEventManager().getConfig().getString(configPath + ".messages.accept", "接受"),
                mayor, offer, OfferAction.ACCEPT, callbackLifetime);
        ActionButton defer = button(
                plugin.getEventManager().getConfig().getString(configPath + ".messages.defer", "稍后处理"),
                mayor, offer, OfferAction.DEFER, callbackLifetime);
        ActionButton decline = button(
                plugin.getEventManager().getConfig().getString(configPath + ".messages.decline", "拒绝"),
                mayor, offer, OfferAction.DECLINE, callbackLifetime);
        mayor.showDialog(Dialog.create(builder -> builder.empty()
                .base(base)
                .type(DialogType.multiAction(List.of(accept, defer), decline, 2))));
    }

    private ActionButton button(String label, Player mayor, TextOffer offer,
                                OfferAction action, Duration lifetime) {
        return ActionButton.builder(component(label))
                .width(200)
                .action(DialogAction.customClick((response, audience) -> {
                    if (audience instanceof Player clicker
                            && clicker.getUniqueId().equals(mayor.getUniqueId())) {
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            if (!clicker.isOnline() || offer.closed) {
                                return;
                            }
                            var tasks = plugin.getEventManager().getRandomTextTaskManager();
                            switch (action) {
                                case ACCEPT -> tasks.accept(offer.eventId(), clicker);
                                case DEFER -> tasks.defer(offer.eventId(), clicker);
                                case DECLINE -> tasks.reject(offer.eventId(), clicker);
                            }
                        });
                    }
                }, ClickCallback.Options.builder().uses(1).lifetime(lifetime).build()))
                .build();
    }

    private void resolveOffer(Player mayor, TextOffer offer, RandomTextRewardPool.Reward reward) {
        if (offer.closed || !mayor.isOnline()) {
            return;
        }
        if (reward != null) {
            RandomEventContext currentContext = plugin.getEventManager()
                    .refreshTownContext(offer.context);
            if (currentContext == null || !onAccepted(currentContext, mayor)) {
                onAcceptanceFailed(offer.context, mayor);
                plugin.getEventManager().finishEvent(offer.context.eventId(), false);
                return;
            }
            grantReward(mayor, reward, offer.currency);
        } else {
            onDeclined(offer.context);
        }
        plugin.getEventManager().finishEvent(offer.context.eventId(), reward != null);
    }

    private String choiceLabel(RandomTextRewardPool.Choice choice,
                               EconomyBridge economy, String currency) {
        RandomTextRewardPool.Reward reward = choice.reward();
        String money = formatMoney(reward.money(), economy, currency);
        return switch (choice.category()) {
            case ITEMS -> reward.itemName();
            case MONEY -> money;
            case MIXED -> money + " + " + reward.itemName();
        };
    }

    private String formatMoney(BigDecimal amount, EconomyBridge economy, String currency) {
        if (economy == null || !economy.supportsExactCurrency(currency)) {
            return amount.toPlainString();
        }
        String formatted = economy.format(amount, currency);
        String currencyId = currency == null ? "" : currency.trim();
        if (currencyId.isEmpty()
                || formatted.toLowerCase(Locale.ROOT).contains(currencyId.toLowerCase(Locale.ROOT))) {
            return formatted;
        }
        return formatted + " (" + currencyId + ")";
    }

    private RandomTextRewardPool.Reward generateWeaponText(
            RandomTextRewardPool.Reward reward, String language, long seed,
            List<String> localPlayerNames) {
        if (reward == null || reward.items().isEmpty()) {
            return reward;
        }
        ConfigurationSection weaponConfig = plugin.getEventManager().getConfig()
                .getConfigurationSection("random-text-weapons");
        ConfigurationSection descriptionConfig = weaponConfig == null
                ? null : weaponConfig.getConfigurationSection("description");
        if (weaponConfig == null || descriptionConfig == null
                || !descriptionConfig.getBoolean("enabled", true)) {
            return reward;
        }

        CraftEngineIntegration craftEngine = plugin.getCraftEngineIntegration();
        List<ItemStack> generatedItems = new ArrayList<>();
        List<String> generatedDescriptions = new ArrayList<>();
        int itemIndex = 0;
        for (ItemStack original : reward.items()) {
            ItemStack item = original.clone();
            String craftEngineId = craftEngine == null ? null : craftEngine.getItemId(item);
            String carrierId = RandomTextWeaponClassifier.carrierId(
                    item.getType(), craftEngineId, weaponConfig);
            if (carrierId != null) {
                try {
                    String description = plugin.getTynanTextCompositionManager()
                            .generateRandomWeaponText(language, carrierId,
                                    seed + itemIndex * 0x9E3779B97F4A7C15L, localPlayerNames)
                            .text();
                    if (description != null && !description.isBlank()) {
                        generatedDescriptions.add(description);
                        if (descriptionConfig.getBoolean("add-to-lore", true)) {
                            ItemMeta meta = item.getItemMeta();
                            if (meta != null) {
                                List<String> lore = meta.hasLore()
                                        ? new ArrayList<>(meta.getLore()) : new ArrayList<>();
                                lore.add(description);
                                meta.setLore(lore);
                                item.setItemMeta(meta);
                            }
                        }
                    }
                } catch (RuntimeException exception) {
                    plugin.getLogger().warning("Could not generate Tynan text for random-text weapon "
                            + item.getType() + ": " + exception.getMessage());
                }
            }
            generatedItems.add(item);
            itemIndex++;
        }
        return new RandomTextRewardPool.Reward(
                reward.money(), generatedItems, String.join("\n", generatedDescriptions));
    }

    private List<String> localPlayerNames(RandomEventContext context) {
        if (context == null || context.town() == null) {
            return List.of();
        }
        var eventTown = context.town();
        var eventNation = eventTown.getNationOrNull();
        Map<String, String> names = new java.util.TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        addResidentNames(names, eventTown.getResidents());
        if (eventNation != null) {
            for (var nationTown : eventNation.getTowns()) {
                addResidentNames(names, nationTown.getResidents());
            }
        }
        return List.copyOf(names.values());
    }

    private void addResidentNames(Map<String, String> names, Iterable<Resident> residents) {
        for (Resident resident : residents) {
            if (resident == null || !resident.hasTown()) {
                continue;
            }
            if (resident.getName() != null && !resident.getName().isBlank()) {
                String playerName = resident.getName().trim();
                names.putIfAbsent(playerName, playerName);
            }
        }
    }

    private String singleRewardSummary(Player player, RandomTextRewardPool.Reward reward,
                                       String formattedMoney) {
        boolean hasMoney = reward.money().signum() > 0;
        boolean hasItems = !reward.items().isEmpty();
        if (hasMoney && hasItems) {
            return formattedMoney + " + " + reward.itemName();
        }
        if (hasMoney) {
            return formattedMoney;
        }
        if (hasItems) {
            return reward.itemName();
        }
        return plugin.getLocaleMessage(player.getLocale(), "random_text_reward_single_none");
    }

    private void expireOffer(TextOffer offer) {
        if (offer.closed) {
            return;
        }
        plugin.getEventManager().finishEvent(offer.context.eventId(), false);
        if (offer.mayor.isOnline()) {
            offer.mayor.sendMessage(component(plugin.getEventManager().getConfig().getString(
                    configPath + ".messages.expired", "§7这项提议已过期。")));
        }
    }

    private void grantReward(Player player, RandomTextRewardPool.Reward reward, String currency) {
        if (reward.money().signum() > 0) {
            EconomyBridge economy = plugin.getEconomyBridge();
            if (economy != null && economy.supportsExactCurrency(currency)
                    && economy.depositExact(player.getUniqueId(), player.getWorld().getName(),
                            economy.charge(reward.money(), currency)).success()) {
                player.sendMessage(plugin.formatLocaleMessage(player.getLocale(),
                        "random_text_event_reward_money", formatMoney(reward.money(), economy, currency)));
            }
        }
        List<ItemStack> items = reward.items();
        if (!items.isEmpty()) {
            for (ItemStack item : items) {
                player.getInventory().addItem(item).values().forEach(overflow ->
                        player.getWorld().dropItemNaturally(player.getLocation(), overflow));
            }
            player.sendMessage(component(plugin.formatLocaleMessage(player.getLocale(),
                    "random_text_event_reward_item", reward.itemName())));
        }
    }

    private Component component(String text) {
        return RandomTextItemText.component(text);
    }

    /**
     * 封装展示给玩家的随机文本事件选项及其奖励。
     */
    private final class TextOffer implements EventOccurrence {
        private final RandomEventContext context;
        private final Player mayor;
        private final String currency;
        private boolean closed;

        private TextOffer(RandomEventContext context, Player mayor, String currency) {
            this.context = context;
            this.mayor = mayor;
            this.currency = currency;
        }

        @Override
        public String eventTypeId() {
            return eventId;
        }

        @Override
        public UUID eventId() {
            return context.eventId();
        }

        @Override
        public UUID ownerId() {
            return context.target().getUniqueId();
        }

        @Override
        public String townName() {
            return context.townName();
        }

        @Override
        public boolean isOngoing() {
            return !closed;
        }

        @Override
        public boolean endsWhenTownEmpty() {
            return false;
        }

        @Override
        public void onForcedClose() {
            if (!mayor.isOnline()) {
                return;
            }
            DialogBase cancelled = DialogBase.builder(component(plugin.formatLocaleMessage(
                            mayor.getLocale(), "random_text_event_cancelled_by_admin")))
                    .canCloseWithEscape(true)
                    .afterAction(DialogBase.DialogAfterAction.CLOSE)
                    .build();
            mayor.showDialog(Dialog.create(builder -> builder.empty()
                    .base(cancelled).type(DialogType.notice())));
        }

        @Override
        public void finish(boolean successful) {
            closed = true;
            plugin.getEventManager().getRandomTextTaskManager().remove(eventId());
            onFinished(context, successful);
        }
    }

    /**
     * 定义选项被接受或拒绝时执行的事件专属操作。
     */
    private enum OfferAction {
        ACCEPT,
        DEFER,
        DECLINE
    }
}
