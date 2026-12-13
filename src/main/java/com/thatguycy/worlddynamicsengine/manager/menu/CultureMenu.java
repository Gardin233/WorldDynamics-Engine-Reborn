package com.thatguycy.worlddynamicsengine.manager.menu;

import com.thatguycy.worlddynamicsengine.command.ideology.ReligionCommand;
import com.thatguycy.worlddynamicsengine.command.MenuActionExecutor;
import com.thatguycy.worlddynamicsengine.manager.ideology.governance.IdeologyTreasuryManager;
import com.thatguycy.worlddynamicsengine.manager.ideology.religion.ReligionManager;
import com.thatguycy.worlddynamicsengine.model.IdeologyDoctrineAttitudeDefinition;
import com.thatguycy.worlddynamicsengine.model.IdeologyDoctrineDefinition;
import com.thatguycy.worlddynamicsengine.model.IdeologyMemeDefinition;
import com.thatguycy.worlddynamicsengine.model.WDEChurch;
import com.thatguycy.worlddynamicsengine.model.WDEreligion;
import com.thatguycy.worlddynamicsengine.util.TextColors;
import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.concurrent.ConcurrentHashMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.Material;

final class CultureMenu {
    private static final String ARMOR_DOCTRINE_ID = "gardin233:wder/armor_wearing";
    private final ManagementMenuContext context;
    private final WorldDynamicsEngine plugin;
    private final ReligionManager religions;
    private final ReligionCommand religionCommand;
    private final MenuActionExecutor actions;
    private final Map<UUID, Long> nameInputs = new ConcurrentHashMap<>();
    private final Map<UUID, Map<String, Long>> violationNotices = new HashMap<>();

    CultureMenu(ManagementMenuContext context, MenuActionExecutor actions) {
        this.context = context;
        this.plugin = context.plugin();
        this.actions = actions;
        religions = plugin.getReligionManager();
        religionCommand = new ReligionCommand(plugin.getNationManager(), plugin.getTownManager(),
                plugin.getResidentManager(), religions, plugin.getEconomyBridge(),
                plugin.getIdeologyChurchManager(), plugin.getIdeologyRitualManager());
    }

    void clear() {
        nameInputs.clear();
        violationNotices.clear();
    }

    void clearPlayer(UUID playerId) {
        clearNameInput(playerId);
        violationNotices.remove(playerId);
    }

    void clearNameInput(UUID playerId) {
        nameInputs.remove(playerId);
    }

    boolean hasNameInput(UUID playerId) {
        return nameInputs.containsKey(playerId);
    }

    void openSection(Player player, MenuPage page, String first, String second) {
        WDEreligion religion = religions.getReligion(first);
        if (!plugin.religionEnabled || religion == null) {
            player.sendMessage(context.text("unavailable"));
            return;
        }
        String name = religion.getReligionName();
        switch (page) {
            case CULTURE_DETAIL -> openReligionDetail(player, name);
            case TREASURY -> openIdeologyTreasury(player, name);
            case DOCTRINES -> openDoctrines(player, name, 0);
            case ATTITUDES -> {
                var doctrine = religions.getDoctrine(second);
                if (doctrine == null) player.sendMessage(context.text("stale"));
                else openAttitudes(player, name, doctrine.getId(), 0, 0);
            }
            case MEMES -> openMemes(player, name, 0,
                    new LinkedHashSet<>(religions.getConfiguredMemes(religion.getMemes())));
            default -> throw new IllegalStateException();
        }
    }

    private static String formatMoodDelta(int delta) {
        return delta > 0 ? "+" + delta : Integer.toString(delta);
    }

