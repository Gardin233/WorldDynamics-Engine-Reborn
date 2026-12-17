package com.thatguycy.worlddynamicsengine.tools.listener;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.manager.GuildManager;
import com.thatguycy.worlddynamicsengine.model.WDEGuild;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.type.Bamboo;
import org.bukkit.block.data.type.Sapling;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockFertilizeEvent;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Applies farmer-guild fertilizer bonuses to successful bone-meal actions. */
public final class GuildFertilizerListener implements Listener {
    private static final String CROP_SKILL = "fertilizer_crops";
    private static final String SAPLING_SKILL = "fertilizer_saplings";
    private static final String BAMBOO_SKILL = "fertilizer_bamboo";
    private static final int MAX_BAMBOO_HEIGHT = 16;

    private final WorldDynamicsEngine plugin;
    private final GuildManager guilds;
    private final Map<BlockKey, PendingCropGrowth> pendingCustomCropGrowth = new HashMap<>();

    private record BlockKey(UUID worldId, int x, int y, int z) {}
    private record PendingCropGrowth(String blockId, UUID guildId,
                                    double plusOneChance, double plusTwoChance) {}

    public GuildFertilizerListener(WorldDynamicsEngine plugin, GuildManager guilds) {
        this.plugin = plugin;
        this.guilds = guilds;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFertilize(BlockFertilizeEvent event) {
        Player player = event.getPlayer();
        if (player == null) return;
        WDEGuild guild = farmerGuild(player);
        if (guild == null) return;

        boolean cropBonus = guild.hasSkill(CROP_SKILL);
        boolean bambooBonus = guild.hasSkill(BAMBOO_SKILL);
        BlockState extraBamboo = null;
        int highestBambooY = Integer.MIN_VALUE;
        Set<Integer> proposedBambooY = new HashSet<>();

        List<BlockState> affected = event.getBlocks();
        for (BlockState state : affected) {
            if (state.getType() != Material.BAMBOO) continue;
            proposedBambooY.add(state.getY());
            if (state.getY() > highestBambooY) {
                highestBambooY = state.getY();
                extraBamboo = null;
            }
        }

        for (BlockState state : affected) {
            if (state.getType() == Material.BAMBOO) {
                if (bambooBonus && state.getY() == highestBambooY) {
                    extraBamboo = createExtraBamboo(guild, state, proposedBambooY);
                }
                continue;
            }
            if (!cropBonus || !(state.getBlockData() instanceof Ageable ageable)) continue;
            String material = state.getType().name();
            double plusOne = guilds.fertilizerChance(guild,
                    "crop-growth." + material + ".plus-one");
            double plusTwo = guilds.fertilizerChance(guild,
                    "crop-growth." + material + ".plus-two");
            int bonus = FertilizerGrowthRules.bonusStages(
                    plusOne, plusTwo, ThreadLocalRandom.current().nextDouble());
            if (bonus <= 0) continue;
            ageable.setAge(Math.min(ageable.getMaximumAge(), ageable.getAge() + bonus));
            state.setBlockData(ageable);
        }
        if (extraBamboo != null) affected.add(extraBamboo);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCustomCropBonemeal(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK
                || event.getHand() != EquipmentSlot.HAND
                || event.useItemInHand() == Event.Result.DENY
                || !isBoneMeal(event.getItem())) return;
        Block target = event.getClickedBlock();
        if (target == null) return;

        WDEGuild guild = farmerGuild(event.getPlayer());
        var integration = plugin.getCraftEngineIntegration();
        if (guild == null || !guild.hasSkill(CROP_SKILL) || integration == null) return;
        String blockId = integration.getBlockId(target);
        if (blockId == null || blockId.isBlank()) return;
        String normalizedId = blockId.trim().toLowerCase(java.util.Locale.ROOT);
        double plusOne = guilds.fertilizerChance(guild,
                "crop-growth." + normalizedId + ".plus-one");
        double plusTwo = guilds.fertilizerChance(guild,
                "crop-growth." + normalizedId + ".plus-two");
        if (plusOne <= 0D && plusTwo <= 0D) return;

        BlockKey key = key(target);
        PendingCropGrowth pending = new PendingCropGrowth(normalizedId, guild.getGuildUuid(),
                plusOne, plusTwo);
        pendingCustomCropGrowth.put(key, pending);
        Bukkit.getScheduler().runTaskLater(plugin, () ->
                pendingCustomCropGrowth.remove(key, pending), 1L);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCustomCropGrow(BlockGrowEvent event) {
        BlockKey key = key(event.getBlock());
        PendingCropGrowth pending = pendingCustomCropGrowth.remove(key);
        if (pending == null) return;
        WDEGuild guild = guilds.getGuild(pending.guildId());
        if (guild == null || !guild.hasSkill(CROP_SKILL)) return;
        var integration = plugin.getCraftEngineIntegration();
        if (integration == null) return;

        double roll = ThreadLocalRandom.current().nextDouble();
        int bonus = FertilizerGrowthRules.bonusStages(
                pending.plusOneChance(), pending.plusTwoChance(), roll);
        if (bonus <= 0) return;

        BlockState proposed = event.getNewState();
        BlockData data = proposed.getBlockData();
        if (data instanceof Ageable ageable) {
            ageable.setAge(Math.min(ageable.getMaximumAge(), ageable.getAge() + bonus));
            proposed.setBlockData(ageable);
            return;
        }
        String proposedId = integration.getBlockId(data);
        if (proposedId != null && !pending.blockId().equalsIgnoreCase(proposedId)) return;
        BlockData grown = integration.growCrop(data, bonus);
        if (grown != null) proposed.setBlockData(grown);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSaplingBoneMeal(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK
                || event.getHand() != EquipmentSlot.HAND
                || event.useItemInHand() == Event.Result.DENY
                || !isBoneMeal(event.getItem())) return;
        Block target = event.getClickedBlock();
        if (target == null || target.getType() == Material.BAMBOO
                || !(target.getBlockData() instanceof Sapling)) return;

        WDEGuild guild = farmerGuild(event.getPlayer());
        if (guild == null || !guild.hasSkill(SAPLING_SKILL)) return;
        double chance = guilds.fertilizerChance(guild, "sapling-extra-attempt");
        if (chance <= 0D) return;

        BlockFace face = event.getBlockFace() == null ? BlockFace.UP : event.getBlockFace();
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!plugin.isEnabled() || !player.isOnline()
                    || target.getType() == Material.BAMBOO
                    || !(target.getBlockData() instanceof Sapling)
                    || !FertilizerGrowthRules.succeeds(chance, ThreadLocalRandom.current().nextDouble())) {
                return;
            }
            target.applyBoneMeal(face);
        });
    }

    private BlockState createExtraBamboo(WDEGuild guild, BlockState topState, Set<Integer> proposedY) {
        double chance = guilds.fertilizerChance(guild, "bamboo-extra-height");
        if (chance <= 0D || !FertilizerGrowthRules.succeeds(
                chance, ThreadLocalRandom.current().nextDouble())) return null;

        Block top = topState.getBlock();
        Block above = top.getRelative(0, 1, 0);
        if (!above.getType().isAir() || above.getY() >= above.getWorld().getMaxHeight()) return null;
        int baseY = top.getY();
        while (baseY > above.getWorld().getMinHeight()) {
            int belowY = baseY - 1;
            if (proposedY.contains(belowY)
                    || top.getWorld().getBlockAt(top.getX(), belowY, top.getZ()).getType() == Material.BAMBOO) {
                baseY = belowY;
            } else {
                break;
            }
        }
        if (above.getY() - baseY >= MAX_BAMBOO_HEIGHT) return null;

        BlockState extra = above.getState();
        extra.setType(Material.BAMBOO);
        Bamboo data = (Bamboo) Bukkit.createBlockData(Material.BAMBOO);
        if (topState.getBlockData() instanceof Bamboo current) data.setAge(current.getAge());
        data.setLeaves(Bamboo.Leaves.SMALL);
        extra.setBlockData(data);
        return extra;
    }

    private WDEGuild farmerGuild(Player player) {
        WDEGuild guild = guilds.getPlayerGuild(player.getUniqueId());
        return guild != null && "farmers".equals(guild.getTypeId()) ? guild : null;
    }

    private static BlockKey key(Block block) {
        return new BlockKey(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
    }

    private static boolean isBoneMeal(ItemStack item) {
        return item != null && item.getType() == Material.BONE_MEAL;
    }
}
