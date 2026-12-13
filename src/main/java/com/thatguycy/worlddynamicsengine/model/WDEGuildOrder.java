package com.thatguycy.worlddynamicsengine.model;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.bukkit.configuration.serialization.ConfigurationSerializable;
import org.bukkit.configuration.serialization.SerializableAs;

/** 行会订单及其奖励托管、接单和完成状态。 */
@SerializableAs("WDEGuildOrder")
public final class WDEGuildOrder implements ConfigurationSerializable {
    public enum Kind { AI, PLAYER }
    public enum State { OPEN, COMPLETED, CANCELLED }

    private final UUID orderUuid;
    private final UUID guildUuid;
    private final Kind kind;
    private final String material;
    private final int amount;
    private final BigDecimal reward;
    private final BigDecimal experienceReward;
    private final UUID publisherUuid;
    private final String publisherName;
    private final String publisherWorldName;
    private final String escrowCurrencyName;
    private final long createdAt;
    private State state = State.OPEN;
    private UUID completedBy;

    public WDEGuildOrder(UUID orderUuid, UUID guildUuid, Kind kind, String material, int amount,
                         BigDecimal reward, BigDecimal experienceReward, UUID publisherUuid,
                         String publisherName, long createdAt) {
        this(orderUuid, guildUuid, kind, material, amount, reward, experienceReward,
                publisherUuid, publisherName, "", "", createdAt);
    }

    public WDEGuildOrder(UUID orderUuid, UUID guildUuid, Kind kind, String material, int amount,
                         BigDecimal reward, BigDecimal experienceReward, UUID publisherUuid,
                         String publisherName, String publisherWorldName, long createdAt) {
        this(orderUuid, guildUuid, kind, material, amount, reward, experienceReward,
                publisherUuid, publisherName, publisherWorldName, "", createdAt);
    }

    public WDEGuildOrder(UUID orderUuid, UUID guildUuid, Kind kind, String material, int amount,
                         BigDecimal reward, BigDecimal experienceReward, UUID publisherUuid,
                         String publisherName, String publisherWorldName, String escrowCurrencyName,
                         long createdAt) {
        this.orderUuid = orderUuid;
        this.guildUuid = guildUuid;
        this.kind = kind;
        this.material = material;
        this.amount = amount;
        this.reward = reward;
        this.experienceReward = kind == Kind.PLAYER || experienceReward == null
                ? BigDecimal.ZERO : experienceReward.max(BigDecimal.ZERO);
        this.publisherUuid = publisherUuid;
        this.publisherName = publisherName == null ? "" : publisherName;
        this.publisherWorldName = publisherWorldName == null ? "" : publisherWorldName;
        this.escrowCurrencyName = escrowCurrencyName == null ? "" : escrowCurrencyName;
        this.createdAt = createdAt;
    }

    public WDEGuildOrder(Map<String, Object> values) {
        orderUuid = UUID.fromString(String.valueOf(values.get("orderUuid")));
        guildUuid = UUID.fromString(String.valueOf(values.get("guildUuid")));
        kind = Kind.valueOf(String.valueOf(values.getOrDefault("kind", "AI")));
        material = String.valueOf(values.getOrDefault("material", "WHEAT"));
        amount = Math.max(1, (int) readLong(values.get("amount"), 1));
        reward = decimal(values.get("reward"));
        experienceReward = kind == Kind.PLAYER ? BigDecimal.ZERO : values.containsKey("experienceReward")
                ? decimal(values.get("experienceReward"))
                : BigDecimal.valueOf(Math.max(0L, readLong(values.get("technologyPoints"), 0L)));
        Object rawPublisher = values.get("publisherUuid");
        publisherUuid = rawPublisher == null || String.valueOf(rawPublisher).isBlank()
                ? null : UUID.fromString(String.valueOf(rawPublisher));
        publisherName = String.valueOf(values.getOrDefault("publisherName", ""));
        publisherWorldName = String.valueOf(values.getOrDefault("publisherWorldName", ""));
        escrowCurrencyName = String.valueOf(values.getOrDefault("escrowCurrencyName", ""));
        createdAt = readLong(values.get("createdAt"), 0);
        try {
            state = State.valueOf(String.valueOf(values.getOrDefault("state", "OPEN")));
        } catch (IllegalArgumentException ignored) {
            state = State.CANCELLED;
        }
        Object rawCompleter = values.get("completedBy");
        completedBy = rawCompleter == null || String.valueOf(rawCompleter).isBlank()
                ? null : UUID.fromString(String.valueOf(rawCompleter));
    }

    @Override
    public Map<String, Object> serialize() {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("orderUuid", orderUuid.toString());
        values.put("guildUuid", guildUuid.toString());
        values.put("kind", kind.name());
        values.put("material", material);
        values.put("amount", amount);
        values.put("reward", reward.toPlainString());
        values.put("experienceReward", experienceReward.toPlainString());
        values.put("publisherUuid", publisherUuid == null ? "" : publisherUuid.toString());
        values.put("publisherName", publisherName);
        values.put("publisherWorldName", publisherWorldName);
        values.put("escrowCurrencyName", escrowCurrencyName);
        values.put("createdAt", createdAt);
        values.put("state", state.name());
        values.put("completedBy", completedBy == null ? "" : completedBy.toString());
        return values;
    }

    public UUID getOrderUuid() { return orderUuid; }
    public UUID getGuildUuid() { return guildUuid; }
    public Kind getKind() { return kind; }
    public String getMaterial() { return material; }
    public int getAmount() { return amount; }
    public BigDecimal getReward() { return reward; }
    public BigDecimal getExperienceReward() { return experienceReward; }
    public UUID getPublisherUuid() { return publisherUuid; }
    public String getPublisherName() { return publisherName; }
    public String getPublisherWorldName() { return publisherWorldName; }
    public String getEscrowCurrencyName() { return escrowCurrencyName; }
    public long getCreatedAt() { return createdAt; }
    public State getState() { return state; }
    public UUID getCompletedBy() { return completedBy; }
    public String getShortId() { return orderUuid.toString().substring(0, 8); }
    public void complete(UUID playerUuid) {
        if (state != State.OPEN) throw new IllegalStateException("Order is not open.");
        completedBy = playerUuid;
        state = State.COMPLETED;
    }
    public void cancel() {
        if (state != State.OPEN) throw new IllegalStateException("Order is not open.");
        state = State.CANCELLED;
    }
    public void reopen() {
        state = State.OPEN;
        completedBy = null;
    }

    public static WDEGuildOrder deserialize(Map<String, Object> values) { return new WDEGuildOrder(values); }

    private static BigDecimal decimal(Object raw) {
        try {
            BigDecimal value = new BigDecimal(String.valueOf(raw));
            return value.signum() < 0 ? BigDecimal.ZERO : value;
        } catch (NumberFormatException ignored) {
            return BigDecimal.ZERO;
        }
    }

    private static long readLong(Object raw, long fallback) {
        return raw instanceof Number number ? number.longValue() : fallback;
    }
}