    void sendDoctrineViolation(Player player, String doctrineId, FileConfiguration messages) {
        String message = messages.getString("ui.doctrine_violation", "");
        if (message.isBlank()) return;
        long now = System.currentTimeMillis();
        long cooldown = Math.max(0L, messages.getLong("ui.doctrine_violation_cooldown_seconds", 30L));
        Map<String, Long> notices = violationNotices.computeIfAbsent(player.getUniqueId(), id -> new HashMap<>());
        Long last = notices.get(doctrineId);
        if (last != null && (now - last) / 1000L < cooldown) return;
        notices.put(doctrineId, now);
        player.sendMessage(TextColors.translateAlternateColorCodes('&', message
                .replace("%player_name%", player.getName())
                .replace("%doctrine_name%", religions.getDoctrineDisplayName(doctrineId))));
    }

    private ItemStack ideologyIcon(Player player, String category, String id, Material fallback) {
        String value = switch (category) {
            case "doctrines" -> {
                var doctrine = religions.getDoctrine(id);
                yield doctrine == null ? "" : doctrine.getIcon();
            }
            case "memes" -> {
                var meme = religions.getMeme(id);
                yield meme == null ? "" : meme.getIcon();
            }
            default -> "";
        };
        if (value != null) {
            value = value.trim();
        }
        if (value != null && !value.isBlank()) {
            Material material = Material.matchMaterial(value);
            if (material != null && material.isItem() && !material.isAir()) {
                return new ItemStack(material);
            }
            var integration = plugin.getCraftEngineIntegration();
            if (integration != null) {
                ItemStack item = integration.createItemStack(value, player);
                if (item != null && item.getType().isItem() && !item.getType().isAir()) {
                    return item;
                }
            }
        }
        return new ItemStack(fallback);
    }

    void openIdeology(Player player) {
        if (!plugin.religionEnabled) {
            player.sendMessage(context.text("unavailable"));
            return;
        }
        MenuView menu = context.menu(player, context.text("ideology"));
        context.button(menu, 20, Material.ENCHANTED_BOOK, context.text("join"),
                List.of(context.text("current", currentFaith(player)), context.text("mood", plugin.getMoodManager().getMood(player)),
                        context.text("ideology_hint")),
                () -> openReligionList(player, 0, false));
        if (religions.isReligionLeader(player.getUniqueId())) {
            context.button(menu, 22, Material.BARRIER, context.text("create"),
                    List.of(context.text("creation_leader_blocked")), null);
        } else {
            context.button(menu, 22, Material.WRITABLE_BOOK, context.text("create"),
                    List.of(context.text("creation_cost", plugin.getEconomyBridge().format(plugin.getReligionCreationCostCharge()))),
                    () -> beginNameInput(player));
        }
        context.button(menu, 24, Material.BOOKSHELF, context.text("manage"), List.of(context.text("readonly")),
                () -> openReligionList(player, 0, true));
        context.button(menu, 47, Material.NAME_TAG, context.text("current", currentFaith(player)),
                List.of(context.text("mood", plugin.getMoodManager().getMood(player)), context.text("single_faith")), null);
        context.back(menu, () -> context.openHome(player));
        player.openInventory(menu.inventory);
    }

    private String currentFaith(Player player) {
        String name = context.resident(player).getReligionName();
        return name == null || name.isBlank() || name.equalsIgnoreCase("none") ? context.text("none") : name;
    }

    void openReligionList(Player player, int page, boolean ownOnly) {
        if (!plugin.religionEnabled) return;
        List<String> names = new ArrayList<>(religions.getAllReligionNames());
        if (ownOnly) names.removeIf(name -> !isLeader(player, religions.getReligion(name)));
        names.sort(String.CASE_INSENSITIVE_ORDER);
        MenuView menu = context.menu(player, context.text(ownOnly ? "manage" : "ideology"));
        int start = context.paginate(menu, names.size(), page, p -> openReligionList(player, p, ownOnly));
        for (int i = start; i < Math.min(start + 45, names.size()); i++) {
            String name = names.get(i);
            WDEreligion religion = religions.getReligion(name);
            context.button(menu, i - start, Material.ENCHANTED_BOOK, name,
                    List.of(context.text(religion.getGovernanceMode() == WDEreligion.GovernanceMode.SYNODAL
                                    ? "former_leader" : "leader", religion.getPontiffName()),
                            context.text("preview")),
                    () -> openReligionDetail(player, name));
        }
        context.back(menu, () -> openIdeology(player));
        player.openInventory(menu.inventory);
    }

