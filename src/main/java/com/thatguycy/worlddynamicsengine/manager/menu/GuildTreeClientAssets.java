package com.thatguycy.worlddynamicsengine.manager.menu;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipFile;
import javax.imageio.ImageIO;

/** Local source for QTree's model textures and the unmodified, version-matched text shader. */
final class GuildTreeClientAssets {
    private static final String MANIFEST = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";

    private GuildTreeClientAssets() {}

    @FunctionalInterface
    interface AssetSource {
        byte[] read(String path) throws IOException;
    }

    static List<AssetSource> zipSources(ZipFile zip) {
        if (zip == null) return List.of();
        return List.of(path -> {
            var entry = zip.getEntry(path);
            if (entry == null) return null;
            try (var input = zip.getInputStream(entry)) {
                return input.readAllBytes();
            }
        });
    }

    static List<AssetSource> craftEngineSources(Path pluginsDirectory, ZipFile generatedPack) {
        List<AssetSource> sources = new ArrayList<>();
        sources.addAll(zipSources(generatedPack));
        Path craftEngine = pluginsDirectory.resolve("CraftEngine");
        Path resources = craftEngine.resolve("resources");
        if (Files.isDirectory(resources)) {
            try (var paths = Files.walk(resources, 8)) {
                for (Path root : paths.filter(Files::isDirectory)
                        .filter(path -> path.getFileName().toString().equals("resourcepack")).toList()) {
                    sources.add(directorySource(root));
                }
            } catch (IOException ignored) {
            }
        }
        return List.copyOf(sources);
    }

    static AssetSource directorySource(Path root) {
        Path normalizedRoot = root.toAbsolutePath().normalize();
        return path -> {
            Path candidate = normalizedRoot.resolve(Paths.get(path)).normalize();
            if (!candidate.startsWith(normalizedRoot) || !Files.isRegularFile(candidate)) return null;
            return Files.readAllBytes(candidate);
        };
    }

