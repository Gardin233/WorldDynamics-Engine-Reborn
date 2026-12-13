package com.thatguycy.worlddynamicsengine.manager.menu;

import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

interface ManagementMenuContext extends MenuPageContext {
    void button(MenuView menu, int slot, ItemStack item, String title, List<String> lore, Runnable action);
    void managementChoices(Player player, String title, List<String> values, int page,
                           Consumer<String> select, Runnable backAction);
    String managementValue(String value);
    void managementSubmit(Player player, BooleanSupplier allowed, String title, Runnable refresh, String... args);
    void managementInput(Player player, Runnable cancel, Predicate<String> submit, String prompt, String invalid);
    void clearManagementInput(Player player);

    default void managementNumber(Player player, Runnable cancel, Predicate<String> submit) {
        managementInput(player, cancel, submit, "management.input_number", "management.invalid_number");
    }
}
