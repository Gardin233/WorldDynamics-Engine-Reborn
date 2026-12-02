package com.thatguycy.worlddynamicsengine.api.government;

import java.util.Locale;
import java.util.Set;

/**
 * 描述可分配给国家玩家的政府职位。
 *
 * @param id 稳定、仅含小写字母数字和下划线的职位标识
 * @param displayName 面向玩家显示的职位名称
 * @param defaultMaximum 未被配置覆盖时的席位上限
 * @param capabilities 职位提供的能力标识
 */
public record GovernmentPosition(String id, String displayName, int defaultMaximum,
                                 Set<String> capabilities) {
    public GovernmentPosition {
        if (id == null || !id.toLowerCase(Locale.ROOT).matches("[a-z0-9_]{2,48}")) {
            throw new IllegalArgumentException("职位 ID 必须由 2 至 48 个字母、数字或下划线组成。");
        }
        id = id.toLowerCase(Locale.ROOT);
        if (displayName == null || displayName.isBlank()) {
            throw new IllegalArgumentException("职位显示名称不能为空。");
        }
        if (defaultMaximum < 1) {
            throw new IllegalArgumentException("职位默认席位上限必须至少为 1。");
        }
        capabilities = capabilities == null ? Set.of()
                : capabilities.stream().filter(java.util.Objects::nonNull)
                        .map(value -> value.trim().toLowerCase(Locale.ROOT))
                        .filter(value -> value.matches("[a-z0-9_.-]{1,64}"))
                        .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }

    /**
     * 判断该职位是否具备指定能力。
     *
     * @param capability 能力标识
     * @return 具备时返回 true
     */
    public boolean hasCapability(String capability) {
        return capability != null && capabilities.contains(capability.toLowerCase(Locale.ROOT));
    }
}
