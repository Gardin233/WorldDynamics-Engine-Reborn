package com.thatguycy.worlddynamicsengine.manager.background;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.manager.governance.ResidentManager;
import com.thatguycy.worlddynamicsengine.manager.storage.DataStorageManager;
import com.thatguycy.worlddynamicsengine.model.WDEresident;
import com.thatguycy.worlddynamicsengine.model.background.BackgroundStageSnapshot;
import java.io.File;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

/** Persists background-stage snapshots independently from the other resident data. */
public final class BackgroundStageStorage {
    private static final String CATEGORY = "background_stages";
    private static final String ACTIVE_TYPE_PATH = "storage.internal.active-type";

    private final WorldDynamicsEngine plugin;
    private final Map<Backend, DataStorageManager> databases = new EnumMap<>(Backend.class);
    private Backend activeBackend;

    public BackgroundStageStorage(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
    }

    /**
     * Imports legacy resident fields once, then copies the previous backend on storage-type changes.
     */
    public synchronized boolean reload(ResidentManager residents) {
        var config = plugin.getBackgroundConfig();
        if (config == null) {
            return false;
        }
        databases.clear();
        String configuredType = config.getString("storage.type", "sqlite");
        Backend target = configuredBackend(configuredType);
        boolean correctedType = Backend.parse(configuredType) == null;
        Backend previous = Backend.parse(config.getString(ACTIVE_TYPE_PATH, ""));
        boolean firstUse = previous == null;
        boolean switched = previous != null && previous != target;

        Map<String, BackgroundStageSnapshot> snapshots;
        if (switched) {
            snapshots = load(previous);
            save(target, snapshots);
        } else {
            snapshots = load(target);
            if (firstUse) {
                for (WDEresident resident : residents.getAllResidents()) {
                    BackgroundStageSnapshot legacy = BackgroundStageSnapshot.capture(resident);
                    if (legacy.hasSelectedData()) {
                        snapshots.putIfAbsent(resident.getUserUUID().toString(), legacy);
                    }
                }
                save(target, snapshots);
            }
        }

        boolean residentDataChanged = firstUse || switched || correctedType;
        for (Map.Entry<String, BackgroundStageSnapshot> entry : snapshots.entrySet()) {
            UUID uuid;
            try {
                uuid = UUID.fromString(entry.getKey());
            } catch (IllegalArgumentException exception) {
                plugin.getLogger().warning("Skipping invalid UUID in background-stage storage: "
                        + entry.getKey());
                continue;
            }
            BackgroundStageSnapshot snapshot = entry.getValue();
            WDEresident resident = residents.getResident(uuid);
            if (resident == null) {
                resident = new WDEresident(uuid, snapshot.username());
                residents.addResident(resident);
                residentDataChanged = true;
            } else if (!snapshot.serialize().equals(
                    BackgroundStageSnapshot.capture(resident).serialize())) {
                residentDataChanged = true;
            }
            snapshot.applyTo(resident);
        }

        if (firstUse || switched || correctedType) {
            config.set("storage.type", target.configValue);
            config.set(ACTIVE_TYPE_PATH, target.configValue);
            if (!plugin.saveBackgroundConfig()) {
                throw new IllegalStateException("Could not persist the active background-stage storage type.");
            }
            plugin.getLogger().info("Background-stage storage is using " + target.configValue + ".");
        }
        activeBackend = target;
        plugin.getDataStorageManager().markBackgroundStageDataExternalized();
        return residentDataChanged;
    }

    public synchronized void saveResidents(Iterable<WDEresident> residents) {
        Map<String, BackgroundStageSnapshot> snapshots = new LinkedHashMap<>();
        for (WDEresident resident : residents) {
            if (resident != null) {
                snapshots.put(resident.getUserUUID().toString(),
                        BackgroundStageSnapshot.capture(resident));
            }
        }
        save(currentBackend(), snapshots);
    }

    public synchronized void saveResident(WDEresident resident) {
        if (resident == null) {
            return;
        }
        Backend backend = currentBackend();
        BackgroundStageSnapshot snapshot = BackgroundStageSnapshot.capture(resident);
        if (backend == Backend.YAML) {
            Map<String, BackgroundStageSnapshot> snapshots = load(backend);
            snapshots.put(resident.getUserUUID().toString(), snapshot);
            save(backend, snapshots);
        } else {
            database(backend).saveEntity(CATEGORY, resident.getUserUUID().toString(), snapshot);
        }
    }

