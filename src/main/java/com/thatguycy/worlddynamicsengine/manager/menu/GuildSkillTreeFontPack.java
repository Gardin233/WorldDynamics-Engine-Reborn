package com.thatguycy.worlddynamicsengine.manager.menu;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import com.thatguycy.worlddynamicsengine.manager.GuildManager;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;

/** Generates QTree-compatible bitmap glyphs and renders the guild tree in a Paper Dialog. */
public final class GuildSkillTreeFontPack {
    static final String NAMESPACE = "wde_guild_ui";
    static final String SHADER_MARK = "qtree_fly(";
    private static final Key FONT = Key.key(NAMESPACE, "ui");
    private static final int TILE_WIDTH = 120;
    private static final int LAYER_HEIGHT = GuildTreeGeometry.LAYER;
    static final int NODE_SIZE = GuildTreeGeometry.NODE;
    static final int OPEN = 0, UNLOCKED = 1, LOCKED = 2, ROOT = 3;
    private static final int ICON_SIZE = 16;

    private record Glyph(String character, String name, BufferedImage image,
                         int height, int ascent) {}
    record Tile(String character, int x, int y, int advance) {}
    record View(GuildTreeGeometry.View geometry, List<Tile> tiles) {}
    record Tree(String title, List<GuildSkillTreeLayout.TreeNode> skills,
                List<View> overviews, Map<String, View> branches) {}
    record Piece(int x, int y, Component component, int advance) {}

    private final WorldDynamicsEngine plugin;
    private final GuildManager guilds;
    private Map<String, Tree> trees = Map.of();
    private Map<String, String> icons = Map.of();
    private String[] rings;
    private Path clientJar;
    private boolean clientLoading;
    private volatile boolean shaderReady;
    private volatile String packStamp;
    private final AtomicBoolean reloadScheduled = new AtomicBoolean();
    private int nextCharacter;

    public GuildSkillTreeFontPack(WorldDynamicsEngine plugin, GuildManager guilds) {
        this.plugin = plugin;
        this.guilds = guilds;
    }

    /** Build the per-type bitmap fonts and ask CraftEngine to rebuild when their content changes. */
    public void initialize() {
        reload();
    }

