package com.thatguycy.worlddynamicsengine.events;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

/** 管理随机文本任务的暂存、Dialog 列表、处理和到期清理。 */
public final class RandomTextTaskManager {
    private static final int PAGE_SIZE = 5;
    private static final Duration CALLBACK_LIFETIME = Duration.ofHours(24);

    private final WorldDynamicsEngine plugin;
    private final Map<UUID, PendingTask> tasks = new LinkedHashMap<>();
    private BukkitTask expiryTask;

    public RandomTextTaskManager(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
    }

    public void start() {
        if (expiryTask != null) {
            expiryTask.cancel();
        }
        expiryTask = Bukkit.getScheduler().runTaskTimer(plugin, this::expireDueTasks, 20L, 20L);
    }

    public void stop() {
        if (expiryTask != null) {
            expiryTask.cancel();
            expiryTask = null;
        }
        tasks.clear();
    }

    UUID add(UUID id, Player owner, String townName, String title, String body,
             World townWorld, ConfigurationSection expiryConfig,
             List<TaskChoice> choices,
             Consumer<Player> accept, Consumer<Player> reject, Runnable expire) {
        String configuredClock = expiryConfig == null ? "rs" : expiryConfig.getString("type", "rs");
        RandomTextTaskDeadline.Clock clock = RandomTextTaskDeadline.parseClock(configuredClock);
        if (clock == RandomTextTaskDeadline.Clock.RS && townWorld == null) {
            clock = RandomTextTaskDeadline.Clock.REAL;
            plugin.getLogger().warning("Random text task for town '" + townName
                    + "' has no world; using real-time expiration.");
        }
        String unit = expiryConfig == null ? "days" : expiryConfig.getString("unit", "days");
        long duration = expiryConfig == null ? 3L : expiryConfig.getLong("duration", 3L);
        long now = clock == RandomTextTaskDeadline.Clock.RS
                ? townWorld.getFullTime() : System.currentTimeMillis();
        RandomTextTaskDeadline deadline = RandomTextTaskDeadline.start(clock, unit, duration, now);
        tasks.put(id, new PendingTask(id, owner.getUniqueId(), townName, title, body,
                clock == RandomTextTaskDeadline.Clock.RS ? townWorld : null,
                deadline, choices == null ? List.of() : List.copyOf(choices),
                accept, reject, expire));
        return id;
    }

    void remove(UUID id) {
        tasks.remove(id);
    }

    String expiryLine(UUID id, Player viewer) {
        PendingTask task = tasks.get(id);
        return task == null ? "" : expiryLine(task, viewer);
    }

    public void open(Player player) {
        expireDueTasks();
        openPage(player, 0);
    }

    void accept(UUID id, Player player) {
        PendingTask task = ownedTask(id, player);
        if (task == null) {
            player.sendMessage(plugin.getLocaleMessage(player.getLocale(), "random_text_tasks_missing"));
            return;
        }
        if (!task.choices().isEmpty()) {
            openDetails(player, id, 0);
            return;
        }
        resolve(id, player, true);
    }

    void reject(UUID id, Player player) {
        resolve(id, player, false);
    }

    void defer(UUID id, Player player) {
        PendingTask task = ownedTask(id, player);
        if (task == null) {
            player.sendMessage(plugin.getLocaleMessage(player.getLocale(), "random_text_tasks_missing"));
            return;
        }
        if (isExpired(task)) {
            expire(task);
            return;
        }
        player.sendMessage(plugin.getLocaleMessage(player.getLocale(), "random_text_tasks_deferred"));
    }

    private void resolve(UUID id, Player player, boolean accepted) {
        PendingTask task = ownedTask(id, player);
        if (task == null) {
            player.sendMessage(plugin.getLocaleMessage(player.getLocale(), "random_text_tasks_missing"));
            return;
        }
        if (isExpired(task)) {
            expire(task);
            return;
        }
        tasks.remove(id);
        (accepted ? task.accept() : task.reject()).accept(player);
    }

    private PendingTask ownedTask(UUID id, Player player) {
        PendingTask task = tasks.get(id);
        return task != null && task.ownerId().equals(player.getUniqueId()) ? task : null;
    }

    private void expireDueTasks() {
        for (PendingTask task : List.copyOf(tasks.values())) {
            if (isExpired(task)) {
                expire(task);
            }
        }
    }

    private boolean isExpired(PendingTask task) {
        long now = task.deadline().clock() == RandomTextTaskDeadline.Clock.RS
                ? task.world().getFullTime() : System.currentTimeMillis();
        return task.deadline().isExpired(now);
    }

    private void expire(PendingTask task) {
        if (tasks.remove(task.id()) == null) {
            return;
        }
        task.expire().run();
    }