    void openReligionDetail(Player player, String name) {
        WDEreligion religion = religions.getReligion(name);
        if (religion == null || !plugin.religionEnabled) return;
        MenuView menu = context.menu(player, context.text("detail", name));
        context.button(menu, 13, Material.ENCHANTED_BOOK, name,
                List.of(context.text("founder", religion.getFounderName()),
                        context.text(religion.getGovernanceMode() == WDEreligion.GovernanceMode.SYNODAL
                                ? "former_leader" : "leader", religion.getPontiffName())), null);
        context.button(menu, 20, Material.BOOK, context.text("doctrines", name), List.of(context.text("readonly")),
                () -> openDoctrines(player, name, 0));
        context.button(menu, 24, Material.AMETHYST_SHARD, context.text("memes", name), List.of(context.text("readonly")),
                () -> openMemes(player, name, 0,
                        new LinkedHashSet<>(religions.getConfiguredMemes(religion.getMemes()))));
        if (religion.getGovernanceMode() == WDEreligion.GovernanceMode.SYNODAL) {
            context.button(menu, 40, Material.WRITABLE_BOOK, context.text("church_list.title", churchManager().getChurches(name).stream()
                            .filter(WDEChurch::isActive).count()),
                    List.of(context.text("churches.hint")), () -> context.executeCommand(player, "ideology", "church", "list", name));
        } else {
            context.button(menu, 40, Material.GOLD_BLOCK, context.text("treasury.title", name),
                    List.of(context.text("treasury.balance", plugin.getEconomyBridge().format(religion.getTreasuryBalance())),
                            context.text("treasury.sink")), () -> openIdeologyTreasury(player, name));
        }
        if (!name.equalsIgnoreCase(context.resident(player).getReligionName())) {
            context.button(menu, 31, Material.LIME_DYE, context.text("join"), List.of(context.text("conversion_cost", conversionCost(player, name))),
                    () -> {
                        String quote = conversionCost(player, name);
                        context.confirm(player, name, List.of(context.text("conversion_cost", quote)), () -> openReligionDetail(player, name), () -> {
                            if (!quote.equals(conversionCost(player, name))) {
                                player.sendMessage(context.text("stale"));
                            } else {
                                String before = context.resident(player).getReligionName();
                                executeReligion(player, "setplayer", name);
                                if (!Objects.equals(before, context.resident(player).getReligionName())) context.success(player);
                            }
                            openReligionDetail(player, name);
                        });
                    });
        } else {
            context.button(menu, 31, Material.GRAY_DYE, context.text("selected"), List.of(), null);
        }
        context.back(menu, () -> openIdeology(player));
        player.openInventory(menu.inventory);
    }

    void openIdeologyTreasury(Player player, String name) {
        WDEreligion religion = religions.getReligion(name);
        if (religion == null || !plugin.religionEnabled) return;
        if (religion.getGovernanceMode() == WDEreligion.GovernanceMode.SYNODAL) {
            player.sendMessage(context.text("treasury.synodal"));
            return;
        }
        MenuView menu = context.menu(player, context.text("treasury.title", name));
        boolean enabled = plugin.getIdeologyTreasuryManager().treasuryEnabled();
        context.button(menu, 13, Material.GOLD_BLOCK, context.text("treasury.balance",
                        plugin.getEconomyBridge().format(religion.getTreasuryBalance())),
                List.of(context.text("treasury.sink"), context.text("treasury.daily"),
                        context.text("treasury.policy", context.managementValue(religion.getTitheType().name()),
                                plugin.getEconomyBridge().format(religion.getTitheAmount())),
                        context.text(enabled && plugin.getIdeologyConfig().getBoolean("economy.treasury.titheEnabled", true)
                                ? "treasury.tax_active" : "treasury.tax_paused")), null);
        context.button(menu, 20, enabled ? Material.GOLD_INGOT : Material.BARRIER, context.text("treasury.donate"),
                List.of(context.text(enabled ? "treasury.sink" : "treasury.unavailable")),
                enabled ? () -> inputDonation(player, name) : null);
        if (isLeader(player, religion)) {
            context.button(menu, 24, Material.PAPER, context.text("treasury.fixed"), List.of(context.text("treasury.zero")),
                    () -> inputTithe(player, name, WDEreligion.TitheType.FIXED));
        }
        context.back(menu, () -> openReligionDetail(player, name));
        player.openInventory(menu.inventory);
    }

