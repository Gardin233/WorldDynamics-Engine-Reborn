package com.thatguycy.worlddynamicsengine.manager.governance;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.api.government.NationGovernment;
import com.thatguycy.worlddynamicsengine.api.government.NationGovernmentRegistry;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.Plugin;

/**
 * 管理内置和第三方国家政体定义，并保护仍在使用中的政体不被注销。
 */
public final class NationGovernmentRegistryImpl implements NationGovernmentRegistry, Listener {
    private final WorldDynamicsEngine plugin;
    private final NationManager nationManager;
    private final Map<String, NationGovernment> governments = new LinkedHashMap<>();
    private final Map<String, Map<String, Integer>> positionLimits = new LinkedHashMap<>();
    private final Map<String, Plugin> owners = new LinkedHashMap<>();
    private static final List<BuiltInGovernment> BUILT_IN_GOVERNMENTS = List.of(
            new BuiltInGovernment("DICTATORSHIP", "独裁制",
                    NationGovernment.LeaderSelection.DIRECT_APPOINTMENT,
                    NationGovernment.VoterEligibility.ALL_NATION_RESIDENTS, ""),
            new BuiltInGovernment("DEMOCRACY", "民主制",
                    NationGovernment.LeaderSelection.SCHEDULED_ELECTION,
                    NationGovernment.VoterEligibility.ALL_NATION_RESIDENTS, ""),
            new BuiltInGovernment("NOBLE_COUNCIL", "贵族议会制",
                    NationGovernment.LeaderSelection.APPROVAL_VOTE,
                    NationGovernment.VoterEligibility.TOWN_LEADERS, ""),
            new BuiltInGovernment("MONARCHIC_PARLIAMENT", "君主议会制",
                    NationGovernment.LeaderSelection.LIFELONG,
                    NationGovernment.VoterEligibility.POSITION_HOLDERS, "parliamentarian"));

    public NationGovernmentRegistryImpl(WorldDynamicsEngine plugin, NationManager nationManager) {
        this.plugin = plugin;
        this.nationManager = nationManager;
        reloadBuiltInGovernments();
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    /**
     * 从政体目录重新读取内置定义和席位配置。
     */
    public void reloadBuiltInGovernments() {
        for (BuiltInGovernment builtIn : BUILT_IN_GOVERNMENTS) {
            Plugin owner = owners.get(builtIn.id());
            if (owner != null && owner != plugin) {
                continue;
            }
            LoadedGovernment loaded = loadBuiltInGovernment(builtIn);
            governments.put(loaded.government().id(), loaded.government());
            positionLimits.put(loaded.government().id(), loaded.positionLimits());
            owners.put(loaded.government().id(), plugin);
        }
        governments.forEach((id, government) -> {
            if (owners.get(id) != plugin) {
                positionLimits.put(id, loadExternalPositionLimits(government));
            }
        });
        plugin.clearMigratedBuiltInGovernmentPositionLimits();
    }

    private LoadedGovernment loadBuiltInGovernment(BuiltInGovernment builtIn) {
        String resourcePath = "config/political/governments/"
                + builtIn.id().toLowerCase(Locale.ROOT) + ".yml";
        File file = new File(plugin.getDataFolder(), resourcePath);
        if (!file.exists()) {
            try {
                plugin.saveResource(resourcePath, false);
            } catch (IllegalArgumentException exception) {
                plugin.getLogger().warning("Missing bundled government resource: " + resourcePath);
            }
        }

        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        YamlConfiguration defaults = loadBundledDefaults(resourcePath);
        boolean changed = mergeGovernmentDefaults(config, defaults);
        changed |= migrateLegacyPositionLimits(config, defaults, builtIn.id());
        if (changed) {
            saveGovernmentConfig(config, file, resourcePath);
        }

        String configuredId = config.getString("id", builtIn.id());
        if (!builtIn.id().equalsIgnoreCase(configuredId)) {
            plugin.getLogger().warning("Ignoring mismatched ID in " + resourcePath + "; expected "
                    + builtIn.id() + ".");
        }
        String displayName = config.getString("displayName", builtIn.displayName());
        NationGovernment government;
        try {
            government = new NationGovernment(builtIn.id(), displayName,
                    readEnum(config.getString("leaderSelection"), builtIn.leaderSelection(),
                            NationGovernment.LeaderSelection.class, resourcePath, "leaderSelection"),
                    readEnum(config.getString("voterEligibility"), builtIn.voterEligibility(),
                            NationGovernment.VoterEligibility.class, resourcePath, "voterEligibility"),
                    config.getString("voterPositionId", builtIn.voterPositionId()));
        } catch (IllegalArgumentException exception) {
            plugin.getLogger().warning("Invalid government definition in " + resourcePath + ": "
                    + exception.getMessage());
            government = new NationGovernment(builtIn.id(), builtIn.displayName(),
                    builtIn.leaderSelection(), builtIn.voterEligibility(), builtIn.voterPositionId());
        }
        return new LoadedGovernment(government, readPositionLimits(config));
    }

    private YamlConfiguration loadBundledDefaults(String resourcePath) {
        try (InputStream input = plugin.getResource(resourcePath)) {
            if (input == null) {
                return new YamlConfiguration();
            }
            return YamlConfiguration.loadConfiguration(
                    new InputStreamReader(input, StandardCharsets.UTF_8));
        } catch (Exception exception) {
            plugin.getLogger().warning("Could not load bundled defaults for " + resourcePath + ": "
                    + exception.getMessage());
            return new YamlConfiguration();
        }
    }

    private boolean mergeGovernmentDefaults(YamlConfiguration config, YamlConfiguration defaults) {
        boolean changed = false;
        for (String key : List.of("id", "displayName", "leaderSelection", "voterEligibility",
                "voterPositionId", "seatMigrationVersion")) {
            if (!config.contains(key) && defaults.contains(key)) {
                config.set(key, defaults.get(key));
                changed = true;
            }
        }
        ConfigurationSection defaultPositions = defaults.getConfigurationSection("positions");
        if (defaultPositions != null) {
            for (String positionId : defaultPositions.getKeys(false)) {
                String path = "positions." + positionId;
                if (!config.contains(path)) {
                    config.set(path, defaultPositions.get(path));
                    changed = true;
                }
            }
        }
        return changed;
    }

    private boolean migrateLegacyPositionLimits(YamlConfiguration config,
                                                YamlConfiguration defaults,
                                                String governmentId) {
        if (config.getInt("seatMigrationVersion", 0) >= 1) {
            return false;
        }
        FileConfiguration nationConfig = plugin.getNationConfig();
        ConfigurationSection defaultPositions = defaults.getConfigurationSection("positions");
        if (defaults.getString("id") == null || defaultPositions == null) {
            return false;
        }
        if (nationConfig != null) {
            for (String positionId : defaultPositions.getKeys(false)) {
                String oldPath = "government.positions." + governmentId.toLowerCase(Locale.ROOT)
                        + "." + positionId;
                String newPath = "positions." + positionId;
                if (!nationConfig.contains(oldPath)) {
                    continue;
                }
                int defaultValue = defaults.getInt(newPath, 1);
                int currentValue = config.getInt(newPath, defaultValue);
                if (currentValue == defaultValue) {
                    config.set(newPath, nationConfig.getInt(oldPath, defaultValue));
                }
            }
        }
        config.set("seatMigrationVersion", 1);
        return true;
    }

    private <T extends Enum<T>> T readEnum(String value, T fallback, Class<T> enumType,
                                           String resourcePath, String key) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Enum.valueOf(enumType, value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            plugin.getLogger().warning("Invalid " + key + " in " + resourcePath + "; using " + fallback + ".");
            return fallback;
        }
    }

