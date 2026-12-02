package com.thatguycy.worlddynamicsengine.events;

import java.util.Locale;

/** 使用 Minecraft 世界游戏刻或服务器现实时间计算任务期限。 */
record RandomTextTaskDeadline(Clock clock, long expiresAt) {
    private static final long TICKS_PER_GAME_DAY = 24_000L;
    private static final long TICKS_PER_GAME_HOUR = 1_000L;
    private static final long MILLIS_PER_HOUR = 3_600_000L;
    private static final long MILLIS_PER_DAY = 86_400_000L;
    private static final long MAX_DURATION = 3_650L;

    /**
     * 定义任务期限使用的世界游戏时钟或服务器现实时间。
     */
    enum Clock {
        RS,
        REAL
    }

    static Clock parseClock(String configured) {
        if (configured == null) {
            return Clock.RS;
        }
        return switch (configured.trim().toLowerCase(Locale.ROOT)) {
            case "rs", "game", "game-time", "game_time" -> Clock.RS;
            default -> Clock.REAL;
        };
    }

    static RandomTextTaskDeadline start(Clock clock, String unit, long duration, long now) {
        long boundedDuration = Math.max(1L, Math.min(MAX_DURATION, duration));
        boolean days = unit == null || !"hours".equalsIgnoreCase(unit.trim());
        long multiplier = switch (clock) {
            case RS -> days ? TICKS_PER_GAME_DAY : TICKS_PER_GAME_HOUR;
            case REAL -> days ? MILLIS_PER_DAY : MILLIS_PER_HOUR;
        };
        return new RandomTextTaskDeadline(clock, now + boundedDuration * multiplier);
    }

    boolean isExpired(long now) {
        return now >= expiresAt;
    }

    long remaining(long now) {
        return Math.max(0L, expiresAt - now);
    }
}
