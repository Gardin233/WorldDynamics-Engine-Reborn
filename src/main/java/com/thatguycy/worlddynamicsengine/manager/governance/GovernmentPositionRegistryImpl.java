package com.thatguycy.worlddynamicsengine.manager.governance;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.api.government.GovernmentPosition;
import com.thatguycy.worlddynamicsengine.api.government.GovernmentPositionRegistry;
import com.thatguycy.worlddynamicsengine.model.WDEnation;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.permissions.PermissionAttachment;
import org.bukkit.plugin.Plugin;

/**
 * 管理内置及扩展提供的国家政府职位，并将成员名册保存到国家数据。
 */
public final class GovernmentPositionRegistryImpl implements GovernmentPositionRegistry, Listener {
    public static final String PARLIAMENTARIAN = "parliamentarian";
    public static final String DIPLOMAT = "diplomat";
    public static final String MARSHAL = "marshal";
    public static final String REGENT = "regent";
    public static final String TREASURER = "treasurer";
    public static final String STATE_MINISTER = "state_minister";
    public static final String CHRONICLER = "chronicler";
    private static final List<BuiltInPosition> BUILT_IN_POSITIONS = List.of(
            new BuiltInPosition(DIPLOMAT, "外交官", 1),
            new BuiltInPosition(PARLIAMENTARIAN, "议员", 3),
            new BuiltInPosition(MARSHAL, "元帅", 1),
            new BuiltInPosition(REGENT, "摄政", 1),
            new BuiltInPosition(TREASURER, "财务总管", 1),
            new BuiltInPosition(STATE_MINISTER, "国教大臣", 1),
            new BuiltInPosition(CHRONICLER, "史官", 1));

    private final WorldDynamicsEngine plugin;
    private final NationManager nations;
    private final Map<String, GovernmentPosition> positions = new LinkedHashMap<>();
    private final Map<String, Plugin> owners = new LinkedHashMap<>();
    private final Map<UUID, PermissionAttachment> permissionAttachments = new LinkedHashMap<>();

    public GovernmentPositionRegistryImpl(WorldDynamicsEngine plugin, NationManager nations) {
        this.plugin = plugin;
        this.nations = nations;
        reloadBuiltInDefinitions();
        registerLifecycleEvents();
        refreshAllOnlinePermissions();
    }

    /**
     * 从每个内置职位的独立 YAML 文件重新读取职位元数据与权限。
     */
    public void reloadBuiltInDefinitions() {
        for (BuiltInPosition builtIn : BUILT_IN_POSITIONS) {
            Plugin owner = owners.get(builtIn.id());
            if (owner != null && owner != plugin) {
                continue;
            }
            GovernmentPosition position = loadBuiltInDefinition(builtIn);
            positions.put(position.id(), position);
            owners.put(position.id(), plugin);
        }
        refreshAllOnlinePermissions();
    }

    /**
     * 在插件启用和运行时重载后重新注册职位生命周期事件。
     */
    public void registerLifecycleEvents() {
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    /**
     * 为所有在线玩家重新计算政府职位权限节点。
     */
    public void refreshAllOnlinePermissions() {
        if (!plugin.getServer().isPrimaryThread()) {
            plugin.getServer().getScheduler().runTask(plugin, this::refreshAllOnlinePermissions);
            return;
        }
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            refreshPlayerPermissions(player);
        }
    }