    public void reload() {
        shaderReady = false;
        if (clientJar == null && !clientLoading) {
            clientLoading = true;
            String version = Bukkit.getMinecraftVersion();
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                Path jar = null;
                try {
                    jar = GuildTreeClientAssets.client(plugin.getDataFolder().toPath(), version);
                } catch (Exception exception) {
                    plugin.getLogger().warning("Could not load Minecraft client assets for the guild tree: "
                            + exception.getMessage());
                }
                Path result = jar;
                if (!plugin.isEnabled()) return;
                Bukkit.getScheduler().runTask(plugin, () -> {
                    clientLoading = false;
                    clientJar = result;
                    generate();
                });
            });
        } else if (!clientLoading) {
            generate();
        }
    }

    private void generate() {
        shaderReady = false;
        File craftEngineDirectory = new File(plugin.getDataFolder().getParentFile(), "CraftEngine");
        File generatedResourcePack = new File(craftEngineDirectory, "generated/resource_pack.zip");
        try (var client = clientJar == null ? null : new java.util.zip.ZipFile(clientJar.toFile());
             var craftEnginePack = generatedResourcePack.isFile()
                     ? new java.util.zip.ZipFile(generatedResourcePack) : null) {
            List<GuildTreeClientAssets.AssetSource> craftEngineAssets =
                    GuildTreeClientAssets.craftEngineSources(craftEngineDirectory.toPath().getParent(),
                            craftEnginePack);
            Map<String, byte[]> files = new LinkedHashMap<>();
            List<Glyph> glyphs = new ArrayList<>();
            nextCharacter = 0xE000;
            rings = new String[]{
                    addGlyph(glyphs, "ring_open", ring(0xB08A3E, false), NODE_SIZE, 7),
                    addGlyph(glyphs, "ring_unlocked", ring(0x6F8752, false), NODE_SIZE, 7),
                    addGlyph(glyphs, "ring_locked", ring(0x5F5952, false), NODE_SIZE, 7),
                    addGlyph(glyphs, "ring_root", ring(0xB08A3E, true), NODE_SIZE, 7)
            };

            Map<String, Tree> generatedTrees = new LinkedHashMap<>();
            Map<String, String> generatedIcons = new LinkedHashMap<>();
            for (String type : guilds.getTypeIds()) {
                List<String> skillIds = guilds.skillIds(type);
                GuildSkillTreeLayout layout = GuildSkillTreeLayout.load(
                        new File(plugin.getDataFolder(), "config/guilds/ui/" + type + ".xml"),
                        skillIds, plugin.getLogger()::warning);
                int width = GuildTreeGeometry.width(layout.width());
                var skills = layout.orderedNodes(skillIds);
                List<View> overviews = new ArrayList<>();
                Map<String, View> branches = new LinkedHashMap<>();
                for (int first = 0; first < Math.max(1, skills.size()); first += GuildTreeGeometry.PER_PAGE) {
                    int end = Math.min(skills.size(), first + GuildTreeGeometry.PER_PAGE);
                    overviews.add(buildView(GuildTreeGeometry.overview(width, skills.subList(first, end)), glyphs));
                }
                for (var skill : skills) {
                    branches.put(skill.id(), buildView(GuildTreeGeometry.branch(width, layout.width(),
                            skill, layout.layer(skill.id())), glyphs));
                }
                generatedTrees.put(type, new Tree(layout.title(), skills, List.copyOf(overviews),
                        Map.copyOf(branches)));
                addIcon(generatedIcons, glyphs, client, craftEngineAssets, "ENCHANTED_BOOK");
                for (var skill : skills) addIcon(generatedIcons, glyphs, client, craftEngineAssets, skill.icon());
            }
            trees = Map.copyOf(generatedTrees);
            icons = Map.copyOf(generatedIcons);

            for (Glyph glyph : glyphs) {
                ByteArrayOutputStream png = new ByteArrayOutputStream();
                javax.imageio.ImageIO.write(glyph.image(), "png", png);
                files.put("resourcepack/assets/" + NAMESPACE + "/textures/font/"
                        + glyph.name() + ".png", png.toByteArray());
            }
            files.put("resourcepack/assets/" + NAMESPACE + "/font/ui.json",
                    createFontJson(glyphs).getBytes(StandardCharsets.UTF_8));
            files.put("pack.yml", ("author: WorldDynamicsEngine-Reborn\n"
                    + "version: 1.0\n"
                    + "description: Guild skill tree UI bitmap font and QTree shader glyphs\n"
                    + "namespace: " + NAMESPACE + "\n"
                    + "enable: true\n").getBytes(StandardCharsets.UTF_8));
            if (client != null) addVanillaShader(client, files);
            String textureRoot = "assets/" + NAMESPACE + "/textures/font/";
            packStamp = textureRoot + "tree_" + fingerprint(files) + ".png";
            files.put("resourcepack/" + packStamp,
                    files.get("resourcepack/" + textureRoot + "ring_root.png"));

            File root = new File(plugin.getDataFolder().getParentFile(),
                    "CraftEngine/resources/" + NAMESPACE);
            if (writeIfChanged(root, files) || !generatedPackIsReady()) {
                scheduleCraftEngineReload();
            } else {
                shaderReady = true;
            }
        } catch (Exception exception) {
            trees = Map.of();
            shaderReady = false;
            plugin.getLogger().warning("Could not generate guild skill tree font pack: "
                    + exception.getMessage());
        }
    }

    public boolean isShaderReady() {
        return shaderReady;
    }

    boolean containsCurrentFont(java.util.zip.ZipFile zip) {
        String stamp = packStamp;
        return stamp != null && zip.getEntry(stamp) != null
                && zip.getEntry("assets/" + NAMESPACE + "/font/ui.json") != null;
    }

    void markShaderReady(String stamp) {
        if (stamp.equals(packStamp)) shaderReady = true;
    }

    String packStamp() {
        return packStamp;
    }

    void markShaderUnavailable(String reason) {
        shaderReady = false;
        plugin.getLogger().warning("Guild skill tree shader is not active; using text fallback: "
                + reason);
    }

    Tree tree(String type) {
        return shaderReady ? trees.get(type) : null;
    }

    private View buildView(GuildTreeGeometry.View view, List<Glyph> glyphs) {
        int width = view.width(), height = view.height();
        BufferedImage canvas = new BufferedImage(width * 2, height * 2,
                BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = smooth(canvas);

        graphics.setColor(new Color(0x22160C));
        graphics.setStroke(new BasicStroke(7, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (var edge : view.edges()) drawEdge(graphics, edge);
        graphics.setStroke(new BasicStroke(5, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        for (var edge : view.edges()) {
            graphics.setColor(new Color(edge.head() ? 0xB08A3E : 0x8C6A3A));
            drawEdge(graphics, edge);
        }

        graphics.setComposite(java.awt.AlphaComposite.Clear);
        for (var node : view.spots()) {
            graphics.fillOval(node.x() * 2 + 2, node.y() * 2 + 2,
                    NODE_SIZE * 2 - 4, NODE_SIZE * 2 - 4);
        }
        graphics.dispose();

        List<Tile> tiles = new ArrayList<>();
        for (int y = 0; y < height; y += LAYER_HEIGHT) {
            for (int x = 0; x < width; x += TILE_WIDTH) {
                int tileWidth = Math.min(TILE_WIDTH, width - 1 - x);
                if (tileWidth <= 0) continue;
                BufferedImage tile = copy(canvas.getSubimage(x * 2, y * 2,
                        tileWidth * 2, LAYER_HEIGHT * 2));
                if (empty(tile)) continue;
                String name = "tile_" + glyphs.size();
                String character = addGlyph(glyphs, name, mark(tile), LAYER_HEIGHT, 7);
                tiles.add(new Tile(character, x, y, tileWidth + 1));
            }
        }
        return new View(view, List.copyOf(tiles));
    }

    private static void drawEdge(Graphics2D graphics, GuildTreeGeometry.Edge edge) {
        graphics.drawLine(edge.x1() * 2, edge.y1() * 2, edge.x2() * 2, edge.y2() * 2);
    }

    private void addIcon(Map<String, String> generated, List<Glyph> glyphs, java.util.zip.ZipFile client,
                         List<GuildTreeClientAssets.AssetSource> craftEngineAssets, String icon) {
        if (generated.containsKey(icon)) return;
        BufferedImage image = GuildTreeClientAssets.icon(client, craftEngineAssets, icon, ICON_SIZE * 2);
        if (image != null) {
            generated.put(icon, addGlyph(glyphs, "icon_" + glyphs.size(), mark(outline(image)), ICON_SIZE,
                    7 - (NODE_SIZE - ICON_SIZE) / 2));
        }
    }

    private void addVanillaShader(java.util.zip.ZipFile client, Map<String, byte[]> files) throws IOException {
        String name = Bukkit.getMinecraftVersion().startsWith("1.") ? "rendertype_text.vsh" : "text.vsh";
        String shader = GuildTreeClientAssets.shader(client, name);
        try (var helper = plugin.getResource("wde_guild_fly.vsh")) {
            if (shader == null || helper == null) return;
            String patched = GuildSkillTreeShaderPatch.apply(shader,
                    new String(helper.readAllBytes(), StandardCharsets.UTF_8), true);
            if (patched != null) {
                files.put("resourcepack/assets/minecraft/shaders/core/" + name,
                        patched.getBytes(StandardCharsets.UTF_8));
            }
        }
    }

    String ring(int state) { return rings[state]; }

    String icon(String spec) { return icons.getOrDefault(spec, icons.get("ENCHANTED_BOOK")); }

    static int iconOffset() { return (NODE_SIZE - ICON_SIZE) / 2; }

    static int iconAdvance() { return ICON_SIZE + 1; }

    static Component buildCanvas(int width, List<Piece> pieces) {
        int rows = GuildTreeGeometry.VIEW_HEIGHT / 9;
        List<List<Piece>> byRow = new ArrayList<>();
        for (int row = 0; row < rows; row++) byRow.add(new ArrayList<>());
        for (Piece piece : pieces) {
            if (piece.y() >= 0 && piece.y() / 9 < rows) byRow.get(piece.y() / 9).add(piece);
        }

        var output = Component.text().color(NamedTextColor.WHITE)
                .shadowColor(ShadowColor.none());
        for (int row = 0; row < rows; row++) {
            if (row > 0) output.append(Component.newline());
            int cursor = 0;
            for (Piece piece : byRow.get(row)) {
                if (piece.x() != cursor) output.append(shift(piece.x() - cursor));
                output.append(piece.component());
                cursor = piece.x() + piece.advance();
            }
            if (cursor != width) {
                output.append(shift(width - cursor));
            }
        }
        return output.build();
    }

    static Component glyph(String character, int mode, int dx, int dy, long start) {
        int red = (mode & 1) << 7 | Math.clamp(dx + 64, 0, 127);
        int green = (mode >> 1) << 7 | Math.clamp(dy + 64, 0, 127);
        return Component.text(character).font(FONT)
                .color(TextColor.color(red, green, (int) (start & 255)))
                .shadowColor(ShadowColor.none());
    }

    static Component shift(int amount) {
        if (amount == 0) return Component.empty();
        StringBuilder value = new StringBuilder();
        int remaining = Math.abs(amount);
        int base = amount > 0 ? 0xE800 : 0xE810;
        for (int bit = 0; bit < 11; bit++) {
            if ((remaining & (1 << bit)) != 0) value.append((char) (base + bit));
        }
        return Component.text(value.toString()).font(FONT);
    }

    private String addGlyph(List<Glyph> glyphs, String name, BufferedImage image,
                            int height, int ascent) {
        if (nextCharacter >= 0xE800) {
            throw new IllegalStateException("Guild tree font exhausted its private-use glyph range.");
        }
        String character = String.valueOf((char) nextCharacter++);
        glyphs.add(new Glyph(character, name, image, height, ascent));
        return character;
    }

    private static BufferedImage ring(int rgb, boolean root) {
        int size = NODE_SIZE * 2;
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = smooth(image);
        Color rim = new Color(rgb);
        Color edge = new Color(0x22160C);
        drawCircle(graphics, size, 2, rim, edge);
        if (root) {
            int inset = Math.max(5, size / 8), center = size / 2;
            int distance = center - 2 - (inset - 2) / 2;
            drawCircle(graphics, size, inset, rim, edge);
            for (int[] offset : new int[][]{{0, -distance}, {distance, 0}, {0, distance}, {-distance, 0}}) {
                int x = center + offset[0], y = center + offset[1];
                graphics.setColor(edge);
                graphics.fillOval(x - 4, y - 4, 8, 8);
                graphics.setColor(shade(rim, 1.3f));
                graphics.fillOval(x - 3, y - 3, 6, 6);
            }
        }
        graphics.dispose();
        return mark(image);
    }

    private static void drawCircle(Graphics2D graphics, int size, int inset,
                                   Color rim, Color edge) {
        int diameter = size - inset * 2 - 1;
        graphics.setColor(edge);
        graphics.setStroke(new BasicStroke(5));
        graphics.drawOval(inset, inset, diameter, diameter);
        graphics.setPaint(new java.awt.GradientPaint(0, inset, shade(rim, 1.3f),
                0, size - inset, shade(rim, 0.7f)));
        graphics.setStroke(new BasicStroke(2.5f));
        graphics.drawOval(inset, inset, diameter, diameter);
    }

    private static Color shade(Color color, float factor) {
        return new Color(Math.min(255, (int) (color.getRed() * factor)),
                Math.min(255, (int) (color.getGreen() * factor)),
                Math.min(255, (int) (color.getBlue() * factor)));
    }

    private static Graphics2D smooth(BufferedImage image) {
        Graphics2D graphics = image.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        return graphics;
    }

    private static BufferedImage copy(BufferedImage source) {
        BufferedImage image = new BufferedImage(source.getWidth(), source.getHeight(),
                BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        graphics.drawImage(source, 0, 0, null);
        graphics.dispose();
        return image;
    }

    private static BufferedImage outline(BufferedImage source) {
        int w = source.getWidth(), h = source.getHeight();
        var image = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int color = source.getRGB(x, y);
                if ((color >>> 24) <= 25 && visibleNearby(source, x, y)) color = 0x6e2a2a2a;
                image.setRGB(x, y, color);
            }
        }
        return image;
    }

    private static boolean visibleNearby(BufferedImage image, int x, int y) {
        for (int dy = Math.max(0, y - 2); dy <= Math.min(image.getHeight() - 1, y + 2); dy++) {
            for (int dx = Math.max(0, x - 2); dx <= Math.min(image.getWidth() - 1, x + 2); dx++) {
                if ((image.getRGB(dx, dy) >>> 24) > 25) return true;
            }
        }
        return false;
    }

    private static boolean empty(BufferedImage image) {
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if ((image.getRGB(x, y) >>> 24) > 25) return false;
            }
        }
        return true;
    }

    private static BufferedImage mark(BufferedImage image) {
        int x = image.getWidth() - 1;
        int y = image.getHeight() - 1;
        int marker = 20 << 24 | 170 << 16 | 85 << 8 | 10;
        image.setRGB(0, 0, marker);
        image.setRGB(x, 0, marker);
        image.setRGB(0, y, marker);
        image.setRGB(x, y, marker);
        return image;
    }

    private String createFontJson(List<Glyph> glyphs) {
        StringBuilder json = new StringBuilder("{\"providers\":[");
        boolean first = true;
        for (Glyph glyph : glyphs) {
            if (!first) json.append(',');
            first = false;
            json.append("{\"type\":\"bitmap\",\"file\":\"")
                    .append(NAMESPACE).append(":font/").append(glyph.name())
                    .append(".png\",\"height\":").append(glyph.height())
                    .append(",\"ascent\":").append(glyph.ascent())
                    .append(",\"chars\":[\"").append(glyph.character()).append("\"]}");
        }
        if (!first) json.append(',');
        json.append("{\"type\":\"space\",\"advances\":{");
        boolean firstSpace = true;
        for (int bit = 0; bit < 11; bit++) {
            if (!firstSpace) json.append(',');
            firstSpace = false;
            json.append('"').append((char) (0xE800 + bit)).append("\":")
                    .append(1 << bit).append(',')
                    .append('"').append((char) (0xE810 + bit)).append("\":")
                    .append(-(1 << bit));
        }
        return json.append("}}]}").toString();
    }

    private static String fingerprint(Map<String, byte[]> files) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-1");
        for (Map.Entry<String, byte[]> entry : files.entrySet()) {
            digest.update(entry.getKey().getBytes(StandardCharsets.UTF_8));
            digest.update(entry.getValue());
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private boolean writeIfChanged(File root, Map<String, byte[]> files) throws Exception {
        String hash = fingerprint(files);
        File hashFile = new File(root, ".hash");
        if (hashFile.isFile() && Files.readString(hashFile.toPath()).equals(hash)
                && files.keySet().stream().allMatch(path ->
                Files.isRegularFile(new File(root, path).toPath()))) {
            return false;
        }

        if (root.exists()) {
            try (var paths = Files.walk(root.toPath())) {
                for (var path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(path);
                }
            }
        }
        for (Map.Entry<String, byte[]> entry : files.entrySet()) {
            File file = new File(root, entry.getKey());
            Files.createDirectories(file.toPath().getParent());
            Files.write(file.toPath(), entry.getValue());
        }
        Files.writeString(hashFile.toPath(), hash);
        return true;
    }

    private boolean generatedPackIsReady() {
        File zip = new File(plugin.getDataFolder().getParentFile(),
                "CraftEngine/generated/resource_pack.zip");
        if (!zip.isFile()) return false;
        try (java.util.zip.ZipFile archive = new java.util.zip.ZipFile(zip)) {
            if (!containsCurrentFont(archive)) return false;
            return archive.stream().filter(entry -> GuildSkillTreeShaderPatch.isTextShader(entry.getName()))
                    .anyMatch(entry -> {
                        try (var input = archive.getInputStream(entry)) {
                            return new String(input.readAllBytes(), StandardCharsets.UTF_8)
                                    .contains(SHADER_MARK);
                        } catch (IOException ignored) {
                            return false;
                        }
                    });
        } catch (IOException ignored) {
            return false;
        }
    }

    private void scheduleCraftEngineReload() {
        if (!reloadScheduled.compareAndSet(false, true)) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            try {
                if (plugin.isEnabled()
                        && Bukkit.getPluginManager().isPluginEnabled("CraftEngine")) {
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "ce reload all");
                }
            } finally {
                reloadScheduled.set(false);
            }
        }, 600L);
    }

}
