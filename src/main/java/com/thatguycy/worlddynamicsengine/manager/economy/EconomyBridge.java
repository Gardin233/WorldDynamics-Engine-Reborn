package com.thatguycy.worlddynamicsengine.manager.economy;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.milkbowl.vault2.economy.Economy;
import net.milkbowl.vault2.economy.EconomyResponse;
import org.bukkit.entity.Player;
import org.bukkit.OfflinePlayer;

/**
 * 封装 Vault 经济与多货币折算、收费及补收，严格区分币种大小写并提供退款所需记录。
 */
public class EconomyBridge {

    /**
     * 保存一次收费的精确金额和币种，供扣款及原币种退款使用。
     */
    public record Charge(BigDecimal amount, String currency) {
        public Charge {
            amount = amount == null ? BigDecimal.ZERO : amount.max(BigDecimal.ZERO);
            currency = currency == null ? "" : currency.trim();
        }

        public boolean isFree() {
            return amount.compareTo(BigDecimal.ZERO) <= 0;
        }
    }

    /**
     * 封装经济操作是否成功、余额与提供者返回的错误信息。
     */
    public record TransactionResult(boolean success, BigDecimal balance, String errorMessage) {
        public static TransactionResult success(BigDecimal balance) {
            return new TransactionResult(true, balance, "");
        }

        public static TransactionResult failure(String errorMessage) {
            return new TransactionResult(false, BigDecimal.ZERO, errorMessage == null ? "" : errorMessage);
        }
    }

    /**
     * 保存应收、实收默认币值及逐币种扣款明细，支持部分征收和异常退款。
     */
    public record CollectionResult(BigDecimal requestedDefault, BigDecimal collectedDefault, Map<String, BigDecimal> withdrawnAmounts) {
        public CollectionResult {
            requestedDefault = requestedDefault == null ? BigDecimal.ZERO : requestedDefault.max(BigDecimal.ZERO);
            collectedDefault = collectedDefault == null ? BigDecimal.ZERO : collectedDefault.max(BigDecimal.ZERO);
            withdrawnAmounts = withdrawnAmounts == null ? Collections.emptyMap() : Collections.unmodifiableMap(new LinkedHashMap<>(withdrawnAmounts));
        }

        public boolean fullyCovered() {
            return collectedDefault.compareTo(requestedDefault) >= 0;
        }

        public boolean collectedAnything() {
            return collectedDefault.compareTo(BigDecimal.ZERO) > 0;
        }
    }

    private final WorldDynamicsEngine plugin;
    private final Economy modernEconomy;
    private final Object legacyEconomy;
    private final String pluginName;
    private final String defaultCurrency;
    private final Map<String, BigDecimal> exchangeRates;

    public EconomyBridge(WorldDynamicsEngine plugin, Economy modernEconomy, Object legacyEconomy,
            String defaultCurrency, Map<String, BigDecimal> exchangeRates) {
        this.plugin = plugin;
        this.modernEconomy = modernEconomy;
        this.legacyEconomy = legacyEconomy;
        this.pluginName = plugin.getDescription().getName();
        this.defaultCurrency = (defaultCurrency == null || defaultCurrency.isBlank()) ? "default" : defaultCurrency.trim();
        this.exchangeRates = Collections.unmodifiableMap(new LinkedHashMap<>(exchangeRates));
    }

    public boolean hasProvider() {
        return modernEconomy != null || legacyEconomy != null;
    }

    public boolean hasModernEconomy() {
        return modernEconomy != null;
    }

    public String getDefaultCurrency() {
        return defaultCurrency;
    }

    public Map<String, BigDecimal> getExchangeRates() {
        return exchangeRates;
    }

    public Charge charge(BigDecimal amount, String currency) {
        return new Charge(amount, currency == null || currency.isBlank() ? defaultCurrency : currency);
    }

    public String format(Charge charge) {
        return format(charge.amount(), charge.currency());
    }

    public String format(BigDecimal amount) {
        return format(amount, defaultCurrency);
    }

