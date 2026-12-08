package com.thatguycy.worlddynamicsengine.command;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.manager.health.BodyConditionManager;
import com.thatguycy.worlddynamicsengine.util.TextColors;
import java.util.Locale;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** 显示玩家身体状况和已记录的疾病数值。 */
public final class HealthCommand implements CommandExecutor {
    private final WorldDynamicsEngine plugin;

    public HealthCommand(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.getLocaleMessage("common_only_players"));
            return true;
        }
        if (args.length != 1) {
            player.sendMessage(plugin.getLocaleMessage(player.getLocale(), "body_condition_usage"));
            return true;
        }

        BodyConditionManager manager = plugin.getBodyConditionManager();
        if (manager == null) {
            player.sendMessage(plugin.getLocaleMessage(player.getLocale(), "body_condition_unavailable"));
            return true;
        }
        player.sendMessage(plugin.getLocaleMessage(player.getLocale(), "body_condition_header"));
        var diseases = manager.getDiseaseDisplay(player);
        var specialStatuses = manager.getSpecialStatusDisplay(player);
        if (diseases.isEmpty() && specialStatuses.isEmpty()) {
            player.sendMessage(plugin.getLocaleMessage(player.getLocale(), "body_condition_empty"));
            return true;
        }
        for (BodyConditionManager.DiseaseDisplay disease : diseases) {
            String immunityDisplay = disease.immunity() >= 100.0D
                    ? plugin.getLocaleMessage(player.getLocale(), "body_condition_immune")
                    : percentBelowOneHundred(disease.immunity());
            player.sendMessage(TextColors.translateAlternateColorCodes('&',
                    plugin.formatLocaleMessage(player.getLocale(), "body_condition_disease",
                            disease.diseaseName(), disease.stageName(),
                            percent(disease.severity()), immunityDisplay)));
            if (disease.diseaseId().equals("scar")
                    || disease.maximumHealthReductionPercent() > 0.0D) {
                player.sendMessage(TextColors.translateAlternateColorCodes('&',
                        plugin.formatLocaleMessage(player.getLocale(),
                                "body_condition_max_health_reduction",
                                percent(disease.maximumHealthReductionPercent()))));
            } else if (!disease.diseaseId().equals("scar")) {
                player.sendMessage(TextColors.translateAlternateColorCodes('&',
                        plugin.formatLocaleMessage(player.getLocale(),
                                "body_condition_treatment_efficiency",
                                percent(disease.treatmentEfficiency()))));
            }
        }
        if (!specialStatuses.isEmpty()) {
            player.sendMessage(plugin.getLocaleMessage(
                    player.getLocale(), "body_condition_special_header"));
            player.sendMessage(plugin.getLocaleMessage(
                    player.getLocale(), "body_condition_special_mood_note"));
            for (BodyConditionManager.SpecialStatusDisplay status : specialStatuses) {
                if (status.type().equals("dehumanized")) {
                    player.sendMessage(plugin.getLocaleMessage(
                            player.getLocale(), "body_condition_special_dehumanized"));
                } else if (status.type().equals("alchemy_dependency")) {
                    String stageName = plugin.getLocaleMessage(
                            player.getLocale(), "alchemy_stage_" + status.stageId());
                    player.sendMessage(TextColors.translateAlternateColorCodes('&',
                            plugin.formatLocaleMessage(player.getLocale(),
                                    "body_condition_special_alchemy", stageName,
                                    percent(status.primaryValue()), percent(status.secondaryValue()))));
                }
            }
        }
        return true;
    }

    private static String percent(double value) {
        return String.format(Locale.ROOT, "%.1f%%", value);
    }

    private static String percentBelowOneHundred(double value) {
        double rounded = Math.round(value * 10.0D) / 10.0D;
        return percent(Math.min(99.9D, rounded));
    }
}
