package com.thatguycy.worlddynamicsengine.manager.menu;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GuildSkillTreeShaderPatchTest {
    @Test
    void injectsQTreeGlyphColorRestorationIntoCompatibleTextShader() {
        String shader = """
                #version 150
                uniform sampler2D Sampler0;
                uniform mat4 ProjMat;
                uniform mat4 ModelViewMat;
                uniform float GameTime;
                in vec2 UV0;
                in vec4 Color;
                out vec4 vertexColor;
                void main() {
                    vertexColor = texture(Sampler0, UV0) * Color;
                    gl_Position = ProjMat * ModelViewMat * vec4(0.0);
                }
                """;

        String patched = GuildSkillTreeShaderPatch.apply(shader, """
                uniform sampler2D Sampler0;
                vec4 qtree_fly(vec2 uv, vec4 col) { return vec4(0.0, 0.0, 1.0, 1.0); }
                """);

        assertNotNull(patched);
        assertTrue(patched.contains("qtree_fly(UV0, Color)"));
        assertTrue(patched.contains("vertexColor = vec4(1.0, 1.0, 1.0"));
        assertNotNull(GuildSkillTreeShaderPatch.apply(patched, "ignored"));
    }

    @Test
    void skipsShadersWithoutTheExpectedTextPipeline() {
        assertNull(GuildSkillTreeShaderPatch.apply(
                "void main() { gl_Position = vec4(0.0); }", "vec4 qtree_fly() { }"));
    }

    @Test
    void restoresGameTimeImportOnlyForKnownVanillaShader() {
        String shader = """
                #version 150
                uniform mat4 ProjMat;
                uniform mat4 ModelViewMat;
                in vec2 UV0;
                in vec4 Color;
                out vec4 vertexColor;
                void main() {
                    vertexColor = Color;
                    gl_Position = ProjMat * ModelViewMat * vec4(0.0);
                }
                """;
        String helper = "vec4 qtree_fly(vec2 uv, vec4 col) { return vec4(GameTime); }";
        assertNull(GuildSkillTreeShaderPatch.apply(shader, helper));
        String patched = GuildSkillTreeShaderPatch.apply(shader, helper, true);
        assertNotNull(patched);
        assertTrue(patched.contains("#moj_import <minecraft:globals.glsl>\n" + helper));
    }

    @Test
    void validatesCraftEnginePackWithoutRewritingIt(@TempDir Path folder) throws Exception {
        Path zip = folder.resolve("resource_pack.zip");
        String stamp = "assets/wde_guild_ui/textures/font/current.png";
        try (var output = new ZipOutputStream(Files.newOutputStream(zip))) {
            put(output, stamp, new byte[]{1, 2, 3});
            put(output, "assets/wde_guild_ui/font/ui.json", "{}".getBytes(StandardCharsets.UTF_8));
            put(output, "assets/minecraft/shaders/core/rendertype_text.vsh",
                    "void main() { qtree_fly(UV0, Color); }".getBytes(StandardCharsets.UTF_8));
        }
        byte[] before = Files.readAllBytes(zip);

        assertTrue(GuildSkillTreeShaderPatch.packIsReady(zip, stamp, "rendertype_text.vsh"));
        assertTrue(java.util.Arrays.equals(before, Files.readAllBytes(zip)));
    }

    private static void put(ZipOutputStream output, String name, byte[] content) throws Exception {
        output.putNextEntry(new ZipEntry(name));
        output.write(content);
        output.closeEntry();
    }
}