    public String format(BigDecimal amount, String currency) {
        BigDecimal safeAmount = amount == null ? BigDecimal.ZERO : amount;
        String resolvedCurrency = normalizeCurrency(currency);
        if (modernEconomy != null) {
            String formatted = modernEconomy.format(pluginName, safeAmount, resolvedCurrency);
            if (formatted != null && !formatted.isBlank()) {
                return formatted;
            }
        }

        if (legacyEconomy != null) {
            Object formatted = invokeLegacy("format", new Class[]{double.class}, safeAmount.doubleValue());
            if (formatted instanceof String value && !value.isBlank()) {
                return value;
            }
        }

        return safeAmount.setScale(2, RoundingMode.HALF_UP).toPlainString() + " " + resolvedCurrency;
    }

    public boolean has(Player player, Charge charge) {
        if (charge == null || charge.isFree()) {
            return true;
        }
        if (player == null || !hasProvider()) {
            return false;
        }
        if (!supportsExactCurrency(charge.currency())) {
            return false;
        }

        if (modernEconomy != null) {
            return modernEconomy.has(pluginName, player.getUniqueId(), getWorldName(player),
                    normalizeCurrency(charge.currency()), charge.amount());
        }

        return normalizeCurrency(charge.currency()).equals(defaultCurrency)
                && Boolean.TRUE.equals(invokeLegacy("has",
                        new Class[]{OfflinePlayer.class, double.class},
                        player, charge.amount().doubleValue()));
    }

    public TransactionResult withdraw(Player player, Charge charge) {
        if (charge == null || charge.isFree()) {
            return TransactionResult.success(BigDecimal.ZERO);
        }
        if (player == null || !hasProvider()) {
            return TransactionResult.failure("Economy provider missing.");
        }
        if (!supportsExactCurrency(charge.currency())) {
            return TransactionResult.failure("Requested currency is unavailable.");
        }

        if (modernEconomy != null) {
            return mapModernResponse(modernEconomy.withdraw(pluginName, player.getUniqueId(),
                    getWorldName(player), normalizeCurrency(charge.currency()), charge.amount()));
        }

        if (!normalizeCurrency(charge.currency()).equals(defaultCurrency)) {
            return TransactionResult.failure("Currency withdrawal failed.");
        }
        return mapLegacyResponse(invokeLegacy("withdrawPlayer",
                new Class[]{OfflinePlayer.class, double.class},
                player, charge.amount().doubleValue()));
    }

    public TransactionResult withdraw(UUID playerUuid, String worldName, Charge charge) {
        if (charge == null || charge.isFree()) {
            return TransactionResult.success(BigDecimal.ZERO);
        }
        if (playerUuid == null || !hasProvider()) {
            return TransactionResult.failure("Economy provider missing.");
        }
        if (!supportsExactCurrency(charge.currency())) {
            return TransactionResult.failure("Requested currency is unavailable.");
        }

        if (modernEconomy != null) {
            return mapModernResponse(modernEconomy.withdraw(pluginName, playerUuid,
                    worldName == null ? "" : worldName,
                    normalizeCurrency(charge.currency()), charge.amount()));
        }

        if (!normalizeCurrency(charge.currency()).equals(defaultCurrency)) {
            return TransactionResult.failure("Currency withdrawal failed.");
        }
        OfflinePlayer offlinePlayer = plugin.getServer().getOfflinePlayer(playerUuid);
        return mapLegacyResponse(invokeLegacy("withdrawPlayer",
                new Class[]{OfflinePlayer.class, double.class},
                offlinePlayer, charge.amount().doubleValue()));
    }

    public TransactionResult deposit(Player player, BigDecimal amount) {
        return deposit(player, amount, defaultCurrency);
    }

    // 旅馆付款绝不能回退使用其他货币。
    public boolean supportsExactCurrency(String currency) {
        String resolved = normalizeCurrency(currency);
        return hasProvider() && (modernEconomy != null
                ? hasCurrency(resolved) && (resolved.equals(defaultCurrency) || supportsMultiCurrency())
                : resolved.equals(defaultCurrency));
    }

