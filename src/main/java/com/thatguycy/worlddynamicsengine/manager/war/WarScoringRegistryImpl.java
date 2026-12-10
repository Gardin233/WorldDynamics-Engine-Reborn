package com.thatguycy.worlddynamicsengine.manager.war;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.api.war.WarScoringProvider;
import com.thatguycy.worlddynamicsengine.api.war.WarScoringRegistry;
import com.thatguycy.worlddynamicsengine.manager.organization.WarManager;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.Plugin;

/** Stores third-party score formats and delegates queries to the configured format. */
public final class WarScoringRegistryImpl implements WarScoringRegistry, Listener {
    private static final String DEFAULT_FORMAT_ID = "default";
    private static final String FORMAT_ID_PATTERN = "[a-z0-9_-]{1,48}";

    private final Plugin hostPlugin;
    private final Supplier<String> configuredFormat;
    private final BiFunction<String, String, OptionalDouble> defaultScoreDifference;
    private final Consumer<String> warningLogger;
    private final Map<String, RegisteredProvider> providers = new LinkedHashMap<>();
    private final java.util.Set<String> warnedFormats = new java.util.HashSet<>();

    public WarScoringRegistryImpl(WorldDynamicsEngine plugin, WarManager warManager) {
        this(plugin,
                () -> plugin.getWarConfig().getString("scoring.format", DEFAULT_FORMAT_ID),
                warManager::getNativeScoreDifference,
                plugin.getLogger()::warning);
    }

    WarScoringRegistryImpl(
            Plugin hostPlugin,
            Supplier<String> configuredFormat,
            BiFunction<String, String, OptionalDouble> defaultScoreDifference,
            Consumer<String> warningLogger) {
        this.hostPlugin = hostPlugin;
        this.configuredFormat = configuredFormat;
        this.defaultScoreDifference = defaultScoreDifference;
        this.warningLogger = warningLogger;
    }

    @Override
    public boolean register(Plugin owner, WarScoringProvider provider) {
        if (!hostPlugin.getServer().isPrimaryThread()
                || owner == null || owner == hostPlugin || provider == null) {
            return false;
        }

        String rawId;
        try {
            rawId = provider.id();
        } catch (RuntimeException exception) {
            warningLogger.accept("Rejected a war scoring format whose ID failed: " + exception.getMessage());
            return false;
        }
        String id = normalize(rawId);
        if (id == null || DEFAULT_FORMAT_ID.equals(id) || !id.equals(rawId)
                || providers.containsKey(id)) {
            warningLogger.accept("Rejected invalid or duplicate war scoring format ID: " + rawId);
            return false;
        }

        providers.put(id, new RegisteredProvider(owner, provider));
        warnedFormats.remove(id);
        return true;
    }

    @Override
    public boolean unregister(Plugin owner, String formatId) {
        if (!hostPlugin.getServer().isPrimaryThread() || owner == null) {
            return false;
        }
        String id = normalize(formatId);
        RegisteredProvider registered = id == null ? null : providers.get(id);
        if (registered == null || registered.owner() != owner) {
            return false;
        }
        providers.remove(id);
        warnedFormats.remove(id);
        return true;
    }

    @Override
    public List<String> registeredFormatIds() {
        List<String> ids = new ArrayList<>();
        ids.add(DEFAULT_FORMAT_ID);
        providers.keySet().stream().sorted().forEach(ids::add);
        return List.copyOf(ids);
    }

    @Override
    public String selectedFormatId() {
        String id = normalize(configuredFormat.get());
        return id == null ? DEFAULT_FORMAT_ID : id;
    }

    @Override
    public OptionalDouble scoreDifference(String firstSide, String secondSide) {
        if (!hostPlugin.getServer().isPrimaryThread()
                || firstSide == null || firstSide.isBlank()
                || secondSide == null || secondSide.isBlank()
                || firstSide.equalsIgnoreCase(secondSide)) {
            return OptionalDouble.empty();
        }

        String formatId = selectedFormatId();
        if (DEFAULT_FORMAT_ID.equals(formatId)) {
            return getDefaultScoreDifference(firstSide, secondSide);
        }

        RegisteredProvider registered = providers.get(formatId);
        if (registered == null) {
            warnOnce(formatId, "Selected war scoring format is not registered: " + formatId);
            return OptionalDouble.empty();
        }

        try {
            OptionalDouble result = registered.provider().scoreDifference(firstSide, secondSide);
            if (result == null) {
                warnOnce(formatId, "War scoring format returned null: " + formatId);
                return OptionalDouble.empty();
            }
            if (result.isPresent() && !Double.isFinite(result.getAsDouble())) {
                warnOnce(formatId, "War scoring format returned a non-finite difference: " + formatId);
                return OptionalDouble.empty();
            }
            return result;
        } catch (RuntimeException exception) {
            warnOnce(formatId, "War scoring format failed: " + formatId + " ("
                    + exception.getMessage() + ")");
            return OptionalDouble.empty();
        }
    }

    @EventHandler
    public void onPluginDisable(PluginDisableEvent event) {
        if (event.getPlugin() == hostPlugin) {
            return;
        }
        providers.entrySet().removeIf(entry -> entry.getValue().owner() == event.getPlugin());
    }

    private OptionalDouble getDefaultScoreDifference(String firstSide, String secondSide) {
        OptionalDouble result = defaultScoreDifference.apply(firstSide, secondSide);
        return result != null && result.isPresent() && Double.isFinite(result.getAsDouble())
                ? result
                : OptionalDouble.empty();
    }

    private void warnOnce(String formatId, String message) {
        if (warnedFormats.add(formatId)) {
            warningLogger.accept(message);
        }
    }

    private String normalize(String id) {
        if (id == null || id.isBlank()) {
            return null;
        }
        String normalized = id.trim().toLowerCase(Locale.ROOT);
        return normalized.matches(FORMAT_ID_PATTERN) ? normalized : null;
    }

    private record RegisteredProvider(Plugin owner, WarScoringProvider provider) {}
}
