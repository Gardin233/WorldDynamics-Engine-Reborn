package com.thatguycy.worlddynamicsengine.events;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.api.event.RandomEventContext;

/** 向镇长提供奖励，交换条件是将袭击引向其城镇。 */
final class MisleadEnemiesTextEvent extends RandomTextEvent {
    private static final String CONFIG_PATH = "random-text-events.mislead-enemies";

    MisleadEnemiesTextEvent(WorldDynamicsEngine plugin) {
        super(plugin, "mislead_enemies", CONFIG_PATH);
    }

    @Override
    protected boolean canOffer(RandomEventContext context) {
        return context.strengthPoints() > 0;
    }

    @Override
    protected String dialogTitle(String personName, RandomEventContext context) {
        return message("title")
                .replace("%name%", personName)
                .replace("%town%", context.townName());
    }

    @Override
    protected String dialogBody(String personName, String generatedText,
                                String rewardSummary, String rewardMoney, String rewardItem,
                                RandomEventContext context) {
        return message("body")
                .replace("%name%", personName)
                .replace("%town%", context.townName())
                .replace("%story%", generatedText)
                .replace("%points%", String.valueOf(context.strengthPoints()))
                .replace("%reward_summary%", rewardSummary)
                .replace("%reward_money%", rewardMoney)
                .replace("%reward_item%", rewardItem);
    }

    @Override
    protected boolean onAccepted(RandomEventContext context) {
        return plugin.getEventManager().executeForcedEvent("raiding", context);
    }

    private String message(String key) {
        return plugin.getEventManager().getConfig().getString(
                CONFIG_PATH + ".messages." + key, "");
    }
}