    public TransactionResult withdrawExact(UUID uuid, String world, Charge charge) {
        if (!supportsExactCurrency(charge.currency())) {
            return TransactionResult.failure("Requested currency is unavailable.");
        }
        if (charge.isFree()) {
            return TransactionResult.success(BigDecimal.ZERO);
        }
        if (modernEconomy != null) {
            return mapModernResponse(modernEconomy.withdraw(pluginName, uuid,
                    world == null ? "" : world,
                    normalizeCurrency(charge.currency()), charge.amount()));
        }
        return withdraw(uuid, world, charge);
    }

    public TransactionResult depositExact(UUID uuid, String world, Charge charge) {
        if (!supportsExactCurrency(charge.currency())) {
            return TransactionResult.failure("Requested currency is unavailable.");
        }
        if (charge.isFree()) {
            return TransactionResult.success(BigDecimal.ZERO);
        }
        if (modernEconomy != null) {
            return mapModernResponse(modernEconomy.deposit(pluginName, uuid,
                    world == null ? "" : world,
                    normalizeCurrency(charge.currency()), charge.amount()));
        }
        return mapLegacyResponse(invokeLegacy("depositPlayer",
                new Class[]{OfflinePlayer.class, double.class},
                plugin.getServer().getOfflinePlayer(uuid), charge.amount().doubleValue()));
    }

    public TransactionResult deposit(Player player, BigDecimal amount, String currency) {
        BigDecimal safeAmount = amount == null ? BigDecimal.ZERO : amount.max(BigDecimal.ZERO);
        if (safeAmount.compareTo(BigDecimal.ZERO) <= 0) {
            return TransactionResult.success(BigDecimal.ZERO);
        }
        if (player == null || !hasProvider()) {
            return TransactionResult.failure("Economy provider missing.");
        }
        if (!supportsExactCurrency(currency)) {
            return TransactionResult.failure("Requested currency is unavailable.");
        }

        if (modernEconomy != null) {
            return mapModernResponse(modernEconomy.deposit(pluginName, player.getUniqueId(),
                    getWorldName(player), normalizeCurrency(currency), safeAmount));
        }

        if (!normalizeCurrency(currency).equals(defaultCurrency)) {
            return TransactionResult.failure("Currency deposit failed.");
        }
        return mapLegacyResponse(invokeLegacy("depositPlayer",
                new Class[]{OfflinePlayer.class, double.class},
                player, safeAmount.doubleValue()));
    }

    public BigDecimal getBalance(Player player) {
        return getBalance(player, defaultCurrency);
    }

    public BigDecimal getBalance(Player player, String currency) {
        if (player == null || !hasProvider()) {
            return BigDecimal.ZERO;
        }
        if (!supportsExactCurrency(currency)) {
            return BigDecimal.ZERO;
        }

        if (modernEconomy != null) {
            BigDecimal balance = modernEconomy.getBalance(pluginName, player.getUniqueId(),
                    getWorldName(player), normalizeCurrency(currency));
            return balance == null ? BigDecimal.ZERO : balance;
        }

        if (!normalizeCurrency(currency).equals(defaultCurrency)) {
            return BigDecimal.ZERO;
        }
        Object balance = invokeLegacy("getBalance", new Class[]{OfflinePlayer.class}, player);
        return balance instanceof Number number ? BigDecimal.valueOf(number.doubleValue()) : BigDecimal.ZERO;
    }

    public BigDecimal getBalance(UUID playerUuid, String worldName, String currency) {
        if (playerUuid == null || !hasProvider()) {
            return BigDecimal.ZERO;
        }
        if (!supportsExactCurrency(currency)) {
            return BigDecimal.ZERO;
        }

        if (modernEconomy != null) {
            BigDecimal balance = modernEconomy.getBalance(pluginName, playerUuid,
                    worldName == null ? "" : worldName, normalizeCurrency(currency));
            return balance == null ? BigDecimal.ZERO : balance;
        }

        if (!normalizeCurrency(currency).equals(defaultCurrency)) {
            return BigDecimal.ZERO;
        }
        OfflinePlayer offlinePlayer = plugin.getServer().getOfflinePlayer(playerUuid);
        Object balance = invokeLegacy("getBalance", new Class[]{OfflinePlayer.class}, offlinePlayer);
        return balance instanceof Number number ? BigDecimal.valueOf(number.doubleValue()) : BigDecimal.ZERO;
    }

