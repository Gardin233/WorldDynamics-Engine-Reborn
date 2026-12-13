package com.thatguycy.worlddynamicsengine.manager.ideology.effect;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/**
 * 汇总并应用由多个系统贡献的持久药水效果。
 * 所有操作均在服务器主线程执行。
 * 管理期间接管对应效果类型，不尝试恢复被覆盖的原版或外部插件效果。
 */
public final class PersistentEffectManager {
    private final WorldDynamicsEngine plugin;
    private final Map<UUID, PlayerState> players = new HashMap<>();
    private long pulse;

    /** 各来源的效果贡献，以及该管理器上次应用的效果记录。 */
    private static final class PlayerState {
        final Map<String, Map<PotionEffectType, Integer>> sources = new HashMap<>();
        Map<PotionEffectType, Integer> applied = Map.of();
    }

    public PersistentEffectManager(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
    }

    public void start() {
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::pulse, 1L, 1L);
    }

    /** 替换某个来源的持久效果贡献。 */
    public void replacePersistent(Player player, String source, Map<PotionEffectType, Integer> levels) {
        replace(player, source, levels, true);
    }

    /** 替换不依赖文化系统开关的持久效果贡献，例如道路移动效果。 */
    public void replaceSystemPersistent(Player player, String source, Map<PotionEffectType, Integer> levels) {
        replace(player, source, levels, false);
    }

    private void replace(Player player, String source, Map<PotionEffectType, Integer> levels,
                         boolean requiresReligion) {
        requireMainThread();
        if (!valid(player, requiresReligion) || source == null || source.isBlank()) return;
        PlayerState state = players.computeIfAbsent(player.getUniqueId(), ignored -> new PlayerState());
        Map<PotionEffectType, Integer> checked = new HashMap<>();
        if (levels != null) {
            levels.forEach((type, level) -> {
                if (type != null && level != null && level > 0) checked.put(type, Math.min(256, level));
            });
        }
        if (checked.isEmpty()) state.sources.remove(source);
        else state.sources.put(source, Map.copyOf(checked));
        reconcile(player, state, false);
    }

    public void removeSource(Player player, String source) {
        requireMainThread();
        PlayerState state = players.get(player.getUniqueId());
        if (state == null) return;
        state.sources.remove(source);
        reconcile(player, state, false);
    }

    public void clearPlayer(Player player) {
        requireMainThread();
        PlayerState state = players.remove(player.getUniqueId());
        if (state != null) state.applied.keySet().forEach(player::removePotionEffect);
    }

    public void clearAll() {
        requireMainThread();
        for (UUID uuid : new HashSet<>(players.keySet())) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) clearPlayer(player);
        }
        players.clear();
    }

    private void pulse() {
        pulse++;
        for (UUID uuid : new HashSet<>(players.keySet())) {
            Player player = Bukkit.getPlayer(uuid);
            if (player == null || !player.isOnline()) {
                players.remove(uuid);
                continue;
            }
            PlayerState state = players.get(uuid);
            if (state != null) reconcile(player, state, pulse % 10 == 0);
        }
    }

    private void reconcile(Player player, PlayerState state, boolean checkExternalChanges) {
        Map<PotionEffectType, Integer> totals = new HashMap<>();
        for (Map<PotionEffectType, Integer> contribution : state.sources.values()) {
            contribution.forEach((type, level) ->
                    totals.merge(type, level, (first, second) -> Math.min(256, first + second)));
        }
        for (PotionEffectType type : state.applied.keySet()) {
            if (!totals.containsKey(type)) player.removePotionEffect(type);
        }
        totals.forEach((type, level) -> {
            PotionEffect current = checkExternalChanges ? player.getPotionEffect(type) : null;
            boolean changed = !level.equals(state.applied.get(type));
            if (changed || checkExternalChanges && (current == null || current.getAmplifier() != level - 1)) {
                // 显式替换既允许升级也允许降级；原版效果合并机制不支持降级。
                player.removePotionEffect(type);
                player.addPotionEffect(new PotionEffect(type, PotionEffect.INFINITE_DURATION,
                        level - 1, true, false, true));
            }
        });
        state.applied = Map.copyOf(totals);
        if (state.sources.isEmpty() && state.applied.isEmpty()) players.remove(player.getUniqueId());
    }

    private boolean valid(Player player, boolean requiresReligion) {
        if (player == null || (requiresReligion && !plugin.religionEnabled)
                || !player.isOnline() || player.isDead()) {
            if (player != null) clearPlayer(player);
            return false;
        }
        return true;
    }

    private void requireMainThread() {
        if (!Bukkit.isPrimaryThread()) throw new IllegalStateException("Doctrine buffs require the server thread");
    }
}