    private void inputDonation(Player player, String name) {
        Runnable refresh = () -> openIdeologyTreasury(player, name);
        context.managementInput(player, refresh, value -> {
            BigDecimal amount;
            try { amount = new BigDecimal(value); } catch (NumberFormatException ex) { return false; }
            if (!IdeologyTreasuryManager.validDonationAmount(amount)) return false;
            String currency = plugin.getDefaultEconomyCurrency();
            context.confirm(player, context.text("treasury.donation_confirm", plugin.getEconomyBridge().format(amount)),
                    List.of(context.text("treasury.sink")), refresh, () -> {
                        if (!currency.equals(plugin.getDefaultEconomyCurrency())) player.sendMessage(context.text("stale"));
                        else executeReligion(player, "donate", name, amount.toPlainString());
                        refresh.run();
                    });
            return true;
        }, "treasury.input_donation", "treasury.invalid_donation");
    }

    private void inputTithe(Player player, String name, WDEreligion.TitheType type) {
        Runnable refresh = () -> openIdeologyTreasury(player, name);
        if (!canEdit(player, religions.getReligion(name))) { refresh.run(); return; }
        context.managementInput(player, refresh, value -> {
            BigDecimal amount;
            try {
                amount = new BigDecimal(value);
                // 确认前只进行校验，不修改当前生效的策略。
                WDEreligion.validateTithePolicy(type, amount);
            } catch (IllegalArgumentException ex) { return false; }
            context.confirm(player, context.text("treasury.policy", context.managementValue(type.name()),
                            plugin.getEconomyBridge().format(amount)),
                    List.of(context.text("treasury.daily"), context.text("treasury.zero")), refresh, () -> {
                        if (canEdit(player, religions.getReligion(name))) {
                            executeReligion(player, "settithe", name, type.name(), amount.toPlainString());
                        }
                        refresh.run();
                    });
            return true;
        }, "treasury.input_fixed", "treasury.invalid_tithe");
    }

    private String conversionCost(Player player, String targetIdeology) {
        return context.resident(player).isReligionChosen()
                ? plugin.getEconomyBridge().format(
                        religionCommand.getPlayerConversionCharge(player, targetIdeology)) : context.text("free");
    }

    private boolean isLeader(Player player, WDEreligion religion) {
        if (religion == null) return false;
        if (religion.getGovernanceMode() == WDEreligion.GovernanceMode.SYNODAL) {
            WDEChurch church = churchManager().getActiveChurchForResident(context.resident(player), religion);
            return church != null && player.getUniqueId().equals(church.getHeadUuid());
        }
        return player.getUniqueId().equals(religion.getPontiffUuid());
    }

    private boolean canEdit(Player player, WDEreligion religion) {
        if (religion != null && religion.getGovernanceMode() == WDEreligion.GovernanceMode.SYNODAL) {
            player.sendMessage(context.text("council.use_command"));
            return false;
        }
        if (!plugin.religionEnabled || !isLeader(player, religion)) {
            player.sendMessage(context.text("no_permission"));
            return false;
        }
        return true;
    }

    private com.thatguycy.worlddynamicsengine.manager.ideology.governance.IdeologyChurchManager churchManager() {
        return plugin.getIdeologyChurchManager();
    }

