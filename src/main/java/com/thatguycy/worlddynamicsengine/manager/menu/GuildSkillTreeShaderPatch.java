package com.thatguycy.worlddynamicsengine.manager.menu;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.AtomicMoveNotSupportedException;
import java.util.Collections;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import net.momirealms.craftengine.bukkit.api.event.AsyncResourcePackGenerateEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

/** Injects QTree's marked-glyph shader helper into CraftEngine's final resource pack. */
public final class GuildSkillTreeShaderPatch implements Listener {
    private final WorldDynamicsEngine plugin;
    private final GuildSkillTreeFontPack fontPack;
    private final String snippet;

    public GuildSkillTreeShaderPatch(WorldDynamicsEngine plugin,
                                     GuildSkillTreeFontPack fontPack) {
        this.plugin = plugin;
        this.fontPack = fontPack;
        try (var input = plugin.getResource("wde_guild_fly.vsh")) {
            snippet = input == null ? "" : new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (Exception exception) {
            throw new IllegalStateException("Could not load the guild tree shader helper.", exception);
        }
    }

    @EventHandler
    public void onResourcePackGenerate(AsyncResourcePackGenerateEvent event) {
        if (snippet.isBlank()) {
            fontPack.markShaderUnavailable("shader helper resource is missing");
            return;
        }
        try {
            String stamp = fontPack.packStamp();
            if (stamp == null) return;
            PatchResult result = patchZip(event.zipFilePath());
            if (result.ready()) {
                fontPack.markShaderReady(stamp);
                if (result.modified() > 0) {
                    plugin.getLogger().info("QTree shader helper added to "
                            + result.modified() + " CraftEngine text shader(s).");
                }
            } else {
                fontPack.markShaderUnavailable(
                        "CraftEngine generated no compatible text shader");
            }
            if (!result.skipped().isEmpty()) {
                plugin.getLogger().warning("Skipped incompatible text shader(s): "
                        + String.join(", ", result.skipped()));
            }
        } catch (Exception exception) {
            fontPack.markShaderUnavailable(exception.getMessage());
        }
    }

    private PatchResult patchZip(Path zipPath) throws Exception {
        Path temporary = zipPath.resolveSibling(zipPath.getFileName() + ".wde-guild");
        int modified = 0;
        boolean ready = false;
        var skipped = new java.util.ArrayList<String>();
        try (ZipFile source = new ZipFile(zipPath.toFile());
             ZipOutputStream output = new ZipOutputStream(new FileOutputStream(temporary.toFile()))) {
            boolean fontFound = fontPack.containsCurrentFont(source);
            for (ZipEntry entry : Collections.list(source.entries())) {
                String name = entry.getName();
                byte[] data;
                try (var input = source.getInputStream(entry)) {
                    data = input.readAllBytes();
                }
                if (fontFound && isTextShader(name)) {
                    String shader = new String(data, StandardCharsets.UTF_8);
                    if (shader.contains(GuildSkillTreeFontPack.SHADER_MARK)) {
                        ready = true;
                    } else {
                        String patched = apply(shader, snippet);
                        if (patched == null) {
                            skipped.add(name);
                        } else {
                            data = patched.getBytes(StandardCharsets.UTF_8);
                            modified++;
                            ready = true;
                        }
                    }
                }
                output.putNextEntry(new ZipEntry(name));
                output.write(data);
                output.closeEntry();
            }
            ready &= fontFound;
        }
        if (modified > 0) {
            try {
                Files.move(temporary, zipPath, StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary, zipPath, StandardCopyOption.REPLACE_EXISTING);
            }
        } else {
            Files.deleteIfExists(temporary);
        }
        return new PatchResult(modified, ready, skipped);
    }

    static boolean isTextShader(String name) {
        return name.endsWith("shaders/core/rendertype_text.vsh")
                || name.endsWith("shaders/core/text.vsh");
    }

    static String apply(String shader, String helper) {
        return apply(shader, helper, false);
    }

    static String apply(String shader, String helper, boolean vanilla) {
        shader = shader.replace("\r\n", "\n");
        if (shader.contains(GuildSkillTreeFontPack.SHADER_MARK)) return shader;
        String main = "void main()";
        int mainStart = shader.indexOf(main);
        if (mainStart < 0 || shader.indexOf(main, mainStart + 1) >= 0) return null;
        for (String symbol : new String[]{
                "gl_Position", "vertexColor", "UV0", "Color", "ProjMat", "ModelViewMat"}) {
            if (!shader.contains(symbol)) return null;
        }
        boolean hasGameTime = shader.contains("globals.glsl") || shader.contains("GameTime");
        if (!hasGameTime && !vanilla) return null;

        int open = shader.indexOf('{', mainStart);
        int end = -1;
        int depth = 0;
        for (int index = open; index >= 0 && index < shader.length(); index++) {
            char character = shader.charAt(index);
            if (character == '{') {
                depth++;
            } else if (character == '}' && --depth == 0) {
                end = index;
                break;
            }
        }
        if (end < 0) return null;

        String function = shader.matches("(?s).*sampler2D\\s+Sampler0\\s*;.*")
                ? helper.replaceFirst("uniform\\s+sampler2D\\s+Sampler0\\s*;\\R?", "")
                : helper;
        String tail = """
                    vec4 qtFly = qtree_fly(UV0, Color);
                    if (qtFly.z > 0.0) {
                        gl_Position += ProjMat * ModelViewMat * vec4(qtFly.xy, 0.0, 0.0);
                        vertexColor = vec4(1.0, 1.0, 1.0, vertexColor.a * qtFly.w);
                    }
                """;
        String globals = hasGameTime ? "" : "#moj_import <minecraft:globals.glsl>\n";
        return shader.substring(0, mainStart) + globals + function + "\n"
                + shader.substring(mainStart, end) + tail + shader.substring(end);
    }

    private record PatchResult(int modified, boolean ready, java.util.List<String> skipped) {}
}
