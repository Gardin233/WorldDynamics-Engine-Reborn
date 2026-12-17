package com.thatguycy.worlddynamicsengine.manager.menu;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.manager.GuildManager;
import com.thatguycy.worlddynamicsengine.model.WDEGuild;
import com.thatguycy.worlddynamicsengine.util.TextColors;
import io.papermc.paper.connection.PlayerGameConnection;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.event.player.PlayerCustomClickEvent;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.nbt.api.BinaryTagHolder;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

/** QTree's overview, branch-entry transition and scrollable tree, using guild-owned skill state. */
final class GuildSkillTreeDialogs implements Listener {
    private static final String CLICKS = "wde_guild_tree";
    private static final BinaryTagHolder EMPTY = BinaryTagHolder.binaryTagHolder("{}");
    private static final int LEAD = 2, STATIC_AFTER = 30;
    private static final int NODE = GuildTreeGeometry.NODE;

    @FunctionalInterface
    interface Details {
        void open(Player player, WDEGuild guild, String skill, BooleanSupplier active, Runnable back);
    }

    private static final class Session {
        final UUID guildId;
        int page, offset;
        String branch;
        Frame frame, detailFrame;

        Session(UUID guildId) { this.guildId = guildId; }
    }

    private static final class Frame {
        final UUID token = UUID.randomUUID();
        final List<Consumer<WDEGuild>> actions = new ArrayList<>();

        Key action(Consumer<WDEGuild> callback) {
            actions.add(callback);
            return Key.key(CLICKS, token + "/" + (actions.size() - 1));
        }
    }

    private final PlayerMenuManager context;
    private final WorldDynamicsEngine plugin;
    private final GuildManager guilds;
    private final Consumer<Player> exit;
    private final Details details;
    private final Map<UUID, Session> sessions = new HashMap<>();

    GuildSkillTreeDialogs(PlayerMenuManager context, Consumer<Player> exit, Details details) {
        this.context = context;
        this.plugin = context.plugin();
        this.guilds = plugin.getGuildManager();
        this.exit = exit;
        this.details = details;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    void open(Player player, WDEGuild guild) {
        Session session = new Session(guild.getGuildUuid());
        sessions.put(player.getUniqueId(), session);
        var current = currentGuild(player, session);
        if (current != null) overview(player, current, session, true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        sessions.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onClick(PlayerCustomClickEvent event) {
        Key key = event.getIdentifier();
        if (!CLICKS.equals(key.namespace())
                || !(event.getCommonConnection() instanceof PlayerGameConnection connection)) return;
        Player player = connection.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) return;
            Session session = sessions.get(player.getUniqueId());
            if (session == null || session.frame == null) return;
            Frame frame = session.frame;
            String prefix = frame.token + "/";
            if (!key.value().startsWith(prefix)) return;
            int index;
            try {
                index = Integer.parseInt(key.value().substring(prefix.length()));
            } catch (NumberFormatException ignored) {
                return;
            }
            if (index < 0 || index >= frame.actions.size()) return;
            WDEGuild guild = currentGuild(player, session);
            if (guild != null) frame.actions.get(index).accept(guild);
        });
    }

    private WDEGuild currentGuild(Player player, Session session) {
        WDEGuild guild = guilds.getPlayerGuild(player.getUniqueId());
        if (guild != null && session.guildId.equals(guild.getGuildUuid())) return guild;
        sessions.remove(player.getUniqueId(), session);
        player.closeDialog();
        player.sendMessage(plugin.getLocaleMessage("guild_error_not_member"));
        return null;
    }

