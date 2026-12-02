package com.thatguycy.worlddynamicsengine.manager.governance;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.api.government.GovernmentPosition;
import com.thatguycy.worlddynamicsengine.api.government.GovernmentPositionRegistry;
import com.thatguycy.worlddynamicsengine.model.WDEnation;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.bukkit.plugin.Plugin;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;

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

    private final WorldDynamicsEngine plugin;
    private final NationManager nations;
    private final Map<String, GovernmentPosition> positions = new LinkedHashMap<>();
    private final Map<String, Plugin> owners = new LinkedHashMap<>();

    public GovernmentPositionRegistryImpl(WorldDynamicsEngine plugin, NationManager nations) {
        this.plugin = plugin;
        this.nations = nations;
        registerBuiltIn(new GovernmentPosition(DIPLOMAT, "外交官", 1, Set.of(CAPABILITY_DIPLOMATIC_LETTER)));
        registerBuiltIn(new GovernmentPosition(PARLIAMENTARIAN, "议员", 3, Set.of(CAPABILITY_PARLIAMENT_VOTE)));
        registerBuiltIn(new GovernmentPosition(MARSHAL, "元帅", 1, Set.of(CAPABILITY_MARSHAL_TELEPORT)));
        registerBuiltIn(new GovernmentPosition(REGENT, "摄政", 1,
                Set.of(CAPABILITY_ALL_EXCEPT_LEADER_CHANGE)));
        registerBuiltIn(new GovernmentPosition(TREASURER, "财务总管", 1, Set.of(CAPABILITY_TREASURY_WITHDRAW)));
        registerBuiltIn(new GovernmentPosition(STATE_MINISTER, "国教大臣", 1, Set.of(CAPABILITY_STATE_RELIGION)));
        registerBuiltIn(new GovernmentPosition(CHRONICLER, "史官", 1, Set.of(CAPABILITY_CUSTOM_HISTORY)));
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    private void registerBuiltIn(GovernmentPosition position) {
        positions.put(position.id(), position);
        owners.put(position.id(), plugin);
    }

    @Override
    public boolean register(Plugin owner, GovernmentPosition position) {
        if (owner == null || position == null || positions.containsKey(position.id())) {
            return false;
        }
        positions.put(position.id(), position);
        owners.put(position.id(), owner);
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
        String path = "government.positions." + nation.getGovernmentType().toLowerCase(Locale.ROOT)
                + "." + position.id();
        return Math.max(0, plugin.getNationConfig().getInt(path, position.defaultMaximum()));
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
        if (!CAPABILITY_LEADER_CHANGE.equalsIgnoreCase(capability)
                && hasPositionCapability(nationName, playerName, CAPABILITY_ALL_EXCEPT_LEADER_CHANGE)) {
            return true;
        }
        return hasPositionCapability(nationName, playerName, capability);
    }

    private boolean hasPositionCapability(String nationName, String playerName, String capability) {
        return positions.values().stream()
                .filter(position -> position.hasCapability(capability))
                .anyMatch(position -> hasPosition(nationName, playerName, position.id()));
    }

    @Override
    public boolean appoint(String nationName, String positionId, String playerName) {
        WDEnation nation = nations.getNation(nationName);
        GovernmentPosition position = getPosition(positionId);
        if (nation == null || position == null || playerName == null || playerName.isBlank()
                || !nations.isNationResidentCandidate(nation, playerName)) {
            return false;
        }
        List<String> members = nation.getGovernmentPositionMembers(position.id());
        if (members.stream().anyMatch(name -> name.equalsIgnoreCase(playerName))) {
            return false;
        }
        if (activeMemberCount(nation, members) >= getMaximumMembers(nationName, position.id())) {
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
                    changed = true;
                }
            }
        }
        if (changed) {
            nations.saveNations();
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
        }
    }

    private String normalize(String id) {
        return id == null || id.isBlank() ? null : id.toLowerCase(Locale.ROOT);
    }
}