    private void openDoctrines(Player player, String name, int page) {
        WDEreligion religion = religions.getReligion(name);
        if (religion == null || !plugin.religionEnabled) return;
        List<IdeologyDoctrineDefinition> entries = new ArrayList<>(religions.getRegisteredDoctrines());
        MenuView menu = context.menu(player, context.text("doctrines", name));
        int start = context.paginate(menu, entries.size(), page, p -> openDoctrines(player, name, p));
        for (int i = start; i < Math.min(start + 45, entries.size()); i++) {
            IdeologyDoctrineDefinition definition = entries.get(i);
            String attitude = religion.getDoctrineAttitude(definition.getId());
            if (attitude == null) attitude = religions.resolveDoctrineDefaultAttitude(religion, definition);
            List<String> lore = new ArrayList<>(List.of(definition.getLore(), context.text("doctrine_current",
                    religions.getDoctrineAttitudeDisplayName(definition.getId(), attitude)), context.text("preview")));
            String doctrineCooldown = religions.describeDoctrineModificationCooldown(plugin.userLang, religion, definition.getId());
            if (!doctrineCooldown.isBlank()) lore.add(context.text("modification_cooldown", doctrineCooldown));
            context.button(menu, i - start, ideologyIcon(player, "doctrines", definition.getId(), Material.PAPER), religions.getDoctrineDisplayName(definition.getId()),
                    lore,
                    () -> openAttitudes(player, name, definition.getId(), 0, page));
        }
        context.back(menu, () -> openReligionDetail(player, name));
        player.openInventory(menu.inventory);
    }

    private void openAttitudes(Player player, String name, String doctrineId, int page, int parentPage) {
        WDEreligion religion = religions.getReligion(name);
        IdeologyDoctrineDefinition doctrine = religions.getDoctrine(doctrineId);
        if (religion == null || doctrine == null || !plugin.religionEnabled) return;
        List<IdeologyDoctrineAttitudeDefinition> entries = new ArrayList<>(doctrine.getAttitudes().values());
        MenuView menu = context.menu(player, context.text("attitudes", religions.getDoctrineDisplayName(doctrineId)));
        int start = context.paginate(menu, entries.size(), page, p -> openAttitudes(player, name, doctrineId, p, parentPage));
        for (int i = start; i < Math.min(start + 45, entries.size()); i++) {
            IdeologyDoctrineAttitudeDefinition attitude = entries.get(i);
            boolean allowed = religions.canUseDoctrineAttitude(religion, doctrineId, attitude.getId());
            List<String> lore = new ArrayList<>(List.of(attitude.getLore(), context.text("readonly")));
            if (ARMOR_DOCTRINE_ID.equals(doctrineId)) {
                if (attitude.getId().endsWith("/unrestricted")) {
                    lore.add(context.text("doctrine_mood_preview_none"));
                } else {
                    int weight = attitude.getMoodWeight();
                    int compliant = (int) Math.min(100L, (long) weight
                            * religions.getDoctrineMoodChangePerWeight(doctrineId, attitude.getId(), true, null));
                    int violation = (int) Math.min(100L, (long) weight
                            * religions.getDoctrineMoodChangePerWeight(doctrineId, attitude.getId(), false, null));
                    lore.add(context.text("doctrine_mood_preview_permanent",
                            formatMoodDelta(compliant), formatMoodDelta(-violation)));
                }
            }
            if (!allowed) lore.add(context.text("blocked"));
            if (attitude.getId().equals(religion.getDoctrineAttitude(doctrineId))) lore.add(context.text("selected"));
            String doctrineCooldown = religions.describeDoctrineModificationCooldown(plugin.userLang, religion, doctrineId);
            if (!doctrineCooldown.isBlank()) lore.add(context.text("modification_cooldown", doctrineCooldown));
            context.button(menu, i - start, allowed ? ideologyIcon(player, "doctrines", doctrineId, Material.PAPER) : new ItemStack(Material.BARRIER),
                    religions.getDoctrineAttitudeDisplayName(doctrineId, attitude.getId()), lore, () -> {
                if (!canEdit(player, religions.getReligion(name))) return;
                if (!allowed) {
                    player.sendMessage(context.text("blocked"));
                    return;
                }
                if (religions.isDoctrineModificationBlocked(religions.getReligion(name), doctrineId)) {
                    player.sendMessage(context.text("modification_cooldown", religions.describeDoctrineModificationCooldown(plugin.userLang, religions.getReligion(name), doctrineId)));
                    return;
                }
                context.confirm(player,
                        religions.getDoctrineDisplayName(doctrineId) + " / "
                                + religions.getDoctrineAttitudeDisplayName(doctrineId, attitude.getId()),
                        List.of(attitude.getLore()),
                        () -> openAttitudes(player, name, doctrineId, page, parentPage), () -> {
                            WDEreligion latest = religions.getReligion(name);
                            if (canEdit(player, latest)) {
                                if (religions.getDoctrine(doctrineId) != doctrine
                                        || !religions.canUseDoctrineAttitude(latest, doctrineId, attitude.getId())) {
                                    player.sendMessage(context.text("stale"));
                                } else if (religions.isDoctrineModificationBlocked(latest, doctrineId)) {
                                    player.sendMessage(context.text("modification_cooldown",
                                            religions.describeDoctrineModificationCooldown(plugin.userLang, latest, doctrineId)));
                                } else if (actions.setDoctrine(player, name, doctrine, attitude.getId())) {
                                    player.sendMessage(context.text("doctrine_saved"));
                                    context.success(player);
                                }
                            }
                            openAttitudes(player, name, doctrineId, page, parentPage);
                        });
            });
        }
        context.back(menu, () -> openDoctrines(player, name, parentPage));
        player.openInventory(menu.inventory);
    }