    private Map<String, Integer> readPositionLimits(YamlConfiguration config) {
        Map<String, Integer> limits = new LinkedHashMap<>();
        ConfigurationSection section = config.getConfigurationSection("positions");
        if (section == null) {
            return limits;
        }
        for (String positionId : section.getKeys(false)) {
            limits.put(positionId.toLowerCase(Locale.ROOT),
                    Math.max(0, section.getInt(positionId, 1)));
        }
        return limits;
    }

    private boolean saveGovernmentConfig(YamlConfiguration config, File file, String resourcePath) {
        try {
            File parent = file.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                throw new java.io.IOException("Could not create " + parent.getAbsolutePath());
            }
            config.save(file);
            return true;
        } catch (Exception exception) {
            plugin.getLogger().warning("Could not save government defaults for " + resourcePath + ": "
                    + exception.getMessage());
            return false;
        }
    }

    private record BuiltInGovernment(String id, String displayName,
                                     NationGovernment.LeaderSelection leaderSelection,
                                     NationGovernment.VoterEligibility voterEligibility,
                                     String voterPositionId) {}

    private record LoadedGovernment(NationGovernment government, Map<String, Integer> positionLimits) {}

    @Override
    public boolean register(Plugin owner, NationGovernment government) {
        if (!plugin.getServer().isPrimaryThread() || owner == null || owner == plugin || government == null
                || governments.containsKey(government.id())) {
            return false;
        }
        governments.put(government.id(), government);
        owners.put(government.id(), owner);
        positionLimits.put(government.id(), loadExternalPositionLimits(government));
        return true;
    }

    @Override
    public boolean unregister(Plugin owner, String governmentId) {
        String id = normalize(governmentId);
        if (!plugin.getServer().isPrimaryThread() || owner == null || owner == plugin
                || id == null || owners.get(id) != owner) {
            return false;
        }
        boolean inUse = nationManager.getAllNations().stream()
                .anyMatch(nation -> id.equalsIgnoreCase(nation.getGovernmentType()));
        if (inUse) {
            return false;
        }
        owners.remove(id);
        governments.remove(id);
        positionLimits.remove(id);
        return true;
    }

    @Override
    public NationGovernment getGovernment(String governmentId) {
        String id = normalize(governmentId);
        return id == null ? null : governments.get(id);
    }

    @Override
    public List<NationGovernment> getGovernments() {
        return List.copyOf(governments.values());
    }

    /**
     * 获取政体文件中配置的职位席位上限。
     *
     * @param governmentId 政体 ID
     * @param positionId 职位 ID
     * @return 已配置上限；未配置时返回 -1
     */
    @Override
    public int getConfiguredPositionMaximumMembers(String governmentId, String positionId) {
        String government = normalize(governmentId);
        String position = positionId == null ? null : positionId.trim().toLowerCase(Locale.ROOT);
        if (government == null || position == null) {
            return -1;
        }
        return positionLimits.getOrDefault(government, Map.of()).getOrDefault(position, -1);
    }

    private Map<String, Integer> loadExternalPositionLimits(NationGovernment government) {
        String governmentId = government.id();
        String resourcePath = "config/political/governments/"
                + governmentId.toLowerCase(Locale.ROOT) + ".yml";
        File file = new File(plugin.getDataFolder(), resourcePath);
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        FileConfiguration nationConfig = plugin.getNationConfig();
        ConfigurationSection legacyPositions = nationConfig == null ? null
                : nationConfig.getConfigurationSection(
                        "government.positions." + governmentId.toLowerCase(Locale.ROOT));
        boolean changed = false;
        if (legacyPositions != null && config.getInt("seatMigrationVersion", 0) < 1) {
            for (String positionId : legacyPositions.getKeys(false)) {
                String positionPath = "positions." + positionId;
                if (!config.contains(positionPath)) {
                    config.set(positionPath, legacyPositions.get(positionId));
                    changed = true;
                }
            }
            if (!config.contains("id")) {
                config.set("id", government.id());
                changed = true;
            }
            if (!config.contains("displayName")) {
                config.set("displayName", government.displayName());
                changed = true;
            }
            if (!config.contains("leaderSelection")) {
                config.set("leaderSelection", government.leaderSelection().name());
                changed = true;
            }
            if (!config.contains("voterEligibility")) {
                config.set("voterEligibility", government.voterEligibility().name());
                changed = true;
            }
            if (!config.contains("voterPositionId")) {
                config.set("voterPositionId", government.voterPositionId());
                changed = true;
            }
            config.set("seatMigrationVersion", 1);
            changed = true;
        }
        boolean saved = !changed || saveGovernmentConfig(config, file, resourcePath);
        if (saved && config.getInt("seatMigrationVersion", 0) >= 1) {
            plugin.clearMigratedGovernmentPositionLimits(governmentId);
        }
        return Map.copyOf(readPositionLimits(config));
    }

    /**
     * 将没有有效政体定义的国家恢复为独裁制，并清除失效的议员身份和选举状态。
     */
    public void reconcileMissingDefinitions() {
        boolean changed = false;
        for (var nation : nationManager.getAllNations()) {
            if (getGovernment(nation.getGovernmentType()) != null) {
                continue;
            }
            nationManager.cancelGovernmentPositionElections(nation);
            nation.setGovernmentType("DICTATORSHIP");
            nation.getGovernmentPositionMembers().remove("parliamentarian");
            nation.setPendingGovernmentLeader("None");
            nation.setGovernmentLeaderVotes(new HashMap<>());
            nation.setGovernmentLeaderCandidates(new ArrayList<>());
            nation.setGovernmentLeaderBallots(new HashMap<>());
            nation.setElectionEndAt(0L);
            nation.setPendingArmyCommander("None");
            nation.setArmyCommanderVotes(new HashMap<>());
            nation.setArmyCommanderCandidates(new ArrayList<>());
            nation.setArmyCommanderBallots(new HashMap<>());
            nation.setArmyElectionEndAt(0L);
            changed = true;
        }
        if (changed) {
            nationManager.saveNations();
        }
    }

    /**
     * 获取政体注册者，供插件生命周期与诊断使用。
     *
     * @param governmentId 政体 ID
     * @return 注册插件；未知时返回 null
     */
    public Plugin getOwner(String governmentId) {
        String id = normalize(governmentId);
        return id == null ? null : owners.get(id);
    }

    @EventHandler
    public void onPluginDisable(PluginDisableEvent event) {
        if (event.getPlugin() == plugin) {
            return;
        }
        boolean removed = owners.entrySet().removeIf(entry -> {
            if (entry.getValue() != event.getPlugin()) {
                return false;
            }
            governments.remove(entry.getKey());
            positionLimits.remove(entry.getKey());
            return true;
        });
        if (removed) {
            reconcileMissingDefinitions();
        }
    }

    private String normalize(String id) {
        return id == null || id.isBlank() ? null : id.trim().toUpperCase(Locale.ROOT);
    }
}
