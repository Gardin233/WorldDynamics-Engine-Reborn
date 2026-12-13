package com.thatguycy.worlddynamicsengine.manager.menu;

import com.thatguycy.worlddynamicsengine.command.MenuActionExecutor;
import com.thatguycy.worlddynamicsengine.api.background.BackgroundEditor;
import com.thatguycy.worlddynamicsengine.api.background.BackgroundSystem;
import com.thatguycy.worlddynamicsengine.model.background.RoleBackgroundStage;
import com.thatguycy.worlddynamicsengine.model.war.WarReason;
import com.thatguycy.worlddynamicsengine.model.WDEresident;
import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import java.io.File;
import java.io.InputStreamReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Predicate;
import org.bukkit.Bukkit;
import com.thatguycy.worlddynamicsengine.util.TextColors;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.Material;
import org.bukkit.Sound;

/**
 * 负责菜单导航、共享界面操作、事件分发与会话清理。
 */
public class PlayerMenuManager implements Listener, WarMenu.Context {
    private final WorldDynamicsEngine plugin;
    private final BackgroundMenu backgroundMenu;
    private final CaravanTradeMenu caravanTradeMenu;
    private final WarMenu warMenu;
    private final HonorsMenu honorsMenu;
    private final TownManagementMenu townMenu;
    private final NationManagementMenu nationMenu;
    private final CultureMenu cultureMenu;
    private final GuildMenu guildMenu;
    private final OrganizationMenu organizationMenu;
    private final PeaceTreatyMenu peaceMenu;
    private final Map<UUID, ManagementInput> managementInputs = new ConcurrentHashMap<>();
    private FileConfiguration messages;
    private boolean resetting;
    private UUID openingBackgroundDialog;

    public PlayerMenuManager(WorldDynamicsEngine plugin) {
        this.plugin = plugin;
        var actions = new MenuActionExecutor(plugin);
        backgroundMenu = new BackgroundMenu(this);
        warMenu = new WarMenu(this, actions);
        var governance = new GovernanceMenuSupport(plugin);
        townMenu = new TownManagementMenu(this, governance);
        nationMenu = new NationManagementMenu(this, governance, this::openTownManagement);
        cultureMenu = new CultureMenu(this, actions);
        peaceMenu = new PeaceTreatyMenu(this, actions);
        honorsMenu = new HonorsMenu(this, plugin.getHonorsManager());
        guildMenu = new GuildMenu(this);
        organizationMenu = new OrganizationMenu(this, governance, warMenu, peaceMenu,
                this::openNationManagement, this::openTownManagement, cultureMenu::openReligionDetail);
        caravanTradeMenu = new CaravanTradeMenu(plugin);
        plugin.getServer().getPluginManager().registerEvents(caravanTradeMenu, plugin);
        reload();
    }

    public void reload() {
        closeMenus();
        String resourcePath = "lang/zh_cn/message.yml";
        File file = new File(plugin.getDataFolder(), resourcePath);
        if (!file.exists()) {
            plugin.saveResource(resourcePath, false);
        }
        messages = YamlConfiguration.loadConfiguration(file);
        try (var stream = plugin.getResource(resourcePath)) {
            if (stream != null) {
                var defaults = YamlConfiguration.loadConfiguration(new InputStreamReader(stream, StandardCharsets.UTF_8));
                messages.setDefaults(defaults);
                messages.options().copyDefaults(true);
                messages.save(file);
            }
        } catch (IOException ex) {
            plugin.getLogger().warning("Failed to load menu messages: " + ex.getMessage());
        }
    }

