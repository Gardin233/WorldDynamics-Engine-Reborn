package com.thatguycy.worlddynamicsengine.manager.menu;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.zip.ZipFile;
import net.momirealms.craftengine.bukkit.api.event.AsyncResourcePackGenerateEvent;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

/** Observes CraftEngine's generated pack; all assets are supplied through CraftEngine resources. */
public final class GuildSkillTreeShaderPatch implements Listener {
    private final GuildSkillTreeFontPack fontPack;
    private final String snippet;

    public GuildSkillTreeShaderPatch(WorldDynamicsEngine plugin,
                                     GuildSkillTreeFontPack fontPack) {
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
            boolean ready = packIsReady(event.zipFilePath(), stamp, textShaderName());
            if (ready) {
                fontPack.markShaderReady(stamp);
            } else {
                fontPack.markShaderUnavailable(
                        "CraftEngine pack is missing the current font or managed text shader");
            }
        } catch (Exception exception) {
            fontPack.markShaderUnavailable(exception.getMessage());
        }
    }

    static boolean packIsReady(Path zipPath, String stamp, String shaderName) throws java.io.IOException {
        try (ZipFile archive = new ZipFile(zipPath.toFile())) {
            if (stamp == null) return false;
            var marker = archive.getEntry(stamp);
            var font = archive.getEntry("assets/" + GuildSkillTreeFontPack.NAMESPACE + "/font/ui.json");
            var shader = archive.getEntry("assets/minecraft/shaders/core/" + shaderName);
            if (marker == null || font == null || shader == null) return false;
            try (var input = archive.getInputStream(shader)) {
                return new String(input.readAllBytes(), StandardCharsets.UTF_8)
                        .contains(GuildSkillTreeFontPack.SHADER_MARK);
            }
        }
    }

    static String textShaderName() {
        return Bukkit.getMinecraftVersion().startsWith("1.")
                ? "rendertype_text.vsh" : "text.vsh";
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

}