    public CollectionResult collectMaximumAsDefault(UUID playerUuid, String worldName, BigDecimal requestedDefault, Iterable<String> currencies) {
        BigDecimal safeRequested = requestedDefault == null ? BigDecimal.ZERO : requestedDefault.max(BigDecimal.ZERO);
        if (safeRequested.compareTo(BigDecimal.ZERO) <= 0) {
            return new CollectionResult(BigDecimal.ZERO, BigDecimal.ZERO, Collections.emptyMap());
        }

        BigDecimal remainingDefault = safeRequested;
        BigDecimal collectedDefault = BigDecimal.ZERO;
        Map<String, BigDecimal> withdrawnAmounts = new LinkedHashMap<>();

        for (String currency : orderedCurrencies(currencies)) {
            if (remainingDefault.compareTo(BigDecimal.ZERO) <= 0) {
                break;
            }

            BigDecimal balance = getBalance(playerUuid, worldName, currency);
            if (balance.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }

            BigDecimal neededCurrency = normalizeCurrency(currency).equals(defaultCurrency)
                    ? remainingDefault
                    : convert(remainingDefault, defaultCurrency, currency);
            BigDecimal withdrawAmount = neededCurrency.min(balance).max(BigDecimal.ZERO);
            if (withdrawAmount.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }

            TransactionResult result = withdraw(playerUuid, worldName, new Charge(withdrawAmount, currency));
            if (!result.success()) {
                continue;
            }

            BigDecimal collectedInDefault = normalizeCurrency(currency).equals(defaultCurrency)
                    ? withdrawAmount
                    : convert(withdrawAmount, currency, defaultCurrency);
            if (collectedInDefault.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }

            withdrawnAmounts.merge(normalizeCurrency(currency), withdrawAmount, BigDecimal::add);
            collectedDefault = collectedDefault.add(collectedInDefault);
            remainingDefault = safeRequested.subtract(collectedDefault).max(BigDecimal.ZERO);
        }

        return new CollectionResult(safeRequested, collectedDefault, withdrawnAmounts);
    }

    public BigDecimal getTotalWealthAsDefault(UUID playerUuid, String worldName, Iterable<String> currencies) {
        if (playerUuid == null) {
            return BigDecimal.ZERO;
        }

        BigDecimal total = BigDecimal.ZERO;
        for (String currency : orderedCurrencies(currencies)) {
            BigDecimal balance = getBalance(playerUuid, worldName, currency);
            if (balance.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }

            String normalizedCurrency = normalizeCurrency(currency);
            BigDecimal asDefault = normalizedCurrency.equals(defaultCurrency)
                    ? balance
                    : convert(balance, normalizedCurrency, defaultCurrency);
            if (asDefault.compareTo(BigDecimal.ZERO) > 0) {
                total = total.add(asDefault);
            }
        }
        return total;
    }

    public BigDecimal convert(BigDecimal amount, String fromCurrency, String toCurrency) {
        BigDecimal safeAmount = amount == null ? BigDecimal.ZERO : amount;
        String normalizedFrom = normalizeCurrency(fromCurrency);
        String normalizedTo = normalizeCurrency(toCurrency);
        if (normalizedFrom.equals(normalizedTo)) {
            return safeAmount;
        }

        BigDecimal fromRate = exchangeRates.get(normalizedFrom);
        BigDecimal toRate = exchangeRates.get(normalizedTo);
        if (fromRate == null || toRate == null || toRate.compareTo(BigDecimal.ZERO) == 0) {
            return safeAmount;
        }

        BigDecimal baseAmount = safeAmount.multiply(fromRate);
        return baseAmount.divide(toRate, 8, RoundingMode.HALF_UP);
    }