    private void openPage(Player player, int requestedPage) {
        List<PendingTask> playerTasks = tasks.values().stream()
                .filter(task -> task.ownerId().equals(player.getUniqueId()))
                .toList();
        if (playerTasks.isEmpty()) {
            DialogBase empty = base(
                    plugin.getLocaleMessage(player.getLocale(), "random_text_tasks_empty"),
                    List.of());
            player.showDialog(Dialog.create(builder -> builder.empty()
                    .base(empty).type(DialogType.notice())));
            return;
        }

        int pageCount = (playerTasks.size() + PAGE_SIZE - 1) / PAGE_SIZE;
        int page = Math.max(0, Math.min(requestedPage, pageCount - 1));
        int start = page * PAGE_SIZE;
        int end = Math.min(start + PAGE_SIZE, playerTasks.size());
        List<PendingTask> pageTasks = playerTasks.subList(start, end);
        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(component(plugin.formatLocaleMessage(
                player.getLocale(), "random_text_tasks_hint", page + 1, pageCount)), 420));
        List<ActionButton> actions = new ArrayList<>();
        for (PendingTask task : pageTasks) {
            String expiry = expiryLine(task, player);
            body.add(DialogBody.plainMessage(component(plugin.formatLocaleMessage(
                    player.getLocale(), "random_text_tasks_entry",
                    task.title(), task.townName(), expiry)), 420));
            actions.add(button(player, plugin.formatLocaleMessage(
                            player.getLocale(), "random_text_tasks_select", task.title()),
                    viewer -> openDetails(viewer, task.id(), page)));
        }
        if (page > 0) {
            actions.add(button(player, plugin.getLocaleMessage(
                            player.getLocale(), "random_text_tasks_previous"),
                    viewer -> openPage(viewer, page - 1)));
        }
        if (page + 1 < pageCount) {
            actions.add(button(player, plugin.getLocaleMessage(
                            player.getLocale(), "random_text_tasks_next"),
                    viewer -> openPage(viewer, page + 1)));
        }
        actions.add(button(player, plugin.getLocaleMessage(
                        player.getLocale(), "random_text_tasks_close"),
                viewer -> { }));
        DialogBase list = base(
                plugin.formatLocaleMessage(player.getLocale(), "random_text_tasks_title",
                        page + 1, pageCount), body);
        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(list).type(DialogType.multiAction(actions).columns(1).build())));
    }

    private void openDetails(Player player, UUID id, int page) {
        PendingTask task = ownedTask(id, player);
        if (task == null) {
            player.sendMessage(plugin.getLocaleMessage(player.getLocale(), "random_text_tasks_missing"));
            openPage(player, page);
            return;
        }
        if (isExpired(task)) {
            expire(task);
            openPage(player, page);
            return;
        }
        List<DialogBody> body = new ArrayList<>(List.of(
                DialogBody.plainMessage(component(task.body()), 420),
                DialogBody.plainMessage(component(expiryLine(task, player)), 420)));
        List<ActionButton> actions = new ArrayList<>();
        if (task.choices().isEmpty()) {
            actions.add(button(player, plugin.getLocaleMessage(
                            player.getLocale(), "random_text_tasks_accept"),
                    viewer -> resolve(id, viewer, true)));
        } else {
            body.add(DialogBody.plainMessage(component(plugin.getLocaleMessage(
                    player.getLocale(), "random_text_reward_choose")), 420));
            for (TaskChoice choice : task.choices()) {
                actions.add(button(player, choice.label(),
                        viewer -> resolveChoice(id, viewer, choice)));
            }
        }
        actions.add(button(player, plugin.getLocaleMessage(
                        player.getLocale(), "random_text_tasks_reject"),
                viewer -> reject(id, viewer)));
        actions.add(button(player, plugin.getLocaleMessage(
                        player.getLocale(), "random_text_tasks_back"),
                viewer -> openPage(viewer, page)));
        DialogBase details = base(task.title(), body);
        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(details).type(DialogType.multiAction(actions)
                        .columns(task.choices().isEmpty() ? 2 : 1).build())));
    }

    private void resolveChoice(UUID id, Player player, TaskChoice choice) {
        PendingTask task = ownedTask(id, player);
        if (task == null || !task.choices().contains(choice)) {
            player.sendMessage(plugin.getLocaleMessage(player.getLocale(), "random_text_tasks_missing"));
            return;
        }
        if (isExpired(task)) {
            expire(task);
            return;
        }
        tasks.remove(id);
        choice.accept().accept(player);
    }

    private String expiryLine(PendingTask task, Player viewer) {
        long remaining = task.deadline().remaining(now(task));
        if (task.deadline().clock() == RandomTextTaskDeadline.Clock.RS) {
            long hours = (remaining + 999L) / 1_000L;
            return plugin.formatLocaleMessage(viewer.getLocale(), "random_text_tasks_remaining_rs",
                    hours / 24L, hours % 24L);
        }
        long minutes = (remaining + 59_999L) / 60_000L;
        long hours = minutes / 60L;
        return plugin.formatLocaleMessage(viewer.getLocale(), "random_text_tasks_remaining_real",
                hours / 24L, hours % 24L, minutes % 60L);
    }

    private long now(PendingTask task) {
        return task.deadline().clock() == RandomTextTaskDeadline.Clock.RS
                ? task.world().getFullTime() : System.currentTimeMillis();
    }

    private ActionButton button(Player owner, String label, Consumer<Player> callback) {
        return ActionButton.builder(component(label))
                .width(200)
                .action(DialogAction.customClick((response, audience) -> {
                    if (audience instanceof Player viewer
                            && viewer.getUniqueId().equals(owner.getUniqueId())) {
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            if (viewer.isOnline()) {
                                callback.accept(viewer);
                            }
                        });
                    }
                }, ClickCallback.Options.builder().uses(1).lifetime(CALLBACK_LIFETIME).build()))
                .build();
    }

    private DialogBase base(String title, List<DialogBody> body) {
        return DialogBase.builder(component(title))
                .body(body)
                .canCloseWithEscape(true)
                .afterAction(DialogBase.DialogAfterAction.CLOSE)
                .build();
    }

    private Component component(String text) {
        return LegacyComponentSerializer.legacySection().deserialize(text == null ? "" : text);
    }

    /**
     * 保存玩家尚未完成的随机文本任务及其到期信息。
     */
    private record PendingTask(
            UUID id,
            UUID ownerId,
            String townName,
            String title,
            String body,
            World world,
            RandomTextTaskDeadline deadline,
            List<TaskChoice> choices,
            Consumer<Player> accept,
            Consumer<Player> reject,
            Runnable expire) {
    }

    /**
     * 表示任务列表中可供玩家选择的一项任务。
     */
    record TaskChoice(String label, Consumer<Player> accept) {
    }
}