    private void overview(Player player, WDEGuild guild, Session session, boolean animated) {
        session.branch = null;
        Frame frame = new Frame();
        List<ActionButton> buttons = new ArrayList<>();
        var pack = plugin.getGuildSkillTreeFontPack();
        var tree = pack == null ? null : pack.tree(guild.getTypeId());
        List<String> ids = guilds.skillIds(guild.getTypeId());
        GuildSkillTreeLayout layout = tree == null ? loadLayout(guild, ids) : null;
        List<GuildSkillTreeLayout.Tree> groups = tree == null
                ? layout.orderedTrees(ids) : tree.groups();
        int lastPage = Math.max(0, (groups.size() - 1) / GuildTreeGeometry.PER_PAGE);
        session.page = Math.clamp(session.page, 0, lastPage);
        int first = session.page * GuildTreeGeometry.PER_PAGE;
        for (int i = first; tree == null && i < Math.min(groups.size(), first + GuildTreeGeometry.PER_PAGE); i++) {
            var group = groups.get(i);
            buttons.add(button(group.name(), frame.action(g -> enter(player, g, session, group.id())), 125));
        }
        if (session.page > 0) buttons.add(button("\u25c0", frame.action(g -> {
            session.page--;
            overview(player, g, session, true);
        }), 45));
        if (session.page < lastPage) buttons.add(button("\u25b6", frame.action(g -> {
            session.page++;
            overview(player, g, session, true);
        }), 45));
        buttons.add(back(frame.action(g -> {
            sessions.remove(player.getUniqueId(), session);
            player.closeDialog();
            exit.accept(player);
        })));

        Component body = component(guild.getName());
        int width = 360;
        if (tree != null) {
            var view = tree.overviews().get(session.page);
            width = view.geometry().width();
            var pieces = new ArrayList<GuildSkillTreeFontPack.Piece>();
            long start = now(player);
            tiles(pieces, view, 0, animated ? 3 : 0, 0, start + 8);
            var center = view.geometry().spots().getFirst();
            Map<String, Key> links = new HashMap<>();
            for (var spot : view.geometry().spots()) {
                Key click = spot.kind() == GuildTreeGeometry.Kind.CENTER ? null
                        : links.computeIfAbsent(spot.id(), id -> frame.action(g -> enter(player, g, session, id)));
                node(pieces, pack, guild, spot, 0, animated ? 1 : 0,
                        (center.x() - spot.x()) / 8, (center.y() - spot.y()) / 8,
                        start + switch (spot.layer()) { case 1 -> 2; case 2 -> 5; default -> 0; }, click);
            }
            body = GuildSkillTreeFontPack.buildCanvas(width, pieces);
        }
        String title = tree == null ? layout.title() : tree.title();
        boolean animating = animated && tree != null;
        show(player, session, frame, title + " | " + plugin.formatLocaleMessage(
                "guild_menu_skill_points", guild.getSkillPoints()), body, width, buttons, animating);
        if (animating) later(player, session, frame, g -> overview(player, g, session, false));
    }

    private void enter(Player player, WDEGuild guild, Session session, String id) {
        if (findTree(guild, id) == null) {
            overview(player, guild, session, false);
            return;
        }
        session.branch = id;
        session.offset = -1;
        branch(player, guild, session, true, 0);
    }

    private void branch(Player player, WDEGuild guild, Session session, boolean entering, int slide) {
        String id = session.branch;
        GuildSkillTreeLayout.Tree group = id == null ? null : findTree(guild, id);
        if (group == null) {
            overview(player, guild, session, false);
            return;
        }
        Frame frame = new Frame();
        var pack = plugin.getGuildSkillTreeFontPack();
        var tree = pack == null ? null : pack.tree(guild.getTypeId());
        var view = tree == null ? null : tree.branches().get(id);
        Key returnKey = frame.action(g -> overview(player, g, session, true));
        List<ActionButton> buttons = new ArrayList<>();
        int width = 360;
        Component body = component(group.name());
        var pieces = new ArrayList<GuildSkillTreeFontPack.Piece>();
        if (view == null) {
            for (var skill : group.nodes()) {
                buttons.add(button(name(guild, skill.id()),
                        skillAction(player, session, frame, guild, skill.id()), 160));
            }
        } else {
            int max = view.geometry().maxOffset();
            int off = session.offset < 0 ? max : Math.clamp(session.offset, 0, max);
            session.offset = off;
            if (off > 0) buttons.add(button("\u25b2", frame.action(g -> {
                session.offset -= GuildTreeGeometry.LAYER;
                branch(player, g, session, false, -1);
            }), 45));
            if (off < max) buttons.add(button("\u25bc", frame.action(g -> {
                session.offset += GuildTreeGeometry.LAYER;
                branch(player, g, session, false, 1);
            }), 45));
            width = view.geometry().width();
            var head = view.geometry().spots().getFirst();
            GuildTreeGeometry.Spot from = null;
            long start = now(player);
            if (entering && session.page < tree.overviews().size()) {
                var overview = tree.overviews().get(session.page);
                var center = overview.geometry().spots().getFirst();
                for (var spot : overview.geometry().spots()) {
                    if (spot.kind() == GuildTreeGeometry.Kind.TREE && spot.id().equals(id)) {
                        from = spot;
                        continue;
                    }
                    double dx = spot.x() - center.x(), dy = spot.y() - center.y();
                    double length = Math.hypot(dx, dy);
                    node(pieces, pack, guild, spot, 0, 2,
                            length < 1 ? 0 : (int) Math.round(dx / length * 40),
                            length < 1 ? 40 : (int) Math.round(dy / length * 40), start, null);
                }
                tiles(pieces, overview, 0, 2, 0, start);
            }
            int mode = slide == 0 ? 0 : 1;
            long slideStart = start - LEAD - 1;
            tiles(pieces, view, off, entering ? 3 : mode, slide * 8, entering ? start + 11 : slideStart);
            Map<String, Key> skillClicks = new HashMap<>();
            for (var spot : view.geometry().spots()) {
                if (spot.y() < off || spot.y() + NODE > off + GuildTreeGeometry.VIEW_HEIGHT) continue;
                boolean isHead = spot.kind() == GuildTreeGeometry.Kind.TREE;
                boolean isSkill = spot.kind() == GuildTreeGeometry.Kind.SKILL;
                var origin = isHead && from != null ? from : head;
                Key click = isHead ? returnKey : isSkill
                        ? skillClicks.computeIfAbsent(spot.id(),
                        skillId -> skillAction(player, session, frame, guild, skillId)) : null;
                node(pieces, pack, guild, spot, off, entering ? 1 : mode,
                        entering ? (origin.x() - spot.x()) / 8 : 0,
                        entering ? (origin.y() - spot.y() + (origin == from ? off : 0)) / 8 : slide * 8,
                        entering ? (isHead ? start : start + 5 + 2L * spot.layer()) : slideStart,
                        click);
            }
            body = GuildSkillTreeFontPack.buildCanvas(width, pieces);
        }
        buttons.add(back(returnKey));
        boolean animated = view != null && (entering || slide != 0);
        show(player, session, frame, group.name(), body, width, buttons, animated);
        if (animated) later(player, session, frame, g -> branch(player, g, session, false, 0));
    }