    public void logConfiguredCurrencyStatus() {
        if (!hasProvider()) {
            return;
        }

        if (modernEconomy == null) {
            plugin.getLogger().info("Economy bridge is using legacy Vault compatibility mode. Only the configured default currency is available.");
            return;
        }

        if (!supportsMultiCurrency()) {
            plugin.getLogger().info("Economy provider does not advertise multi-currency support. Non-default currency operations are disabled.");
            return;
        }

        for (String currency : exchangeRates.keySet()) {
            if (!hasCurrency(currency)) {
                plugin.getLogger().warning("Configured currency id not found in VaultUnlocked provider: " + currency);
            }
        }
    }

    public boolean hasCurrency(String currency) {
        if (currency == null || currency.isBlank()) {
            return false;
        }
        if (modernEconomy == null) {
            return normalizeCurrency(currency).equals(defaultCurrency);
        }
        String resolved = normalizeCurrency(currency);
        // 货币提供方实现的 hasCurrency 可能不区分大小写。
        if (!currencies().contains(resolved)) {
            return false;
        }
        return modernEconomy.hasCurrency(resolved);
    }

    public boolean supportsMultiCurrency() {
        return modernEconomy != null && modernEconomy.hasMultiCurrencySupport();
    }

    public Collection<String> currencies() {
        if (modernEconomy == null) {
            return Collections.singleton(defaultCurrency);
        }
        Collection<String> currencies = modernEconomy.currencies();
        return currencies == null ? Collections.singleton(defaultCurrency) : List.copyOf(currencies);
    }

    private List<String> orderedCurrencies(Iterable<String> currencies) {
        LinkedHashSet<String> ordered = new LinkedHashSet<>();
        ordered.add(defaultCurrency);
        if (currencies != null) {
            for (String currency : currencies) {
                if (currency != null && !currency.isBlank()) {
                    String resolved = normalizeCurrency(currency);
                    if (exchangeRates.containsKey(resolved) && supportsExactCurrency(resolved)) {
                        ordered.add(resolved);
                    }
                }
            }
        }
        return new ArrayList<>(ordered);
    }

    private Object invokeLegacy(String methodName, Class<?>[] parameterTypes, Object... args) {
        if (legacyEconomy == null) {
            return null;
        }

        try {
            Method method = legacyEconomy.getClass().getMethod(methodName, parameterTypes);
            return method.invoke(legacyEconomy, args);
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    private TransactionResult mapModernResponse(EconomyResponse response) {
        if (response == null) {
            return TransactionResult.failure("Economy provider returned no response.");
        }
        return response.transactionSuccess()
                ? TransactionResult.success(response.balance)
                : TransactionResult.failure(response.errorMessage);
    }

    private TransactionResult mapLegacyResponse(Object response) {
        if (response == null) {
            return TransactionResult.failure("Economy provider returned no response.");
        }
        try {
            Method successMethod = response.getClass().getMethod("transactionSuccess");
            boolean success = (boolean) successMethod.invoke(response);
            Object rawBalance = response.getClass().getField("balance").get(response);
            BigDecimal balance = rawBalance instanceof Number number
                    ? BigDecimal.valueOf(number.doubleValue())
                    : BigDecimal.ZERO;
            String error = String.valueOf(response.getClass().getField("errorMessage").get(response));
            return success ? TransactionResult.success(balance) : TransactionResult.failure(error);
        } catch (ReflectiveOperationException ignored) {
            return TransactionResult.failure("Could not read the legacy economy response.");
        }
    }

    private String getWorldName(Player player) {
        return player.getWorld() != null ? player.getWorld().getName() : "";
    }

    private String normalizeCurrency(String currency) {
        if (currency == null || currency.isBlank()) {
            return defaultCurrency;
        }
        String normalized = currency.trim();
        if ("default".equals(normalized)) {
            return defaultCurrency;
        }
        return normalized;
    }
}