    static Path client(Path data, String version) throws Exception {
        String file = "client-" + version + ".jar";
        Path cache = data.resolve("cache").resolve(file);
        for (Path candidate : new Path[]{cache, data.resolveSibling("QTree").resolve("cache").resolve(file)}) {
            if (Files.isRegularFile(candidate)) return candidate;
        }

        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        JsonObject manifest = json(download(http, MANIFEST));
        for (JsonElement entry : manifest.getAsJsonArray("versions")) {
            JsonObject metadata = entry.getAsJsonObject();
            if (!version.equals(metadata.get("id").getAsString())) continue;
            JsonObject info = json(download(http, metadata.get("url").getAsString()))
                    .getAsJsonObject("downloads").getAsJsonObject("client");
            byte[] jar = download(http, info.get("url").getAsString());
            String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(jar));
            if (!hash.equals(info.get("sha1").getAsString())) throw new IOException("Client JAR checksum mismatch");
            Files.createDirectories(cache.getParent());
            Path temporary = Files.createTempFile(cache.getParent(), "guild-tree-client-", ".part");
            try {
                Files.write(temporary, jar);
                Files.move(temporary, cache, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temporary);
            }
            return cache;
        }
        throw new IOException("No Mojang client for " + version);
    }

    private static byte[] download(HttpClient http, String url) throws IOException, InterruptedException {
        var response = http.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(45)).build(),
                HttpResponse.BodyHandlers.ofByteArray());
        if (response.statusCode() != 200) throw new IOException("Mojang returned HTTP " + response.statusCode());
        return response.body();
    }

    static String shader(ZipFile client, String name) throws IOException {
        var entry = client.getEntry("assets/minecraft/shaders/core/" + name);
        if (entry == null) return null;
        try (var in = client.getInputStream(entry)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    static BufferedImage icon(ZipFile client, List<AssetSource> craftEngine,
                              String spec, int size) {
        String id = spec.trim().toLowerCase(Locale.ROOT);
        boolean custom = id.startsWith("ce:");
        if (custom) id = id.substring(3);
        List<AssetSource> sources = new ArrayList<>();
        if (custom) sources.addAll(craftEngine);
        sources.addAll(zipSources(client));
        if (!custom) sources.addAll(craftEngine);
        if (!id.matches("(?:[a-z0-9_.-]+:)?[a-z0-9_/.-]+")) return null;
        try {
            String model = firstModel(readJson(sources, path(id, "items", ".json")));
            var textures = new HashMap<String, String>();
            boolean block = false;
            for (int i = 0; model != null && i < 16; i++) {
                block |= model.startsWith("block/") || model.contains(":block/");
                var definition = readJson(sources, path(model, "models", ".json"));
                if (definition == null) break;
                var local = definition.getAsJsonObject("textures");
                if (local != null) local.entrySet().forEach(e -> textures.putIfAbsent(e.getKey(), e.getValue().getAsString()));
                model = definition.has("parent") ? definition.get("parent").getAsString() : null;
            }
            if (block && !textures.containsKey("layer0")) {
                var top = texture(sources, textures, "up", "top", "end", "all");
                var left = texture(sources, textures, "north", "south", "side", "front", "all");
                var right = texture(sources, textures, "east", "side", "all");
                if (top != null && left != null) return cube(top, left, right == null ? left : right, size);
            }
            var source = texture(sources, textures, "layer0", "all", "front", "side", "top", "particle");
            if (source != null) return scale(source, size);
            String item = id.contains(":") ? id.replace(":", ":item/") : "item/" + id;
            source = image(sources, item);
            return source == null ? null : scale(source, size);
        } catch (IOException | RuntimeException ignored) {
            return null;
        }
    }

    private static BufferedImage texture(List<AssetSource> sources, Map<String, String> textures,
                                         String... keys) throws IOException {
        for (String key : keys) {
            var source = image(sources, resolve(textures, key));
            if (source != null) return source;
        }
        return null;
    }

    private static String resolve(Map<String, String> textures, String key) {
        String value = textures.get(key);
        for (int i = 0; value != null && value.startsWith("#") && i < 8; i++) {
            value = textures.get(value.substring(1));
        }
        return value;
    }

    private static BufferedImage image(List<AssetSource> sources, String name) throws IOException {
        if (name == null || name.startsWith("#")) return null;
        byte[] bytes = read(sources, path(name, "textures", ".png"));
        if (bytes == null) return null;
        try (var in = new java.io.ByteArrayInputStream(bytes)) {
            var image = ImageIO.read(in);
            return image == null ? null : image.getSubimage(0, 0, image.getWidth(),
                    Math.min(image.getWidth(), image.getHeight()));
        }
    }

    private static BufferedImage scale(BufferedImage source, int size) {
        var target = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        var graphics = target.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
        graphics.drawImage(source, 0, 0, size, size, null);
        graphics.dispose();
        return target;
    }

    private static BufferedImage cube(BufferedImage top, BufferedImage left, BufferedImage right, int size) {
        var result = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        double s = size;
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                double px = x + 0.5, py = y + 0.5, dx = px - s / 2;
                double u = (2 * dx + 4 * py) / (2 * s);
                double v = (4 * py - 2 * dx) / (2 * s);
                if (u >= 0 && u < 1 && v >= 0 && v < 1) {
                    result.setRGB(x, y, sample(top, u, v, 1));
                } else if (px < s / 2) {
                    u = 2 * px / s;
                    v = (py - s / 4 - u * s / 4) * 2 / s;
                    if (v >= 0 && v < 1) result.setRGB(x, y, sample(left, u, v, 0.8));
                } else {
                    u = 2 * dx / s;
                    v = (py - s / 2 + u * s / 4) * 2 / s;
                    if (v >= 0 && v < 1) result.setRGB(x, y, sample(right, u, v, 0.6));
                }
            }
        }
        return result;
    }

    private static int sample(BufferedImage source, double u, double v, double shade) {
        int color = source.getRGB((int) (u * source.getWidth()), (int) (v * source.getHeight()));
        return color & 0xFF000000 | (int) ((color >> 16 & 255) * shade) << 16
                | (int) ((color >> 8 & 255) * shade) << 8 | (int) ((color & 255) * shade);
    }

    private static String firstModel(JsonElement value) {
        if (value == null) return null;
        if (value.isJsonObject()) {
            var object = value.getAsJsonObject();
            if (object.has("model") && object.get("model").isJsonPrimitive()) return object.get("model").getAsString();
            for (var child : object.entrySet()) {
                String model = firstModel(child.getValue());
                if (model != null) return model;
            }
        } else if (value.isJsonArray()) {
            for (var child : value.getAsJsonArray()) {
                String model = firstModel(child);
                if (model != null) return model;
            }
        }
        return null;
    }

    private static String path(String id, String directory, String suffix) {
        int colon = id.indexOf(':');
        return "assets/" + (colon < 0 ? "minecraft" : id.substring(0, colon)) + "/"
                + directory + "/" + id.substring(colon + 1) + suffix;
    }

    private static JsonObject readJson(List<AssetSource> sources, String path) throws IOException {
        byte[] bytes = read(sources, path);
        return bytes == null ? null : json(bytes);
    }

    private static byte[] read(List<AssetSource> sources, String path) throws IOException {
        for (AssetSource source : sources) {
            byte[] data = source.read(path);
            if (data != null) return data;
        }
        return null;
    }

    private static JsonObject json(byte[] data) {
        return JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject();
    }
}