    private void node(List<GuildSkillTreeFontPack.Piece> pieces, GuildSkillTreeFontPack pack,
                      WDEGuild guild, GuildTreeGeometry.Spot spot, int off, int mode, int dx, int dy,
                      long start, Key click) {
        boolean center = spot.kind() == GuildTreeGeometry.Kind.CENTER;
        boolean treeRoot = spot.kind() == GuildTreeGeometry.Kind.TREE
                || spot.kind() == GuildTreeGeometry.Kind.TREE_PREVIEW;
        int state = spot.kind() == GuildTreeGeometry.Kind.SKILL ? state(guild, spot.id()) : GuildSkillTreeFontPack.ROOT;
        Component hover = center ? component(guild.getName())
                : treeRoot ? treeTooltip(guild, spot.id()) : tooltip(guild, spot.id());
        int x = spot.x(), y = spot.y() - off;
        pieces.add(new GuildSkillTreeFontPack.Piece(x, y,
                events(GuildSkillTreeFontPack.glyph(pack.ring(state), mode, dx, dy, start), hover, click), NODE + 1));
        String icon = pack.icon(spot.icon());
        if (icon != null) {
            pieces.add(new GuildSkillTreeFontPack.Piece(x + GuildSkillTreeFontPack.iconOffset(), y,
                    events(GuildSkillTreeFontPack.glyph(icon, mode, dx, dy, start), hover, click),
                    GuildSkillTreeFontPack.iconAdvance()));
        }
        if (mode == 2) return;
        for (int row = 1; row < (NODE + 8) / 9; row++) {
            pieces.add(new GuildSkillTreeFontPack.Piece(x, y + 9 * row,
                    events(GuildSkillTreeFontPack.shift(NODE), hover, click), NODE));
        }
    }

    private static void tiles(List<GuildSkillTreeFontPack.Piece> pieces, GuildSkillTreeFontPack.View view,
                              int offset, int mode, int dy, long start) {
        for (var tile : view.tiles()) {
            int y = tile.y() - offset;
            if (y < 0 || y >= GuildTreeGeometry.VIEW_HEIGHT) continue;
            pieces.add(new GuildSkillTreeFontPack.Piece(tile.x(), y,
                    GuildSkillTreeFontPack.glyph(tile.character(), mode, 0, dy, start), tile.advance()));
        }
    }

