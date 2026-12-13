package com.thatguycy.worlddynamicsengine.manager.menu;

import com.thatguycy.worlddynamicsengine.manager.HonorsManager;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import org.bukkit.Material;
import org.bukkit.entity.Player;

/** Displays live honor holders and the ten leading nations. */
final class HonorsMenu {
    private record Display(String id, Material icon) {}

    private static final List<Display> DISPLAYS = List.of(
            new Display(HonorsManager.MILITARY_HEGEMONY, Material.IRON_SWORD),
            new Display(HonorsManager.CULTURE_HEGEMONY, Material.ENCHANTED_BOOK),
            new Display(HonorsManager.ECONOMIC_HEGEMONY, Material.GOLD_INGOT),
            new Display(HonorsManager.THEODOSIAN_WALL, Material.SHIELD),
            new Display(HonorsManager.HUNDRED_BATTLES_LION, Material.CROSSBOW),
            new Display(HonorsManager.LORD_OF_ALL_NATIONS, Material.BLUE_BANNER),
            new Display(HonorsManager.MASTER_OF_RACES, Material.TOTEM_OF_UNDYING),
            new Display(HonorsManager.KING_OF_CRUSADERS, Material.GOLDEN_SWORD),
            new Display(HonorsManager.ONE_MAN_TIGER, Material.PLAYER_HEAD),
            new Display(HonorsManager.WORLD_EMPORIUM, Material.BELL),
            new Display(HonorsManager.WORLD_DESIRED_CITY, Material.NETHER_STAR),
            new Display(HonorsManager.MELTING_POT, Material.BREWING_STAND),
            new Display(HonorsManager.FREE_CITY, Material.BEACON),
            new Display(HonorsManager.KING_OF_KINGS, Material.NETHERITE_HELMET),
            new Display(HonorsManager.GREAT_POWERS, Material.MAP));

    private final MenuPageContext context;
    private final HonorsManager honors;

    HonorsMenu(MenuPageContext context, HonorsManager honors) {
        this.context = context;
        this.honors = honors;
    }

    void open(Player player) {
        if (honors == null || !honors.isEnabled()) {
            player.sendMessage(context.text("honors.unavailable"));
            return;
        }

        Map<String, HonorsManager.Award> awards = honors.currentAwards().stream()
                .collect(java.util.stream.Collectors.toMap(
                        HonorsManager.Award::id, Function.identity()));
        MenuView menu = context.menu(player, context.text("honors.menu_title"));
        for (int slot = 0; slot < DISPLAYS.size(); slot++) {
            Display display = DISPLAYS.get(slot);
            HonorsManager.Award award = awards.get(display.id());
            if (award == null) continue;
            context.button(menu, slot, display.icon(), context.text("honors." + display.id()),
                    lore(award), null);
        }
        context.back(menu, () -> context.openHome(player));
        player.openInventory(menu.inventory);
    }

    private List<String> lore(HonorsManager.Award award) {
        List<String> lines = new ArrayList<>();
        lines.add(context.text("honors.description." + award.id()));
        lines.add("");
        if (HonorsManager.GREAT_POWERS.equals(award.id())) {
            if (award.holders().isEmpty()) {
                lines.add(context.text("honors.no_holder"));
                return lines;
            }
            for (int index = 0; index < award.holders().size(); index++) {
                var holder = award.holders().get(index);
                lines.add(context.text("honors.power_line", index + 1, holder.name(),
                        format(holder.value())));
            }
            return lines;
        }
        if (award.holders().isEmpty()) {
            lines.add(context.text("honors.no_holder"));
            return lines;
        }

        int visible = Math.min(8, award.holders().size());
        for (int index = 0; index < visible; index++) {
            var holder = award.holders().get(index);
            lines.add(context.text("honors.holder", holder.name(), format(holder.value())));
        }
        if (award.holders().size() > visible) {
            lines.add(context.text("honors.more_holders", award.holders().size() - visible));
        }
        return lines;
    }

    private String format(double value) {
        DecimalFormat format = new DecimalFormat("#,##0.##",
                DecimalFormatSymbols.getInstance(Locale.ROOT));
        return format.format(value);
    }
}