    public void closeMenus() {
        resetting = true;
        cultureMenu.clear();
        managementInputs.clear();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getOpenInventory().getTopInventory().getHolder() instanceof MenuView) {
                player.closeInventory();
            }
        }
        resetting = false;
        caravanTradeMenu.closeViews();
    }

    @Override
    public WorldDynamicsEngine plugin() {
        return plugin;
    }

    @Override
    public BackgroundSystem backgrounds() {
        return plugin.getBackgroundSystem();
    }

    @Override
    public void executeCommand(Player player, String... args) {
        plugin.getCommand("wde").execute(player, "wde", args);
    }

    @Override
    public String text(String key, Object... args) {
        String value = messages.getString("ui." + key, key);
        return TextColors.translateAlternateColorCodes('&', args.length == 0 ? value : String.format(value, args));
    }

    public void sendDoctrineViolation(Player player, String doctrineId) {
        cultureMenu.sendDoctrineViolation(player, doctrineId, messages);
    }

    @Override
    public WDEresident resident(Player player) {
        return plugin.getResidentManager().getOrCreateResident(player.getUniqueId(), player.getName());
    }

    public void openHome(Player player) {
        MenuView menu = menu(player, text("home"));
        button(menu, 20, Material.WRITABLE_BOOK, text("background"), List.of(text("background_hint")),
                () -> openBackground(player));
        button(menu, 24, Material.ENCHANTED_BOOK, text("ideology"), List.of(text("ideology_hint")),
                () -> openIdeology(player));
        button(menu, 40, Material.WRITTEN_BOOK, text("peace.title"), List.of(text("peace.hint")),
                () -> openPeaceTreaty(player, null));
        button(menu, 30, Material.BLUE_BANNER, text("management.nation"), List.of(), () -> openNationManagement(player, null));
        button(menu, 32, Material.GRASS_BLOCK, text("management.town"), List.of(), () -> openTownManagement(player, null));
        button(menu, 38, Material.GOLD_BLOCK, text("orgmenu.title"), List.of(), () -> openOrganizationBrowser(player, null, 0));
        button(menu, 36, Material.IRON_SWORD, text("war.title"), List.of(), () -> openWarMenu(player));
        button(menu, 22, Material.NETHER_STAR, text("honors.home_title"),
                List.of(text("honors.home_hint")), () -> honorsMenu.open(player));
        button(menu, 26, Material.NAME_TAG, plugin.getLocaleMessage("guild_menu_title"),
                List.of(plugin.getLocaleMessage("guild_menu_hint")), () -> guildMenu.open(player));
        var town = GovernanceMenuSupport.playerTown(player);
        var townData = town == null ? null : plugin.getTownManager().getTown(town.getName());
        boolean conscript = townData != null && townData.isConscript(player.getName());
        boolean mayor = town != null && town.getMayor() != null && town.getMayor().getUUID().equals(player.getUniqueId());
        var guildManager = plugin.getGuildManager();
        var guild = guildManager == null ? null : guildManager.getPlayerGuild(player.getUniqueId());
        boolean mercenary = guildManager != null && guildManager.isMercenaryGuild(guild);
        String nationName = town == null || town.getNationOrNull() == null
                ? null : town.getNationOrNull().getName();
        boolean outlawed = mercenary && guildManager.isIllegalInNation(guild.getGuildUuid(), nationName);
        boolean hiredByTown = mercenary && town != null && !outlawed
                && guildManager.isEmployedByTown(guild.getGuildUuid(), town.getName());
        boolean hiredByNation = mercenary && !outlawed && nationName != null
                && guildManager.isEmployedByNation(guild.getGuildUuid(), nationName);
        if (town != null && town.getNationOrNull() != null
                && (conscript || mayor || hiredByNation)) {
            rallyButton(menu, 42, player, true);
        }
        if (conscript || hiredByTown) rallyButton(menu, 44, player, false);
        button(menu, 49, Material.BARRIER, text("close"), List.of(), player::closeInventory);
        player.openInventory(menu.inventory);
    }

    public void openGuildMenu(Player player) {
        guildMenu.open(player);
    }

    private void rallyButton(MenuView menu, int slot, Player player, boolean national) {
        var config = national ? plugin.getNationConfig() : plugin.getTownConfig();
        if (!config.getBoolean("rally.enabled", true) || national && !plugin.armyEnabled) return;
        String scope = national ? "nation" : "town";
        String cost = mercenaryRallyCost(player, national, config);
        String currency = plugin.getDefaultEconomyCurrency();
        String title = text("rally." + scope);
        List<String> lore = List.of(text("rally.cost", cost, currency), text("rally.hint"));
        button(menu, slot, Material.ENDER_PEARL, title, lore, () ->
                confirm(player, title, lore, () -> openHome(player), () -> {
                    var latest = national ? plugin.getNationConfig() : plugin.getTownConfig();
                    if (!cost.equals(mercenaryRallyCost(player, national, latest))
                            || !currency.equals(plugin.getDefaultEconomyCurrency())) {
                        player.sendMessage(text("stale"));
                        openHome(player);
                        return;
                    }
                    player.closeInventory();
                    executeCommand(player, "rally", scope);
                }));
    }

    private String mercenaryRallyCost(Player player, boolean national,
                                      org.bukkit.configuration.file.FileConfiguration config) {
        String baseCost = config.getString("rally.cost", national ? "62.50" : "25.00");
        var guildManager = plugin.getGuildManager();
        var town = GovernanceMenuSupport.playerTown(player);
        var guild = guildManager == null ? null : guildManager.getPlayerGuild(player.getUniqueId());
        if (town == null || guildManager == null || !guildManager.isMercenaryGuild(guild)) return baseCost;
        String nationName = town.getNationOrNull() == null ? null : town.getNationOrNull().getName();
        if (guildManager.isIllegalInNation(guild.getGuildUuid(), nationName)) return baseCost;
        boolean employed = national
                ? nationName != null && guildManager.isEmployedByNation(guild.getGuildUuid(), nationName)
                : guildManager.isEmployedByTown(guild.getGuildUuid(), town.getName());
        if (!employed) return baseCost;
        try {
            return new java.math.BigDecimal(baseCost)
                    .add(guildManager.getMercenaryRallySurcharge()).stripTrailingZeros().toPlainString();
        } catch (NumberFormatException exception) {
            return baseCost;
        }
    }

    public void openWarMenu(Player player) {
        warMenu.open(player);
    }

    /** 打开新的页面；临时草稿和确认流程仍由对应页面自行创建。 */
    public void openPage(Player player, MenuPage page, List<String> args) {
        boolean hasPageAccess = player.hasPermission("wde.player")
                || page == MenuPage.CARAVAN_TRADES && player.hasPermission("wde.admin.event");
        if (!page.accepts(args.size()) || !hasPageAccess) return;
        String first = args.isEmpty() ? null : args.getFirst();
        String second = args.size() < 2 ? null : args.get(1);
        switch (page) {
            case HOME -> openHome(player);
            case HONORS -> honorsMenu.open(player);
            case CARAVAN_TRADES -> {
                if (player.hasPermission("wde.admin.event")) {
                    caravanTradeMenu.openList(player, 0);
                } else {
                    player.sendMessage(plugin.getLocaleMessage(
                            player.getLocale(), "command_no_permission"));
                }
            }
            case WAR -> {
                if (first == null) openWarMenu(player);
                else warMenu.openAgainst(player, first);
            }
            case WAR_DETAIL -> warMenu.openDetail(player, first, 0);
            case WAR_DECLARE -> warMenu.openDeclaration(player, first, second);
            case TOWN -> openTownManagement(player, first);
            case NATION -> openNationManagement(player, first);
            case CONSCRIPT -> townMenu.openConscript(player, first, second);
            case ORGANIZATIONS -> openOrganizationBrowser(player, null, 0);
            case ORGANIZATION -> openOrganization(player, first);
            case ORG_MEMBERS, ORG_APPLICATIONS, ORG_WAR_VOTES, ORG_WARS ->
                    organizationMenu.openSection(player, page, first);
            case SUBJECT -> organizationMenu.openSovereignSubject(player, first, second);
            case PEACE -> openPeaceTreaty(player, first);
            case PEACE_INBOX -> openPeaceInbox(player, first);
            case PEACE_RECEIVED -> peaceMenu.openReceived(player, first, second);
            case BACKGROUND -> openBackground(player);
            case BACKGROUND_STAGE, BACKGROUND_DETAIL -> {
                BackgroundSystem backgrounds = plugin.getBackgroundSystem();
                var stage = RoleBackgroundStage.fromString(first);
                if (stage == null || second != null && backgrounds.getDefinition(stage, second) == null) {
                    player.sendMessage(text("stale"));
                } else if (!backgrounds.isEnabled()) {
                    player.sendMessage(text("unavailable"));
                } else if (stage == RoleBackgroundStage.ADULTHOOD
                        && !backgrounds.hasSelectedStage(resident(player), RoleBackgroundStage.CHILDHOOD)) {
                    player.sendMessage(text("locked"));
                } else if (second == null) plugin.getBackgroundEditor().openStage(player, stage);
                else plugin.getBackgroundEditor().openConfirmation(player, stage, second);
            }
            case CULTURE -> openIdeology(player);
            case CULTURE_LIST, CULTURE_MANAGE -> cultureMenu.openReligionList(player, 0, page == MenuPage.CULTURE_MANAGE);
            case CULTURE_DETAIL, TREASURY, DOCTRINES, ATTITUDES, MEMES ->
                    cultureMenu.openSection(player, page, first, second);
        }
    }

    @Override
    public void managementChoices(Player player, String title, List<String> values, int page,
                                   Consumer<String> select, Runnable backAction) {
        MenuView menu = menu(player, title);
        int start = paginate(menu, values.size(), page, p -> managementChoices(player, title, values, p, select, backAction));
        for (int i = start; i < Math.min(start + 45, values.size()); i++) {
            String value = values.get(i);
            button(menu, i - start, Material.PAPER, managementValue(value), List.of(text("preview")), () -> select.accept(value));
        }
        back(menu, backAction);
        player.openInventory(menu.inventory);
    }

    @Override
    public String managementValue(String value) {
        var reason = WarReason.parse(value);
        if (reason != null) return plugin.getLocaleMessage(reason.messageKey());
        var governments = plugin.getNationGovernmentRegistry();
        var government = governments == null ? null : governments.getGovernment(value);
        if (government != null && !List.of("DICTATORSHIP", "DEMOCRACY", "NOBLE_COUNCIL",
                "MONARCHIC_PARLIAMENT").contains(government.id())) {
            return government.displayName();
        }
        return switch (value) {
            case "TRADE_ALLIANCE", "MILITARY_ALLIANCE", "SOVEREIGN_EMPIRE", "IDEOLOGICAL_ALLIANCE" ->
                    text("orgmenu.types." + value.toLowerCase(Locale.ROOT));
            case "DICTATORSHIP", "DEMOCRACY", "NOBLE_COUNCIL", "MONARCHIC_PARLIAMENT", "REPUBLIC", "FIXED",
                    "fixed", "yes", "no", "none", "None" ->
                    text("management.values." + value.toLowerCase(Locale.ROOT));
            default -> value;
        };
    }

    @Override
    public void managementSubmit(Player player, BooleanSupplier allowed, String title, Runnable refresh, String... args) {
        if (!allowed.getAsBoolean()) { player.sendMessage(text("management.denied")); refresh.run(); return; }
        confirm(player, title, List.of(text("management.confirm_hint")), refresh, () -> {
            if (!allowed.getAsBoolean()) {
                player.sendMessage(text("management.denied")); refresh.run(); return;
            }
            executeCommand(player, args);
            refresh.run();
        });
    }

    public void openTownManagement(Player player, String requested) {
        townMenu.open(player, requested);
    }

    public void openNationManagement(Player player, String requested) {
        nationMenu.open(player, requested);
    }

    /**
     * 保存一次菜单聊天输入的有效期、取消回调、提交校验与当前状态校验。
     */
    private record ManagementInput(long deadline, Runnable cancel, Predicate<String> submit,
                                   String prompt, String invalid) {}

    @Override
    public void clearManagementInput(Player player) {
        managementInputs.remove(player.getUniqueId());
    }

    @Override
    public void managementInput(Player player, Runnable cancel, Predicate<String> submit, String prompt, String invalid) {
        cultureMenu.clearNameInput(player.getUniqueId());
        ManagementInput input = new ManagementInput(System.currentTimeMillis() + 60_000L, cancel, submit, prompt, invalid);
        managementInputs.put(player.getUniqueId(), input);
        player.closeInventory();
        player.sendMessage(text(prompt));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (managementInputs.remove(player.getUniqueId(), input) && player.isOnline()) {
                player.sendMessage(text("input_expired")); cancel.run();
            }
        }, 1200L);
    }

    public void openOrganizationBrowser(Player player, String type, int page) {
        organizationMenu.openOrganizationBrowser(player, type, page);
    }

    @Override
    public void openOrganization(Player player, String name) {
        organizationMenu.openOrganization(player, name);
    }

    @Override
    public void openPeaceTreaty(Player player, String organization) {
        peaceMenu.openPeaceTreaty(player, organization);
    }

    public void openPeaceInbox(Player player, String organization) {
        peaceMenu.openPeaceInbox(player, organization);
    }

    public void sendPlayerOnly(org.bukkit.command.CommandSender sender) {
        sender.sendMessage(text("player_only"));
    }

    public void openBackground(Player player) {
        plugin.getBackgroundEditor().open(player);
    }

    public void openBackgroundConfirmation(Player player, RoleBackgroundStage stage, String backgroundId) {
        plugin.getBackgroundEditor().openConfirmation(player, stage, backgroundId);
    }

    /**
     * 获取供插件服务注册使用的内置背景编辑器。
     *
     * @return 内置编辑器服务
     */
    public BackgroundEditor getBuiltInBackgroundEditor() {
        return backgroundMenu;
    }

    @Override
    public void showBackgroundDialog(Player player, io.papermc.paper.dialog.Dialog dialog) {
        // 为打开对话框而关闭物品栏时，不得触发强制选择界面的重新打开。
        openingBackgroundDialog = player.getUniqueId();
        try {
            if (player.getOpenInventory().getTopInventory().getType() != InventoryType.CRAFTING) {
                player.closeInventory();
            }
            player.showDialog(dialog);
        } finally {
            openingBackgroundDialog = null;
        }
    }

    public boolean openCommunityBackgroundAdminEditor(Player player, String backgroundId) {
        return plugin.getBackgroundEditor().openCommunityBackgroundAdminEditor(player, backgroundId);
    }

    public void openIdeology(Player player) {
        cultureMenu.openIdeology(player);
    }

    public void openIdeologyTreasury(Player player, String name) {
        cultureMenu.openIdeologyTreasury(player, name);
    }

    @EventHandler
    public void onChat(AsyncPlayerChatEvent event) {
        ManagementInput management = managementInputs.remove(event.getPlayer().getUniqueId());
        if (management != null) {
            event.setCancelled(true);
            String value = event.getMessage().trim();
            Bukkit.getScheduler().runTask(plugin, () -> {
                Player player = event.getPlayer();
                if (!player.isOnline() || resetting || !player.hasPermission("wde.player")) return;
                if (System.currentTimeMillis() > management.deadline() || value.equalsIgnoreCase("cancel")) {
                    player.sendMessage(text("management.input_cancelled"));
                    management.cancel().run();
                } else if (!management.submit().test(value)) {
                    player.sendMessage(text(management.invalid()));
                    managementInput(player, management.cancel(), management.submit(), management.prompt(), management.invalid());
                }
            });
            return;
        }
        cultureMenu.onChat(event);
    }

    @Override
    public void confirm(Player player, String title, List<String> lore, Runnable cancel, Runnable apply) {
        MenuView menu = menu(player, text("confirm"));
        button(menu, 22, Material.WRITTEN_BOOK, title, lore, null);
        button(menu, 30, Material.LIME_DYE, text("confirm_button"), List.of(), apply);
        button(menu, 32, Material.RED_DYE, text("cancel"), List.of(), cancel);
        player.openInventory(menu.inventory);
    }

    @Override
    public void success(Player player) {
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 1.3f);
    }

    @Override
    public MenuView menu(Player player, String title) {
        return new MenuView(player.getUniqueId(), title);
    }

    @Override
    public void button(MenuView menu, int slot, Material material, String title, List<String> lore, Runnable action) {
        button(menu, slot, new ItemStack(material), title, lore, action);
    }

    @Override
    public void button(MenuView menu, int slot, ItemStack baseItem, String title, List<String> lore, Runnable action) {
        ItemStack item = baseItem == null ? new ItemStack(Material.BARRIER) : baseItem.clone();
        if (item.getType().isAir()) {
            item = new ItemStack(Material.BARRIER);
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            meta = Bukkit.getItemFactory().getItemMeta(item.getType());
            if (meta == null) {
                item = new ItemStack(Material.BARRIER);
                meta = item.getItemMeta();
            }
        }
        meta.setDisplayName(TextColors.translateAlternateColorCodes('&', title));
        List<String> lines = new ArrayList<>();
        for (String line : lore) {
            for (String paragraph : line.split("\\R")) {
                // 对过长描述进行换行，确保自定义故事在提示框中仍清晰可读。
                String colored = TextColors.translateAlternateColorCodes('&', paragraph);
                int offset = 0;
                String carry = "";
                while (offset < colored.length()) {
                    int end = Math.min(offset + 32, colored.length());
                    if (end < colored.length() && (colored.charAt(end - 1) == TextColors.COLOR_CHAR
                            || Character.isHighSurrogate(colored.charAt(end - 1)))) end--;
                    String part = colored.substring(offset, end);
                    lines.add(TextColors.GRAY + carry + part);
                    carry = TextColors.getLastColors(carry + part);
                    offset = end;
                }
            }
        }
        meta.setLore(lines);
        item.setItemMeta(meta);
        menu.inventory.setItem(slot, item);
        if (action != null) menu.actions.put(slot, action);
    }

    @Override
    public int paginate(MenuView menu, int size, int requested, IntConsumer openPage) {
        int pages = Math.max(1, (size + 44) / 45);
        int page = Math.max(0, Math.min(requested, pages - 1));
        if (size == 0) button(menu, 22, Material.GRAY_DYE, text("empty"), List.of(), null);
        if (page > 0) button(menu, 45, Material.ARROW, text("previous"), List.of(), () -> openPage.accept(page - 1));
        button(menu, 50, Material.PAPER, text("page", page + 1, pages), List.of(), null);
        if (page + 1 < pages) button(menu, 53, Material.ARROW, text("next"), List.of(), () -> openPage.accept(page + 1));
        return page * 45;
    }

    @Override
    public void back(MenuView menu, Runnable action) {
        button(menu, 49, Material.ARROW, text("back"), List.of(), action);
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof MenuView menu)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player) || !menu.owner.equals(player.getUniqueId())
                || menu.busy || event.getRawSlot() < 0 || event.getRawSlot() >= menu.inventory.getSize()
                || !(event.isLeftClick() || event.isRightClick())) return;
        Runnable action = menu.actions.get(event.getRawSlot());
        if (action == null) return;
        menu.busy = true;
        // 物品栏切换必须在点击事件结束后执行；每个视图每 tick 最多提交一次。
        Bukkit.getScheduler().runTask(plugin, () -> {
            try {
                if (!player.hasPermission("wde.player")) {
                    player.sendMessage(plugin.getLocaleMessage("command_no_permission"));
                    player.closeInventory();
                    return;
                }
                if (player.isOnline() && player.getOpenInventory().getTopInventory() == menu.inventory) action.run();
            } finally {
                menu.busy = false;
            }
        });
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof MenuView) event.setCancelled(true);
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (resetting || !(event.getInventory().getHolder() instanceof MenuView)
                || !(event.getPlayer() instanceof Player player)
                || player.getUniqueId().equals(openingBackgroundDialog)) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline() && !cultureMenu.hasNameInput(player.getUniqueId())
                    && !managementInputs.containsKey(player.getUniqueId())
                    && plugin.getBackgroundSystem().shouldLockMovement(player)
                    && player.getOpenInventory().getTopInventory().getType() == InventoryType.CRAFTING) {
                openBackground(player);
            }
        }, 5L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        cultureMenu.clearPlayer(event.getPlayer().getUniqueId());
        managementInputs.remove(event.getPlayer().getUniqueId());
    }

}