    private Component tooltip(WDEGuild guild, String id) {
        String type = guild.getTypeId();
        String requirement = guilds.skillRequirement(type, id);
        String status = switch (state(guild, id)) {
            case GuildSkillTreeFontPack.UNLOCKED -> "guild_skill_active";
            case GuildSkillTreeFontPack.OPEN -> "guild_skill_available";
            default -> "guild_skill_locked";
        };
        return component(name(guild, id) + "\n" + plugin.getLocaleMessage(status)
                + "\n" + guilds.skillDescription(type, id)
                + "\n" + plugin.formatLocaleMessage("guild_menu_skill_cost", guilds.skillCost(type, id))
                + (requirement.isBlank() ? "" : "\n" + plugin.formatLocaleMessage(
                        "guild_skill_dialog_requires", name(guild, requirement))));
    }

    private Component treeTooltip(WDEGuild guild, String treeId) {
        GuildSkillTreeLayout.Tree tree = findTree(guild, treeId);
        if (tree == null) return component(treeId);
        String skills = tree.nodes().stream().map(node -> name(guild, node.id()))
                .collect(java.util.stream.Collectors.joining("\n"));
        return component(tree.name() + (skills.isBlank() ? "" : "\n" + skills));
    }

    private Key skillAction(Player player, Session session, Frame frame,
                            WDEGuild guild, String skillId) {
        return frame.action(current -> {
            session.frame = null;
            session.detailFrame = frame;
            BooleanSupplier active = () -> sessions.get(player.getUniqueId()) == session
                    && session.frame == null && session.detailFrame == frame
                    && session.branch != null
                    && findTree(guild, session.branch) != null;
            details.open(player, current, skillId, active, () -> {
                if (!active.getAsBoolean()) return;
                var currentGuild = currentGuild(player, session);
                if (currentGuild != null) branch(player, currentGuild, session, false, 0);
            });
        });
    }

    private GuildSkillTreeLayout.Tree findTree(WDEGuild guild, String treeId) {
        if (treeId == null) return null;
        var fontPack = plugin.getGuildSkillTreeFontPack();
        var rendered = fontPack == null ? null : fontPack.tree(guild.getTypeId());
        List<GuildSkillTreeLayout.Tree> groups = rendered == null
                ? loadLayout(guild, guilds.skillIds(guild.getTypeId()))
                .orderedTrees(guilds.skillIds(guild.getTypeId()))
                : rendered.groups();
        return groups.stream().filter(tree -> tree.id().equals(treeId)).findFirst().orElse(null);
    }

    private int state(WDEGuild guild, String id) {
        if (guild.hasSkill(id)) return GuildSkillTreeFontPack.UNLOCKED;
        String requirement = guilds.skillRequirement(guild.getTypeId(), id);
        return requirement.isBlank() || guild.hasSkill(requirement)
                ? GuildSkillTreeFontPack.OPEN : GuildSkillTreeFontPack.LOCKED;
    }

    private String name(WDEGuild guild, String id) { return guilds.skillName(guild.getTypeId(), id); }

    private GuildSkillTreeLayout loadLayout(WDEGuild guild, List<String> ids) {
        return GuildSkillTreeLayout.load(new File(plugin.getDataFolder(),
                "config/guilds/ui/" + guild.getTypeId() + ".xml"), ids, plugin.getLogger()::warning);
    }

    private void show(Player player, Session session, Frame frame, String title, Component body,
                      int width, List<ActionButton> buttons, boolean animated) {
        session.frame = frame;
        session.detailFrame = null;
        context.showBackgroundDialog(player, Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(component(title)).canCloseWithEscape(!animated).pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(List.of(DialogBody.plainMessage(body, width + 40))).build())
                .type(DialogType.multiAction(buttons).columns(Math.min(3, buttons.size())).build())));
    }

    private void later(Player player, Session session, Frame frame, Consumer<WDEGuild> update) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline() || sessions.get(player.getUniqueId()) != session || session.frame != frame) return;
            var current = currentGuild(player, session);
            if (current != null) update.accept(current);
        }, STATIC_AFTER);
    }

    private ActionButton back(Key key) {
        return button(plugin.getLocaleMessage("guild_skill_dialog_back"), key, 90);
    }

    private static ActionButton button(String label, Key key, int width) {
        return ActionButton.builder(component(label)).width(width).action(DialogAction.customClick(key, EMPTY)).build();
    }

    private static Component events(Component component, Component hover, Key click) {
        component = component.hoverEvent(HoverEvent.showText(hover));
        return click == null ? component : component.clickEvent(ClickEvent.custom(click, EMPTY));
    }

    private static Component component(String text) {
        return LegacyComponentSerializer.legacySection().deserialize(TextColors.translateAlternateColorCodes('&', text));
    }

    private static long now(Player player) { return player.getWorld().getGameTime() % 24000 + LEAD; }
}