    private Backend currentBackend() {
        if (activeBackend != null) {
            return activeBackend;
        }
        activeBackend = configuredBackend(plugin.getBackgroundConfig() == null
                ? "sqlite" : plugin.getBackgroundConfig().getString("storage.type", "sqlite"));
        return activeBackend;
    }

    private Backend configuredBackend(String value) {
        Backend backend = Backend.parse(value);
        if (backend == null) {
            plugin.getLogger().warning("Invalid config/background/definitions.yml storage.type '" + value
                    + "'; using sqlite.");
            return Backend.SQLITE;
        }
        return backend;
    }

    private Map<String, BackgroundStageSnapshot> load(Backend backend) {
        if (backend != Backend.YAML) {
            Map<String, BackgroundStageSnapshot> loaded =
                    database(backend).loadStringKeyed(CATEGORY, BackgroundStageSnapshot.class);
            return new LinkedHashMap<>(loaded);
        }

        File file = yamlFile();
        Map<String, BackgroundStageSnapshot> result = new LinkedHashMap<>();
        if (!file.isFile()) {
            return result;
        }
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.load(file);
        } catch (IOException | InvalidConfigurationException exception) {
            throw new IllegalStateException("Could not load background-stage YAML: "
                    + exception.getMessage(), exception);
        }
        ConfigurationSection players = yaml.getConfigurationSection("players");
        if (players == null) {
            return result;
        }
        for (String key : players.getKeys(false)) {
            ConfigurationSection player = players.getConfigurationSection(key);
            if (player == null) {
                continue;
            }
            Map<String, Object> values = new LinkedHashMap<>(player.getValues(false));
            values.putIfAbsent("userUUID", key);
            try {
                BackgroundStageSnapshot snapshot = new BackgroundStageSnapshot(values);
                result.put(snapshot.userUUID().toString(), snapshot);
            } catch (RuntimeException exception) {
                plugin.getLogger().warning("Skipping invalid background-stage YAML entry " + key
                        + ": " + exception.getMessage());
            }
        }
        return result;
    }

    private void save(Backend backend, Map<String, BackgroundStageSnapshot> snapshots) {
        if (backend != Backend.YAML) {
            database(backend).saveStringKeyed(CATEGORY, snapshots);
            return;
        }

        File file = yamlFile();
        File parent = file.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IllegalStateException("Could not create background-stage data folder: "
                    + parent.getAbsolutePath());
        }
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("schema-version", 1);
        snapshots.forEach((key, snapshot) -> yaml.set("players." + key, snapshot.serialize()));
        File temporary = new File(parent, file.getName() + ".tmp");
        try {
            yaml.save(temporary);
            try {
                Files.move(temporary.toPath(), file.toPath(),
                        StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException exception) {
            try {
                Files.deleteIfExists(temporary.toPath());
            } catch (IOException cleanupException) {
                exception.addSuppressed(cleanupException);
            }
            throw new IllegalStateException("Could not save background-stage YAML: "
                    + exception.getMessage(), exception);
        }
    }

    private DataStorageManager database(Backend backend) {
        return databases.computeIfAbsent(backend, selected -> {
            DataStorageManager.StorageType sqlType = selected == Backend.MYSQL
                    ? DataStorageManager.StorageType.MYSQL : DataStorageManager.StorageType.SQLITE;
            String sqliteFile = plugin.getBackgroundConfig().getString("storage.sqlite.file");
            if (sqliteFile == null || sqliteFile.isBlank()) {
                sqliteFile = "data/background-stages.db";
            }
            DataStorageManager manager = new DataStorageManager(plugin, sqlType, sqliteFile);
            manager.initialize();
            return manager;
        });
    }

    private File yamlFile() {
        String relativePath = plugin.getBackgroundConfig().getString("storage.yaml.file");
        if (relativePath == null || relativePath.isBlank()) {
            relativePath = "data/background-stages.yml";
        }
        return new File(plugin.getDataFolder(), relativePath);
    }

    private enum Backend {
        SQLITE("sqlite"),
        MYSQL("mysql"),
        YAML("yaml");

        private final String configValue;

        Backend(String configValue) {
            this.configValue = configValue;
        }

        private static Backend parse(String value) {
            if (value == null) {
                return null;
            }
            for (Backend backend : values()) {
                if (backend.configValue.equalsIgnoreCase(value.trim())) {
                    return backend;
                }
            }
            return null;
        }
    }
}
