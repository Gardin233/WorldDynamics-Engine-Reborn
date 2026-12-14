package com.thatguycy.worlddynamicsengine.tools.listener;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.thatguycy.worlddynamicsengine.tools.ToolsConfiguration;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

class EnchantmentBookFilterListenerTest {
    @Test
    void removesOnlyBlockedEnchantmentAndKeepsOtherStoredEnchants() {
        boolean startedServer = Bukkit.getServer() == null;
        if (startedServer) MockBukkit.mock();
        try {
            Enchantment mending = Registry.ENCHANTMENT.get(NamespacedKey.minecraft("mending"));
            Enchantment sharpness = Registry.ENCHANTMENT.get(NamespacedKey.minecraft("sharpness"));
            assertNotNull(mending);
            assertNotNull(sharpness);

            ItemStack book = enchantedBook(mending, sharpness);
            ItemStack filtered = EnchantmentBookFilterListener.stripBlockedEnchantments(
                    book, Set.of("minecraft:mending"));

            assertNotSame(book, filtered);
            assertEquals(Material.ENCHANTED_BOOK, filtered.getType());
            EnchantmentStorageMeta filteredMeta =
                    (EnchantmentStorageMeta) filtered.getItemMeta();
            assertFalse(filteredMeta.hasStoredEnchant(mending));
            assertTrue(filteredMeta.hasStoredEnchant(sharpness));
        } finally {
            if (startedServer) MockBukkit.unmock();
        }
    }

    @Test
    void turnsBookIntoRegularBookWhenAllStoredEnchantsAreBlocked() {
        boolean startedServer = Bukkit.getServer() == null;
        if (startedServer) MockBukkit.mock();
        try {
            Enchantment mending = Registry.ENCHANTMENT.get(NamespacedKey.minecraft("mending"));
            ItemStack filtered = EnchantmentBookFilterListener.stripBlockedEnchantments(
                    enchantedBook(mending), Set.of("minecraft:mending"));

            assertEquals(Material.BOOK, filtered.getType());
        } finally {
            if (startedServer) MockBukkit.unmock();
        }
    }

    private static ItemStack enchantedBook(Enchantment... enchantments) {
        ItemStack book = new ItemStack(Material.ENCHANTED_BOOK);
        EnchantmentStorageMeta meta = (EnchantmentStorageMeta) book.getItemMeta();
        for (Enchantment enchantment : enchantments) {
            meta.addStoredEnchant(enchantment, 1, true);
        }
        book.setItemMeta(meta);
        return book;
    }
}
