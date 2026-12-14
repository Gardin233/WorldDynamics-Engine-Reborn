package com.thatguycy.worlddynamicsengine.manager.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GuildTreeClientAssetsTest {
    @Test
    void resolvesCraftEngineItemIdThroughItemModelAndTexture(@TempDir Path folder) throws Exception {
        Path pack = folder.resolve("resource_pack.zip");
        BufferedImage texture = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        texture.setRGB(3, 4, 0xFF35A7D8);
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(texture, "png", png);
        try (var output = new ZipOutputStream(java.nio.file.Files.newOutputStream(pack))) {
            put(output, "assets/world_dynamics_engine/items/crazy_for_blood.json",
                    """
                    {"model":{"type":"minecraft:model","model":"world_dynamics_engine:item/blood_mark"}}
                    """.getBytes(StandardCharsets.UTF_8));
            put(output, "assets/world_dynamics_engine/models/item/blood_mark.json",
                    """
                    {"parent":"minecraft:item/generated","textures":{"layer0":"world_dynamics_engine:item/blood_mark"}}
                    """.getBytes(StandardCharsets.UTF_8));
            put(output, "assets/world_dynamics_engine/textures/item/blood_mark.png", png.toByteArray());
        }

        try (var archive = new java.util.zip.ZipFile(pack.toFile())) {
            BufferedImage icon = GuildTreeClientAssets.icon(archive, List.of(),
                    "ce:world_dynamics_engine:crazy_for_blood", 32);
            assertNotNull(icon);
            assertEquals(32, icon.getWidth());
            assertEquals(32, icon.getHeight());
            assertEquals(0xFF35A7D8, icon.getRGB(6, 8));
        }
    }

    private static void put(ZipOutputStream output, String name, byte[] data) throws Exception {
        output.putNextEntry(new ZipEntry(name));
        output.write(data);
        output.closeEntry();
    }
}
