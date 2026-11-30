package com.thatguycy.worlddynamicsengine.command;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** 打开当前玩家的暂存随机文本任务 Dialog。 */
public final class RandomTextTasksCommand implements CommandExecutor {
    private final WorldDynamicsEngine plugin;

    public RandomTextTasksCommand(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(plugin.getLocaleMessage("random_text_tasks_player_only"));
            return true;
        }
        plugin.getEventManager().getRandomTextTaskManager().open(player);
        return true;
    }
}
