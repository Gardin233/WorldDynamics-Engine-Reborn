package com.thatguycy.worlddynamicsengine.events;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import org.bukkit.entity.EntityType;

/** 将袭击的强度点数预算分配给已配置的灾厄村民类型。 */
public final class RaidComposition {
    private RaidComposition() {
    }

    public static List<EntityType> create(int strengthPoints, Map<EntityType, Integer> costs,
                                          int maximumMobs, Random random) {
        return selectForSpawn(createPending(strengthPoints, costs, random), maximumMobs, random)
                .stream()
                .map(PendingMob::type)
                .toList();
    }

    static List<PendingMob> createPending(int strengthPoints, Map<EntityType, Integer> costs,
                                          Random random) {
        if (strengthPoints <= 0 || costs == null || costs.isEmpty()) {
            return List.of();
        }
        List<Map.Entry<EntityType, Integer>> validCosts = costs.entrySet().stream()
                .filter(entry -> isRaidType(entry.getKey()) && entry.getValue() != null && entry.getValue() > 0)
                .toList();
        if (validCosts.isEmpty()) {
            return List.of();
        }

        List<PendingMob> pending = new ArrayList<>();
        int remainingPoints = strengthPoints;
        while (remainingPoints > 0) {
            int budget = remainingPoints;
            List<Map.Entry<EntityType, Integer>> affordable = validCosts.stream()
                    .filter(entry -> entry.getValue() <= budget)
                    .toList();
            if (affordable.isEmpty()) {
                break;
            }
            Map.Entry<EntityType, Integer> selected = affordable.get(random.nextInt(affordable.size()));
            pending.add(new PendingMob(selected.getKey(), selected.getValue(), 0, 1));
            remainingPoints -= selected.getValue();
        }
        return List.copyOf(pending);
    }

    static int foldsForStrength(int strengthPoints, int strengthThreshold, int maximumFolds) {
        if (strengthPoints <= 0 || strengthThreshold <= 0 || maximumFolds <= 0) {
            return 0;
        }
        return Math.min(maximumFolds, strengthPoints / strengthThreshold);
    }

    static List<PendingMob> fold(List<PendingMob> pending, int maximumFolds, Random random) {
        if (pending == null || pending.size() < 2 || maximumFolds <= 0) {
            return pending == null ? List.of() : List.copyOf(pending);
        }

        List<PendingMob> folded = new ArrayList<>(pending);
        for (int fold = 0; fold < maximumFolds; fold++) {
            List<Pair> pairs = new ArrayList<>();
            for (int first = 0; first < folded.size(); first++) {
                for (int second = first + 1; second < folded.size(); second++) {
                    if (folded.get(first).quality() == folded.get(second).quality()) {
                        pairs.add(new Pair(first, second));
                    }
                }
            }
            if (pairs.isEmpty()) {
                break;
            }

            Pair pair = pairs.get(random.nextInt(pairs.size()));
            PendingMob first = folded.get(pair.first());
            PendingMob second = folded.remove(pair.second());
            folded.set(pair.first(), new PendingMob(
                    first.type(),
                    first.quality(),
                    first.mergeCount() + second.mergeCount() + 1,
                    first.memberCount() + second.memberCount()));
        }
        return List.copyOf(folded);
    }

    static List<PendingMob> selectForSpawn(List<PendingMob> pending, int maximumMobs, Random random) {
        if (pending == null || pending.isEmpty() || maximumMobs <= 0) {
            return List.of();
        }
        if (pending.size() <= maximumMobs) {
            return List.copyOf(pending);
        }
        List<PendingMob> selectionPool = new ArrayList<>(pending);
        Collections.shuffle(selectionPool, random);
        return List.copyOf(selectionPool.subList(0, maximumMobs));
    }

    public static boolean isRaidType(EntityType type) {
        return type == EntityType.PILLAGER
                || type == EntityType.VINDICATOR
                || type == EntityType.EVOKER
                || type == EntityType.ILLUSIONER
                || type == EntityType.WITCH
                || type == EntityType.RAVAGER;
    }

    /**
     * 表示尚待生成的袭击生物及其强度预算。
     */
    record PendingMob(EntityType type, int quality, int mergeCount, int memberCount) {
    }

    /**
     * 保存用于合并或分组处理的两个袭击生物条目。
     */
    private record Pair(int first, int second) {
    }
}
