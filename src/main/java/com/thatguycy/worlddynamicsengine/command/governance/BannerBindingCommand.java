package com.thatguycy.worlddynamicsengine.command.governance;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.model.BannerDesign;
import java.util.Locale;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Shared bind, inspect, and clear operations for nation and town banners. */
final class BannerBindingCommand {
    private BannerBindingCommand() {}

    static boolean execute(CommandSender sender, String targetType, String targetName, String action,
                           BannerDesign current, BooleanSupplier authorized,
                           Consumer<BannerDesign> update, Runnable save) {
        WorldDynamicsEngine plugin = WorldDynamicsEngine.getInstance();
        if (action == null || action.isBlank()) {
            sender.sendMessage(message("banner_usage", targetType, targetName));
            return true;
        }

        switch (action.toLowerCase(Locale.ROOT)) {
            case "info", "show" -> {
                if (current == null) {
                    sender.sendMessage(message("banner_not_bound", targetLabel(targetType), targetName));
                } else {
                    sender.sendMessage(message("banner_current", targetLabel(targetType), targetName,
                            current.baseColor().name(), current.patternCount(), BannerDesign.MAX_PATTERNS));
                }
                return true;
            }
            case "bind" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(plugin.getLocaleMessage("common_only_players"));
                    return true;
                }
                if (!player.hasPermission("wde.player")) {
                    sender.sendMessage(plugin.getLocaleMessage("command_no_permission"));
                    return true;
                }
                if (!authorized.getAsBoolean()) {
                    sender.sendMessage(message("banner_no_authority"));
                    return true;
                }

                ItemStack held = player.getInventory().getItemInMainHand();
                if (!BannerDesign.isBannerItem(held)) {
                    sender.sendMessage(message("banner_invalid_item"));
                    return true;
                }
                BannerDesign design;
                try {
                    design = BannerDesign.capture(held);
                } catch (BannerDesign.PatternLimitException exception) {
                    sender.sendMessage(message("banner_patterns_limit"));
                    return true;
                } catch (IllegalArgumentException exception) {
                    sender.sendMessage(message("banner_invalid_item"));
                    return true;
                }

                update.accept(design);
                save.run();
                sender.sendMessage(message("banner_bound", targetLabel(targetType), targetName,
                        design.baseColor().name(), design.patternCount()));
                return true;
            }
            case "clear" -> {
                if (!(sender instanceof Player player)) {
                    sender.sendMessage(plugin.getLocaleMessage("common_only_players"));
                    return true;
                }
                if (!player.hasPermission("wde.player")) {
                    sender.sendMessage(plugin.getLocaleMessage("command_no_permission"));
                    return true;
                }
                if (!authorized.getAsBoolean()) {
                    sender.sendMessage(message("banner_no_authority"));
                    return true;
                }
                if (current == null) {
                    sender.sendMessage(message("banner_not_bound", targetLabel(targetType), targetName));
                    return true;
                }

                update.accept(null);
                save.run();
                sender.sendMessage(message("banner_cleared", targetLabel(targetType), targetName));
                return true;
            }
            default -> {
                sender.sendMessage(message("banner_usage", targetType, targetName));
                return true;
            }
        }
    }

    private static String message(String key, Object... arguments) {
        return WorldDynamicsEngine.getInstance().formatLocaleMessage(key, arguments);
    }

    private static String targetLabel(String targetType) {
        return WorldDynamicsEngine.getInstance().getLocaleMessage("banner_target_" + targetType);
    }
}