    /**
     * 根据玩家担任的职位向 Bukkit 分配权限节点。
     *
     * @param player 在线玩家
     */
    public void refreshPlayerPermissions(Player player) {
        if (player == null) {
            return;
        }
        if (!plugin.getServer().isPrimaryThread()) {
            plugin.getServer().getScheduler().runTask(plugin, () -> refreshPlayerPermissions(player));
            return;
        }
        if (!player.isOnline()) {
            return;
        }
        Set<String> permissionNodes = new LinkedHashSet<>();
        var residentManager = plugin.getResidentManager();
        var residentData = residentManager == null ? null : residentManager.getResident(player.getUniqueId());
        try {
            var townyResident = com.palmergames.bukkit.towny.TownyUniverse.getInstance()
                    .getResident(player.getUniqueId());
            if (townyResident != null && townyResident.hasTown() && townyResident.getTown().hasNation()) {
                String nationName = townyResident.getTown().getNation().getName();
                WDEnation nation = nations.getNation(nationName);
                if (nation != null && nations.isNationLeader(nationName, player.getName())) {
                    permissionNodes.add(GovernmentPositionRegistry.PERMISSION_NATION_EXECUTIVE);
                    permissionNodes.add(GovernmentPositionRegistry.PERMISSION_LEADER_CHANGE);
                    permissionNodes.add(GovernmentPositionRegistry.PERMISSION_GOVERNMENT_CHANGE);
                    positions.values().forEach(position -> permissionNodes.addAll(position.permissionNodes()));
                } else if (nation != null) {
                    if (residentData != null && residentData.hasFlag("diplomat")) {
                        permissionNodes.add(GovernmentPositionRegistry.PERMISSION_DIPLOMATIC_LETTER);
                    }
                    for (GovernmentPosition position : positions.values()) {
                        if (hasPosition(nationName, player.getName(), position.id())) {
                            Set<String> roleNodes = position.permissionNodes();
                            permissionNodes.addAll(roleNodes);
                            if (roleNodes.contains(GovernmentPositionRegistry.PERMISSION_NATION_EXECUTIVE)) {
                                positions.values().stream()
                                        .flatMap(registered -> registered.permissionNodes().stream())
                                        .filter(node -> !isProtectedExecutiveNode(node))
                                        .forEach(permissionNodes::add);
                            }
                        }
                    }
                }
            }
        } catch (Exception ignored) {
        }
        clearPlayerPermissions(player);
        if (permissionNodes.isEmpty()) {
            return;
        }
        PermissionAttachment attachment = player.addAttachment(plugin);
        permissionNodes.forEach(node -> attachment.setPermission(node, true));
        permissionAttachments.put(player.getUniqueId(), attachment);
    }

    /**
     * 移除玩家本插件分配的职位权限节点。
     *
     * @param player 离线或在线玩家对象
     */
    public void clearPlayerPermissions(Player player) {
        if (player == null) {
            return;
        }
        PermissionAttachment attachment = permissionAttachments.remove(player.getUniqueId());
        if (attachment != null) {
            attachment.remove();
        }
    }

