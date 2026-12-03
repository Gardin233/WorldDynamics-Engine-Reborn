package com.thatguycy.worlddynamicsengine.api.government;

import java.util.Locale;

/**
 * 描述一种可由国家选择的政体及其领袖更替和投票规则。
 *
 * @param id 政体唯一标识，规范化为大写
 * @param displayName 面向玩家显示的政体名称
 * @param leaderSelection 领袖任命、更替或选举方式
 * @param voterEligibility 领袖、军队统帅及政府职位表决的选民来源
 * @param voterPositionId 选民来源为职位成员时所使用的职位 ID
 */
public record NationGovernment(String id, String displayName,
                               LeaderSelection leaderSelection,
                               VoterEligibility voterEligibility,
                               String voterPositionId) {
    /**
     * 政体支持的领袖选择模式。
     */
    public enum LeaderSelection {
        /** 领袖任期固定，常规选举不能更换。 */
        LIFELONG,
        /** 国家领袖可直接任命新领袖。 */
        DIRECT_APPOINTMENT,
        /** 通过现有国家赞成/反对表决更换领袖。 */
        APPROVAL_VOTE,
        /** 使用现有国家定期候选人选举流程。 */
        SCHEDULED_ELECTION
    }

    /**
     * 国家表决可使用的选民来源。
     */
    public enum VoterEligibility {
        /** 国家所有 Towny 居民。 */
        ALL_NATION_RESIDENTS,
        /** 每个下属城镇的 WDER 城镇领袖。 */
        TOWN_LEADERS,
        /** 指定职位中拥有国家投票权限节点的在籍成员，并包括国家领袖。 */
        POSITION_HOLDERS
    }

    public NationGovernment {
        if (id == null || !id.trim().toUpperCase(Locale.ROOT).matches("[A-Z][A-Z0-9_]{1,47}")) {
            throw new IllegalArgumentException("政体 ID 必须由 2 至 48 个大写字母、数字或下划线组成。");
        }
        id = id.trim().toUpperCase(Locale.ROOT);
        if (displayName == null || displayName.isBlank()) {
            throw new IllegalArgumentException("政体显示名称不能为空。");
        }
        if (leaderSelection == null || voterEligibility == null) {
            throw new IllegalArgumentException("政体必须声明领袖选择模式和投票资格。");
        }
        if (voterEligibility == VoterEligibility.POSITION_HOLDERS) {
            if (voterPositionId == null || !voterPositionId.trim().toLowerCase(Locale.ROOT)
                    .matches("[a-z0-9_]{2,48}")) {
                throw new IllegalArgumentException("职位选民模式必须提供有效的职位 ID。");
            }
            voterPositionId = voterPositionId.trim().toLowerCase(Locale.ROOT);
        } else {
            voterPositionId = "";
        }
    }
}