    private void openMemes(Player player, String name, int page, LinkedHashSet<String> selected) {
        WDEreligion religion = religions.getReligion(name);
        if (religion == null || !plugin.religionEnabled) return;
        boolean editable = isLeader(player, religion);
        List<IdeologyMemeDefinition> entries = new ArrayList<>(religions.getRegisteredMemes());
        MenuView menu = context.menu(player, context.text("memes", name));
        int start = context.paginate(menu, entries.size(), page, p -> openMemes(player, name, p, selected));
        for (int i = start; i < Math.min(start + 45, entries.size()); i++) {
            IdeologyMemeDefinition meme = entries.get(i);
            boolean checked = selected.contains(meme.getId());
            context.button(menu, i - start, ideologyIcon(player, "memes", meme.getId(), Material.AMETHYST_SHARD),
                    religions.getMemeDisplayName(meme.getId()),
                    List.of(meme.getDescription(), editable ? context.text(checked ? "meme_selected" : "meme_unselected") : context.text("readonly")),
                    () -> {
                        if (!canEdit(player, religions.getReligion(name))) return;
                        if (checked) selected.remove(meme.getId());
                        else if (selected.size() >= 4) player.sendMessage(context.text("meme_limit"));
                        else if (religions.findExclusiveMemeConflict(meme.getId(), selected) != null) player.sendMessage(context.text("meme_conflict"));
                        else selected.add(meme.getId());
                        openMemes(player, name, page, selected);
                    });
        }
        if (editable) {
            List<String> saveLore = new ArrayList<>(List.of(context.text("meme_warning")));
            String memeCooldown = religions.describeMemeModificationCooldown(plugin.userLang, religion);
            if (!memeCooldown.isBlank()) saveLore.add(context.text("modification_cooldown", memeCooldown));
            context.button(menu, 47, Material.LIME_DYE, context.text("save_memes", selected.size()), saveLore, () -> {
            if (selected.isEmpty() || selected.size() > 4) {
                player.sendMessage(context.text("meme_limit"));
                return;
            }
            if (religions.isMemeModificationBlocked(religion)) {
                player.sendMessage(context.text("modification_cooldown", religions.describeMemeModificationCooldown(plugin.userLang, religion)));
                return;
            }
            List<String> summary = new ArrayList<>(selected.stream().map(religions::getMemeDisplayName).toList());
            summary.add(context.text("meme_warning"));
            context.confirm(player, context.text("memes", name), summary, () -> openMemes(player, name, page, selected), () -> {
                WDEreligion latest = religions.getReligion(name);
                if (canEdit(player, latest)) {
                    if (religions.isMemeModificationBlocked(latest)) {
                        player.sendMessage(context.text("modification_cooldown", religions.describeMemeModificationCooldown(plugin.userLang, latest)));
                    } else {
                        List<String> args = new ArrayList<>(List.of("setmemes", name));
                        args.addAll(selected);
                        executeReligion(player, args.toArray(String[]::new));
                        if (new HashSet<>(religions.getReligion(name).getMemes()).equals(selected)) context.success(player);
                    }
                }
                openReligionDetail(player, name);
            });
            });
        }
        context.back(menu, () -> openReligionDetail(player, name));
        player.openInventory(menu.inventory);
    }