    /**
     * 清理所有在线玩家的职位权限附件。
     */
    public void clearAllPermissionAttachments() {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            clearPlayerPermissions(player);
        }
        permissionAttachments.clear();
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        plugin.getServer().getScheduler().runTask(plugin,
                () -> refreshPlayerPermissions(event.getPlayer()));
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        clearPlayerPermissions(event.getPlayer());
    }

    private GovernmentPosition loadBuiltInDefinition(BuiltInPosition builtIn) {
        String resourcePath = "config/political/positions/" + builtIn.id() + ".yml";
        File file = new File(plugin.getDataFolder(), resourcePath);
        if (!file.exists()) {
            try {
                plugin.saveResource(resourcePath, false);
            } catch (IllegalArgumentException exception) {
                plugin.getLogger().warning("Missing bundled government position resource: " + resourcePath);
            }
        }

        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        try (InputStream input = plugin.getResource(resourcePath)) {
            if (input != null) {
                YamlConfiguration defaults = YamlConfiguration.loadConfiguration(
                        new InputStreamReader(input, StandardCharsets.UTF_8));
                boolean changed = false;
                for (String key : List.of("id", "displayName", "defaultMaximum", "permissions")) {
                    if (!config.contains(key) && defaults.contains(key)) {
                        config.set(key, defaults.get(key));
                        changed = true;
                    }
                }
                if (changed) {
                    config.save(file);
                }
            }
        } catch (Exception exception) {
            plugin.getLogger().warning("Could not merge defaults for " + resourcePath + ": "
                    + exception.getMessage());
        }

        String configuredId = config.getString("id", builtIn.id());
        if (!builtIn.id().equalsIgnoreCase(configuredId)) {
            plugin.getLogger().warning("Ignoring mismatched ID in " + resourcePath + "; expected "
                    + builtIn.id() + ".");
        }
        String displayName = config.getString("displayName", builtIn.displayName());
        if (displayName == null || displayName.isBlank()) {
            plugin.getLogger().warning("Empty displayName in " + resourcePath + "; using the built-in name.");
            displayName = builtIn.displayName();
        }
        int defaultMaximum = Math.max(1, config.getInt("defaultMaximum", builtIn.defaultMaximum()));
        List<String> configuredPermissions = config.getStringList("permissions");
        Set<String> permissionNodes = configuredPermissions.stream()
                .map(GovernmentPositionRegistry::permissionNodeFor)
                .filter(node -> !node.isBlank())
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        if (!new ArrayList<>(permissionNodes).equals(configuredPermissions)) {
            config.set("permissions", new ArrayList<>(permissionNodes));
            try {
                config.save(file);
            } catch (Exception exception) {
                plugin.getLogger().warning("Could not migrate permission nodes in " + resourcePath + ": "
                        + exception.getMessage());
            }
        }
        Set<String> capabilities = permissionNodes.stream()
                .map(GovernmentPositionRegistry::capabilityForPermissionNode)
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        try {
            return new GovernmentPosition(builtIn.id(), displayName, defaultMaximum, capabilities);
        } catch (IllegalArgumentException exception) {
            plugin.getLogger().warning("Invalid government position definition in " + resourcePath + ": "
                    + exception.getMessage());
            return new GovernmentPosition(builtIn.id(), builtIn.displayName(), builtIn.defaultMaximum(), Set.of());
        }
    }

    private record BuiltInPosition(String id, String displayName, int defaultMaximum) {}

    @Override
    public boolean register(Plugin owner, GovernmentPosition position) {
        if (owner == null || position == null || positions.containsKey(position.id())) {
            return false;
        }
        positions.put(position.id(), position);
        owners.put(position.id(), owner);
        refreshAllOnlinePermissions();
        return true;
    }

    @Override
    public boolean unregister(Plugin owner, String positionId) {
        String id = normalize(positionId);
        if (owner == null || id == null || owners.get(id) != owner || owner == plugin) {
            return false;
        }
        owners.remove(id);
        positions.remove(id);
        reconcileMissingDefinitions();
        return true;
    }

    @Override
    public GovernmentPosition getPosition(String positionId) {
        String id = normalize(positionId);
        return id == null ? null : positions.get(id);
    }

    @Override
    public List<GovernmentPosition> getPositions() {
        return List.copyOf(positions.values());
    }

    @Override
    public List<String> getMembers(String nationName, String positionId) {
        WDEnation nation = nations.getNation(nationName);
        String id = normalize(positionId);
        return nation == null || id == null
                ? List.of()
                : nation.getGovernmentPositionMembers(id).stream()
                        .filter(member -> nations.isNationResidentCandidate(nation, member))
                        .toList();
    }

    @Override
    public int getMaximumMembers(String nationName, String positionId) {
        WDEnation nation = nations.getNation(nationName);
        GovernmentPosition position = getPosition(positionId);
        if (nation == null || position == null) {
            return 0;
        }
        if (PARLIAMENTARIAN.equals(position.id())) {
            int minimum = Math.max(1, plugin.getNationConfig().getInt("government.parliament.minimumMembers", 3));
            double ratio = Math.max(0D, Math.min(1D,
                    plugin.getNationConfig().getDouble("government.parliament.maximumPopulationRatio", 0.2D)));
            return calculateParliamentSeatLimit(nations.getNationPopulation(nationName), minimum, ratio);
        }
        var governmentRegistry = plugin.getNationGovernmentRegistry();
        int configuredMaximum = governmentRegistry == null ? -1
                : governmentRegistry.getConfiguredPositionMaximumMembers(
                        nation.getGovernmentType(), position.id());
        return configuredMaximum >= 0
                ? configuredMaximum : Math.max(0, position.defaultMaximum());
    }

    @Override
    public boolean hasPosition(String nationName, String playerName, String positionId) {
        if (playerName == null || playerName.isBlank() || getPosition(positionId) == null) {
            return false;
        }
        WDEnation nation = nations.getNation(nationName);
        return nation != null && nations.isNationResidentCandidate(nation, playerName)
                && getMembers(nationName, positionId).stream().anyMatch(name -> name.equalsIgnoreCase(playerName));
    }

    @Override
    public boolean hasCapability(String nationName, String playerName, String capability) {
        if (playerName == null || playerName.isBlank() || capability == null) {
            return false;
        }
        if (nations.isNationLeader(nationName, playerName)) {
            return true;
        }
        String permissionNode = GovernmentPositionRegistry.permissionNodeFor(capability);
        Player player = plugin.getServer().getPlayerExact(playerName);
        if (player != null) {
            WDEnation nation = nations.getNation(nationName);
            return nation != null && nations.isNationResidentCandidate(nation, playerName)
                    && player.hasPermission(permissionNode);
        }
        return hasPositionPermission(nationName, playerName, permissionNode);
    }

    private boolean hasPositionPermission(String nationName, String playerName, String permissionNode) {
        return positions.values().stream()
                .filter(position -> position.permissionNodes().contains(permissionNode)
                        || position.permissionNodes().contains(GovernmentPositionRegistry.PERMISSION_NATION_EXECUTIVE)
                                && !isProtectedExecutiveNode(permissionNode))
                .anyMatch(position -> hasPosition(nationName, playerName, position.id()));
    }

    private boolean isProtectedExecutiveNode(String permissionNode) {
        return GovernmentPositionRegistry.PERMISSION_LEADER_CHANGE.equals(permissionNode)
                || GovernmentPositionRegistry.PERMISSION_GOVERNMENT_CHANGE.equals(permissionNode);
    }

    @Override
    public boolean appoint(String nationName, String positionId, String playerName) {
        WDEnation nation = nations.getNation(nationName);
        if (nations.requiresGovernmentPositionElection(nation)) {
            return false;
        }
        return appointPositionMember(nation, positionId, playerName);
    }

    /**
     * 完成职位选举后任命当选者；仅供投票结算流程调用。
     *
     * @param nationName 国家名称
     * @param positionId 职位 ID
     * @param playerName 当选者名称
     * @return 任命成功时返回 true
     */
    boolean appointAfterElection(String nationName, String positionId, String playerName) {
        return appointPositionMember(nations.getNation(nationName), positionId, playerName);
    }

    private boolean appointPositionMember(WDEnation nation, String positionId, String playerName) {
        GovernmentPosition position = getPosition(positionId);
        if (nation == null || position == null || playerName == null || playerName.isBlank()
                || !nations.isNationResidentCandidate(nation, playerName)) {
            return false;
        }
        List<String> members = nation.getGovernmentPositionMembers(position.id());
        if (members.stream().anyMatch(name -> name.equalsIgnoreCase(playerName))) {
            return false;
        }
        if (activeMemberCount(nation, members) >= getMaximumMembers(nation.getNationName(), position.id())) {
            return false;
        }
        members.add(playerName);
        nations.saveNations();
        return true;
    }

    @Override
    public boolean dismiss(String nationName, String positionId, String playerName) {
        WDEnation nation = nations.getNation(nationName);
        GovernmentPosition position = getPosition(positionId);
        if (nation == null || position == null || playerName == null) {
            return false;
        }
        List<String> members = nation.getGovernmentPositionMembers(position.id());
        boolean removed = members.removeIf(name -> name.equalsIgnoreCase(playerName));
        if (!removed) {
            return false;
        }
        if ("MONARCHIC_PARLIAMENT".equalsIgnoreCase(nation.getGovernmentType())
                && PARLIAMENTARIAN.equals(position.id())
                && activeMemberCount(nation, members) < getParliamentMinimumMembers()) {
            members.add(playerName);
            return false;
        }
        nations.saveNations();
        return true;
    }

    public int getParliamentMinimumMembers() {
        return Math.max(1, plugin.getNationConfig().getInt("government.parliament.minimumMembers", 3));
    }

    private int activeMemberCount(WDEnation nation, List<String> members) {
        return (int) members.stream().filter(member -> nations.isNationResidentCandidate(nation, member)).count();
    }

    /**
     * 按人口比例向上取整计算议员席位上限，同时保留法定最低席位。
     *
     * @param population 全国居民人数
     * @param minimumMembers 最低议员数
     * @param maximumPopulationRatio 全国人口占比
     * @return 议员席位上限
     */
    public static int calculateParliamentSeatLimit(int population, int minimumMembers,
                                                   double maximumPopulationRatio) {
        int minimum = Math.max(1, minimumMembers);
        double ratio = Double.isFinite(maximumPopulationRatio)
                ? Math.max(0D, Math.min(1D, maximumPopulationRatio)) : 0D;
        return Math.max(minimum, (int) Math.ceil(Math.max(0, population) * ratio));
    }

    public Map<String, Plugin> getRegisteredOwners() {
        return Map.copyOf(owners);
    }

    /**
     * 将已不存在的职位定义从各国名册移除，使原成员回归平民身份。
     */
    public void reconcileMissingDefinitions() {
        boolean changed = false;
        for (WDEnation nation : nations.getAllNations()) {
            for (String positionId : new ArrayList<>(nation.getGovernmentPositionMembers().keySet())) {
                if (getPosition(positionId) == null) {
                    nation.getGovernmentPositionMembers().remove(positionId);
                    nations.cancelGovernmentPositionElection(nation, positionId);
                    changed = true;
                }
            }
        }
        if (changed) {
            nations.saveNations();
            refreshAllOnlinePermissions();
        }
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
            positions.remove(entry.getKey());
            return true;
        });
        if (removed) {
            reconcileMissingDefinitions();
            refreshAllOnlinePermissions();
        }
    }

    private String normalize(String id) {
        return id == null || id.isBlank() ? null : id.toLowerCase(Locale.ROOT);
    }
}
