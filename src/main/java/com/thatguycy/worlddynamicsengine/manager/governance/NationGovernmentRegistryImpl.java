package com.thatguycy.worlddynamicsengine.manager.governance;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.api.government.NationGovernment;
import com.thatguycy.worlddynamicsengine.api.government.NationGovernmentRegistry;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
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
    private final Map<String, Plugin> owners = new LinkedHashMap<>();

    public NationGovernmentRegistryImpl(WorldDynamicsEngine plugin, NationManager nationManager) {
        this.plugin = plugin;
        this.nationManager = nationManager;
        registerBuiltIn(new NationGovernment("DICTATORSHIP", "独裁制",
                NationGovernment.LeaderSelection.DIRECT_APPOINTMENT,
                NationGovernment.VoterEligibility.ALL_NATION_RESIDENTS, ""));
        registerBuiltIn(new NationGovernment("DEMOCRACY", "民主制",
                NationGovernment.LeaderSelection.SCHEDULED_ELECTION,
                NationGovernment.VoterEligibility.ALL_NATION_RESIDENTS, ""));
        registerBuiltIn(new NationGovernment("NOBLE_COUNCIL", "贵族议会制",
                NationGovernment.LeaderSelection.APPROVAL_VOTE,
                NationGovernment.VoterEligibility.TOWN_LEADERS, ""));
        registerBuiltIn(new NationGovernment("MONARCHIC_PARLIAMENT", "君主议会制",
                NationGovernment.LeaderSelection.LIFELONG,
                NationGovernment.VoterEligibility.POSITION_HOLDERS, "parliamentarian"));
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    private void registerBuiltIn(NationGovernment government) {
        governments.put(government.id(), government);
        owners.put(government.id(), plugin);
    }

    @Override
    public boolean register(Plugin owner, NationGovernment government) {
        if (!plugin.getServer().isPrimaryThread() || owner == null || owner == plugin || government == null
                || governments.containsKey(government.id())) {
            return false;
        }
        governments.put(government.id(), government);
        owners.put(government.id(), owner);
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
     * 将没有有效政体定义的国家恢复为独裁制，并清除失效的议员身份和选举状态。
     */
    public void reconcileMissingDefinitions() {
        boolean changed = false;
        for (var nation : nationManager.getAllNations()) {
            if (getGovernment(nation.getGovernmentType()) != null) {
                continue;
            }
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