    private void beginNameInput(Player player) {
        if (!plugin.religionEnabled) return;
        if (religions.isReligionLeader(player.getUniqueId())) {
            player.sendMessage(context.text("creation_leader_blocked"));
            openIdeology(player);
            return;
        }
        context.clearManagementInput(player);
        long deadline = System.currentTimeMillis() + 60_000L;
        nameInputs.put(player.getUniqueId(), deadline);
        player.closeInventory();
        player.sendMessage(context.text("input"));
        player.sendMessage(context.text("input_rules"));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (nameInputs.remove(player.getUniqueId(), deadline) && player.isOnline()) {
                player.sendMessage(context.text("input_expired"));
                openIdeology(player);
            }
        }, 1200L);
    }

    private void executeReligion(Player player, String... args) {
        String[] full = new String[args.length + 1];
        full[0] = "ideology";
        System.arraycopy(args, 0, full, 1, args.length);
        context.executeCommand(player, full);
    }

    void onChat(AsyncPlayerChatEvent event) {
        Long deadline = nameInputs.remove(event.getPlayer().getUniqueId());
        if (deadline == null) return;
        event.setCancelled(true);
        String name = event.getMessage().trim();
        Bukkit.getScheduler().runTask(plugin, () -> {
            Player player = event.getPlayer();
            if (!player.isOnline() || !plugin.religionEnabled || !player.hasPermission("wde.player")) return;
            if (System.currentTimeMillis() > deadline) {
                player.sendMessage(context.text("input_expired"));
                openIdeology(player);
                return;
            }
            if (name.equalsIgnoreCase("cancel")) {
                player.sendMessage(context.text("input_cancelled"));
                openIdeology(player);
                return;
            }
            if (religions.isReligionLeader(player.getUniqueId())) {
                player.sendMessage(context.text("creation_leader_blocked"));
                openIdeology(player);
                return;
            }
            if (!name.matches("[\\p{L}\\p{N}_-]{2,24}")) {
                player.sendMessage(context.text("input_rules"));
                beginNameInput(player);
                return;
            }
            String quote = plugin.getEconomyBridge().format(plugin.getReligionCreationCostCharge());
            context.confirm(player, name, List.of(context.text("creation_cost", quote)), () -> openIdeology(player), () -> {
                if (!quote.equals(plugin.getEconomyBridge().format(plugin.getReligionCreationCostCharge()))) {
                    player.sendMessage(context.text("stale"));
                } else {
                    boolean existed = religions.religionExists(name);
                    executeReligion(player, "create", name);
                    if (!existed && religions.religionExists(name)) {
                        context.success(player);
                        openReligionDetail(player, name);
                        return;
                    }
                }
                openIdeology(player);
            });
        });
    }
}
