package com.thatguycy.worlddynamicsengine.command.diplomacy;

import com.thatguycy.worlddynamicsengine.command.war.WarCommand;
import com.thatguycy.worlddynamicsengine.manager.organization.WarApplication;
import com.palmergames.bukkit.towny.exceptions.NotRegisteredException;
import com.palmergames.bukkit.towny.object.Nation;
import com.palmergames.bukkit.towny.object.Resident;
import com.palmergames.bukkit.towny.object.Town;
import com.palmergames.bukkit.towny.TownyUniverse;
import com.thatguycy.worlddynamicsengine.manager.economy.EconomyBridge;
import com.thatguycy.worlddynamicsengine.manager.governance.NationManager;
import com.thatguycy.worlddynamicsengine.manager.governance.ResidentManager;
import com.thatguycy.worlddynamicsengine.manager.organization.OrgManager;
import com.thatguycy.worlddynamicsengine.manager.diplomacy.BookPageText;
import com.thatguycy.worlddynamicsengine.manager.diplomacy.DiplomacyDialogEditor;
import com.thatguycy.worlddynamicsengine.model.DiplomacyDraft;
import com.thatguycy.worlddynamicsengine.model.WDEnation;
import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.thatguycy.worlddynamicsengine.util.TextColors;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.SingleOptionDialogInput;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.Location;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * 处理国家外交态度、贸易开关及访问传送，并校验战争、制裁和访问费用。
 */
public class DiplomacyCommand implements CommandExecutor {
    private static final String LETTER_STORAGE_CATEGORY = "diplomatic_letters";
    private static final String LETTER_DRAFT_STORAGE_CATEGORY = "diplomatic_letter_drafts";
    private final NationManager nationManager;
    private final ResidentManager residentManager;
    private final EconomyBridge economyBridge;
    private final OrgManager orgManager;
    private final WorldDynamicsEngine plugin;
    private final Map<String, DiplomacyDraft> letterDrafts = new LinkedHashMap<>();
    private boolean letterDraftsLoaded;

    public DiplomacyCommand(NationManager nationManager, ResidentManager residentManager, EconomyBridge economyBridge, OrgManager orgManager) {
        this.nationManager = nationManager;
        this.residentManager = residentManager;
        this.economyBridge = economyBridge;
        this.orgManager = orgManager;
        this.plugin = WorldDynamicsEngine.getInstance();
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sender.sendMessage(TextColors.RED + msg("diplomacy_unknown_command"));
            return true;
        }

        if (!command.getName().equalsIgnoreCase("wde") || !args[0].equalsIgnoreCase("diplomacy")) {
            sender.sendMessage(TextColors.RED + msg("diplomacy_unknown_command"));
            return true;
        }

        if (args.length < 3) {
            sender.sendMessage(TextColors.RED + msg("diplomacy_insufficient_arguments"));
            return true;
        }

        if (!WorldDynamicsEngine.getInstance().govEnabled) {
            sender.sendMessage(TextColors.RED + msg("unknownsub"));
            return true;
        }

        String nationName = args[2];
        switch (args[1].toLowerCase()) {
            case "viewtrading":
                return handleViewTradingRelations(sender, nationName, WorldDynamicsEngine.getInstance());
            case "relations":
                return handleViewDiplomaticRelations(sender, nationName, WorldDynamicsEngine.getInstance());
            case "setrelation":
                if (args.length < 4) {
                    sender.sendMessage(TextColors.RED + msg("diplomacy_usage_setrelation"));
                    return true;
                }
                return handleSetRelation(sender, nationName, args, WorldDynamicsEngine.getInstance());
            case "trading":
                if (args.length < 4) {
                    sender.sendMessage(TextColors.RED + msg("diplomacy_usage_trading"));
                    return true;
                }
                return handleSetTrading(sender, nationName, args, WorldDynamicsEngine.getInstance());
            case "visit":
                return handleVisit(sender, nationName, nationManager, residentManager, economyBridge);
            case "letter":
            case "letters":
            case "readletter":
                return handleLetters(sender, args);
            default:
                sender.sendMessage(TextColors.RED + msg("unknownsub"));
                return true;
        }
    }

    private boolean handleSetRelation(CommandSender sender, String targetNationName, String[] args, JavaPlugin plugin) {
        Nation senderNation = getNationByResident(sender.getName());
        if (senderNation == null) {
            sender.sendMessage(TextColors.RED + msg("diplomacy_must_be_in_nation"));
            return true;
        }

        if (!"unfriendly".equalsIgnoreCase(args[3]) && !hasDiplomaticAuthority(sender)) {
            sender.sendMessage(TextColors.RED + msg("diplomacy_no_authority_relation"));
            return true;
        }

        if (nationManager.getNation(targetNationName) == null) {
            sender.sendMessage(TextColors.RED + msg("nation_not_found_with_name", targetNationName));
            return true;
        }

        String relation = args[3].toLowerCase();
        if (!Arrays.asList("friendly", "neutral", "unfriendly").contains(relation)) {
            sender.sendMessage(TextColors.RED + msg("diplomacy_invalid_relation"));
            return true;
        }

        if ("unfriendly".equals(relation)) {
            if (args.length != 5) {
                sender.sendMessage(TextColors.RED + msg("war_reason_required"));
                return true;
            }
            if (!(sender instanceof Player player) || orgManager == null) {
                sender.sendMessage(TextColors.RED + msg("diplomacy_no_authority_relation"));
                return true;
            }
            var reason = com.thatguycy.worlddynamicsengine.model.war.WarReason.parse(args[4]);
            var declaration = WorldDynamicsEngine.getInstance().getWarApplication().declareNationWar(player, senderNation.getName(),
                    targetNationName, nationManager, WarApplication.Authority.DIPLOMATIC, null, reason, null, null);
            var warResult = declaration.war();
            if (declaration.vote() != null) {
                WarCommand.sendMilitaryWarVoteResult(WorldDynamicsEngine.getInstance(), player,
                        declaration.alliance(), targetNationName, declaration.vote());
            } else if (!warResult.isSuccess()) {
                sender.sendMessage(TextColors.RED + msg(warResult.getFailureMessageKey(), warResult.getFailureMessageArgs()));
            } else {
                sender.sendMessage(TextColors.GREEN + msg("diplomacy_relation_set", relation, targetNationName));
            }
            return true;
        }
        if (!"unfriendly".equalsIgnoreCase(relation)
                && orgManager != null
                && WorldDynamicsEngine.getInstance().getWarManager().hasActiveWarBetween(senderNation.getName(), targetNationName)) {
            sender.sendMessage(TextColors.RED + msg("diplomacy_relation_locked_by_war", targetNationName));
            return true;
        }

        WDEnation senderWdeNation = nationManager.getNation(senderNation.getName());
        if (senderWdeNation != null) {
            senderWdeNation.setDiplomaticRelation(targetNationName, relation);
            sender.sendMessage(TextColors.GREEN + msg("diplomacy_relation_set", relation, targetNationName));
            nationManager.saveNations();
        } else {
            sender.sendMessage(TextColors.RED + msg("diplomacy_own_nation_data_missing"));
        }

        return true;
    }

    private boolean handleLetters(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(msg("common_only_players"));
            return true;
        }
        WorldDynamicsEngine plugin = WorldDynamicsEngine.getInstance();
        Nation own = getNationByResident(player.getName());
        if (own == null || !hasDiplomaticLetterAuthority(player, own)) {
            sender.sendMessage(msg("diplomacy_no_authority_relation"));
            return true;
        }
        var storage = plugin.getDataStorageManager();
        loadLetterDrafts(plugin);
        if (!args[1].equalsIgnoreCase("letter")) {
            var letters = storage.loadStringKeyed(
                    LETTER_STORAGE_CATEGORY, com.thatguycy.worlddynamicsengine.model.DiplomaticLetter.class);
            if (args[1].equalsIgnoreCase("readletter")) {
                if (args.length < 3) {
                    sender.sendMessage(msg("diplomacy_letter_usage"));
                    return true;
                }
                var letter = letters.get(args[2]);
                if (letter == null || !java.util.List.of(letter.value("senderNationUuid"), letter.value("targetNationUuid"))
                        .contains(own.getUUID().toString())) {
                    sender.sendMessage(msg("diplomacy_letter_not_found"));
                    return true;
                }
                int page;
                try { page = args.length > 3 ? Integer.parseInt(args[3]) : 1; }
                catch (NumberFormatException ex) { sender.sendMessage(msg("diplomacy_letter_usage")); return true; }
                List<String> pages = new ArrayList<>();
                pages.add(msg("diplomacy_letter_book_header", letter.value("sender"),
                        letter.value("target"),
                        msg("diplomacy_letter_type_" + letter.value("type")
                                .toLowerCase(java.util.Locale.ROOT))));
                pages.addAll(BookPageText.split(letter.value("body")));
                if (page < 1 || page > pages.size()) { sender.sendMessage(msg("diplomacy_letter_usage")); return true; }
                ItemStack book = new ItemStack(Material.WRITTEN_BOOK);
                BookMeta meta = (BookMeta) book.getItemMeta();
                String id = letter.value("id");
                meta.setTitle(msg("diplomacy_letter_book_title", id.substring(0, Math.min(8, id.length()))));
                meta.setAuthor(letter.value("sender"));
                meta.setPages(pages.subList(page - 1, pages.size()));
                book.setItemMeta(meta);
                player.openBook(book);
            } else {
                if (args.length < 3) {
                    sender.sendMessage(msg("diplomacy_letter_usage"));
                    return true;
                }
                int page;
                try { page = Integer.parseInt(args[2]); }
                catch (NumberFormatException ex) { sender.sendMessage(msg("diplomacy_letter_usage")); return true; }
                var visible = letters.values().stream().filter(letter ->
                        own.getUUID().toString().equals(letter.value("senderNationUuid"))
                                || own.getUUID().toString().equals(letter.value("targetNationUuid")))
                        .sorted(java.util.Comparator.comparingLong((com.thatguycy.worlddynamicsengine.model.DiplomaticLetter letter) ->
                                ((Number) letter.data.get("sentAt")).longValue()).reversed()).toList();
                int pages = Math.max(1, (visible.size() + 7) / 8);
                if (page < 1 || page > pages) { sender.sendMessage(msg("diplomacy_letter_usage")); return true; }
                sender.sendMessage(msg("diplomacy_letter_list", page, pages));
                for (var letter : visible.subList((page - 1) * 8, Math.min(page * 8, visible.size()))) {
                    Component entry = Component.text(msg("diplomacy_letter_entry", letter.value("id"),
                                    letter.value("sender"), letter.value("target"),
                                    msg("diplomacy_letter_type_"
                                            + letter.value("type").toLowerCase(java.util.Locale.ROOT))))
                            .color(NamedTextColor.AQUA)
                            .clickEvent(ClickEvent.runCommand(
                                    "/wde diplomacy readletter " + letter.value("id")));
                    sender.sendMessage(entry);
                }
            }
            return true;
        }

        if (args.length >= 3 && "resume".equalsIgnoreCase(args[2])) {
            return resumeLetterDraft(player, own);
        }
        if (args.length < 3) { sender.sendMessage(msg("diplomacy_letter_usage")); return true; }
        Nation target = nationManager.getTownyNation(args[2]);
        if (target == null || target.getUUID().equals(own.getUUID())) {
            sender.sendMessage(msg("diplomacy_letter_target_invalid"));
            return true;
        }
        String type = args.length > 3 ? parseLetterType(args[3]) : "";
        if (args.length > 3 && type.isEmpty()) {
            sender.sendMessage(msg("diplomacy_letter_usage"));
            return true;
        }
        String legacyBody = args.length > 4
                ? String.join(" ", Arrays.copyOfRange(args, 4, args.length)).trim() : "";
        if (legacyBody.length() > 4000 || invalidDialogText(legacyBody)) {
            sender.sendMessage(msg("diplomacy_letter_usage"));
            return true;
        }
        DiplomacyDraft saved = letterDrafts.get(player.getUniqueId().toString());
        boolean matchingDraft = saved != null
                && saved.value("senderNationUuid").equals(own.getUUID().toString())
                && saved.value("targetNationUuid").equals(target.getUUID().toString());
        if (matchingDraft && !saved.value("submittedLetterId").isBlank()
                && storage.loadStringKeyed(LETTER_STORAGE_CATEGORY,
                        com.thatguycy.worlddynamicsengine.model.DiplomaticLetter.class)
                        .containsKey(saved.value("submittedLetterId"))) {
            clearLetterDraft(player);
            sender.sendMessage(msg("diplomacy_letter_already_sent", saved.value("submittedLetterId")));
            return true;
        }
        String initialType = !type.isBlank() ? type
                : matchingDraft ? saved.value("type") : "NOTICE";
        String initialBody = !legacyBody.isBlank() ? legacyBody
                : matchingDraft ? saved.value("body") : "";
        openLetterEditor(player, own, target, initialType, initialBody);
        return true;
    }

    private boolean resumeLetterDraft(Player player, Nation own) {
        DiplomacyDraft saved = letterDrafts.get(player.getUniqueId().toString());
        if (saved == null || !saved.value("senderNationUuid").equals(own.getUUID().toString())) {
            player.sendMessage(msg("diplomacy_letter_no_saved_draft"));
            return true;
        }
        Nation target = nationManager.getTownyNation(saved.value("target"));
        if (target == null || !target.getUUID().toString().equals(saved.value("targetNationUuid"))) {
            player.sendMessage(msg("diplomacy_letter_target_invalid"));
            return true;
        }
        if (!saved.value("submittedLetterId").isBlank()
                && plugin.getDataStorageManager().loadStringKeyed(
                        LETTER_STORAGE_CATEGORY, com.thatguycy.worlddynamicsengine.model.DiplomaticLetter.class)
                        .containsKey(saved.value("submittedLetterId"))) {
            clearLetterDraft(player);
            player.sendMessage(msg("diplomacy_letter_already_sent", saved.value("submittedLetterId")));
            return true;
        }
        openLetterEditor(player, own, target, saved.value("type"), saved.value("body"));
        return true;
    }

    private void openLetterEditor(Player player, Nation own, Nation target, String initialType,
                                  String initialBody) {
        if (!hasWritableBook(player)) {
            player.sendMessage(msg("diplomacy_letter_need_book"));
            return;
        }
        initialType = parseLetterType(initialType);
        if (initialType.isBlank()) initialType = "NOTICE";
        List<SingleOptionDialogInput.OptionEntry> options = new ArrayList<>();
        for (String type : List.of("INSULT", "NOTICE", "REQUEST")) {
            options.add(SingleOptionDialogInput.OptionEntry.create(type,
                    Component.text(msg("diplomacy_letter_type_" + type.toLowerCase(java.util.Locale.ROOT))),
                    type.equalsIgnoreCase(initialType)));
        }
        DialogInput typeInput = DialogInput.singleOption("letter_type",
                        Component.text(msg("diplomacy_letter_type_label")), options)
                .width(400)
                .build();
        DiplomacyDialogEditor.open(plugin, player,
                msg("diplomacy_letter_editor_title", target.getName()),
                msg("diplomacy_letter_editor_hint", own.getName(), target.getName(),
                        plugin.getConfig().getString("diplomacy.letters.cost.amount", "25.00"),
                        plugin.getConfig().getString("diplomacy.letters.cost.currency", "default")),
                msg("diplomacy_letter_editor_body"), initialBody, 4000, 4000,
                msg("diplomacy_draft_save"), msg("diplomacy_letter_editor_submit"),
                msg("diplomacy_draft_cancel"), List.of(typeInput),
                (viewer, response) -> saveLetterDraft(viewer, own, target,
                        response.getText("letter_type"), response.getText("draft_body"), true),
                (viewer, response) -> {
                    String selectedType = response.getText("letter_type");
                    String body = response.getText("draft_body");
                    if (saveLetterDraft(viewer, own, target, selectedType, body, false)
                            && sendDiplomaticLetter(viewer, own, target, selectedType, body)) {
                        return;
                    }
                    if (hasWritableBook(viewer)) {
                        openLetterEditor(viewer, own, target, selectedType, body);
                    }
                });
    }

    private boolean saveLetterDraft(Player player, Nation own, Nation target, String rawType,
                                    String rawBody, boolean notifySaved) {
        String type = parseLetterType(rawType);
        String body = rawBody == null ? "" : rawBody;
        if (type.isBlank() || invalidDialogText(body) || body.length() > 4000) {
            player.sendMessage(msg("diplomacy_letter_usage"));
            return false;
        }
        String ownerUuid = player.getUniqueId().toString();
        DiplomacyDraft previous = letterDrafts.put(ownerUuid,
                createLetterDraft(player, own, target, type, body, ""));
        try {
            saveLetterDrafts();
            if (notifySaved) player.sendMessage(msg("diplomacy_letter_draft_saved"));
            return true;
        } catch (RuntimeException exception) {
            restoreLetterDraft(ownerUuid, previous);
            plugin.getLogger().severe("Could not save diplomatic letter draft for "
                    + ownerUuid + ": " + exception.getMessage());
            player.sendMessage(msg("diplomacy_letter_storage_failed"));
            return false;
        }
    }

    private boolean sendDiplomaticLetter(Player player, Nation own, Nation target,
                                         String rawType, String rawBody) {
        String type = parseLetterType(rawType);
        String body = rawBody == null ? "" : rawBody.trim();
        if (type.isBlank() || body.isBlank() || body.length() > 4000 || invalidDialogText(body)) {
            player.sendMessage(msg("diplomacy_letter_usage"));
            return false;
        }
        Nation currentTarget = nationManager.getTownyNation(target.getName());
        if (!hasDiplomaticLetterAuthority(player, own)
                || currentTarget == null || !currentTarget.getUUID().equals(target.getUUID())) {
            player.sendMessage(msg("diplomacy_no_authority_relation"));
            return false;
        }
        if (!hasWritableBook(player)) {
            player.sendMessage(msg("diplomacy_letter_need_book"));
            return false;
        }

        java.math.BigDecimal amount;
        String currency = plugin.getConfig().getString("diplomacy.letters.cost.currency", "default");
        try {
            amount = new java.math.BigDecimal(plugin.getConfig().getString("diplomacy.letters.cost.amount", "25.00"));
            if (amount.signum() < 0 || amount.scale() > 8
                    || amount.compareTo(new java.math.BigDecimal("1000000000000")) > 0) throw new NumberFormatException();
        } catch (NumberFormatException ex) {
            player.sendMessage(msg("diplomacy_letter_config_invalid"));
            return false;
        }
        if (economyBridge == null || !economyBridge.hasProvider()) {
            player.sendMessage(msg("diplomacy_economy_provider_missing"));
            return false;
        }
        if (!economyBridge.supportsExactCurrency(currency)) {
            player.sendMessage(msg("diplomacy_letter_config_invalid"));
            return false;
        }
        var cost = new EconomyBridge.Charge(amount, currency);
        if (!economyBridge.has(player, cost) || !economyBridge.withdraw(player, cost).success()) {
            player.sendMessage(msg("diplomacy_letter_insufficient", economyBridge.format(cost)));
            return false;
        }
        Map<String, Object> values = new java.util.LinkedHashMap<>();
        values.put("id", java.util.UUID.randomUUID().toString());
        values.put("senderNationUuid", own.getUUID().toString());
        values.put("targetNationUuid", target.getUUID().toString());
        values.put("sender", own.getName());
        values.put("target", target.getName());
        values.put("author", player.getName());
        values.put("authorUuid", player.getUniqueId().toString());
        values.put("type", type);
        values.put("body", body);
        values.put("sentAt", System.currentTimeMillis());
        String ownerUuid = player.getUniqueId().toString();
        DiplomacyDraft previousDraft = letterDrafts.get(ownerUuid);
        letterDrafts.put(ownerUuid, createLetterDraft(player, own, target, type, body,
                String.valueOf(values.get("id"))));
        try {
            saveLetterDrafts();
        } catch (RuntimeException ex) {
            restoreLetterDraft(ownerUuid, previousDraft);
            if (!economyBridge.deposit(player, amount, currency).success()) {
                plugin.getLogger().severe("Diplomatic letter refund failed for " + player.getUniqueId());
            }
            plugin.getLogger().severe("Could not mark diplomatic letter submission: " + ex.getMessage());
            player.sendMessage(msg("diplomacy_letter_storage_failed"));
            return false;
        }
        try {
            plugin.getDataStorageManager().saveEntity(LETTER_STORAGE_CATEGORY, String.valueOf(values.get("id")),
                    new com.thatguycy.worlddynamicsengine.model.DiplomaticLetter(values));
        } catch (RuntimeException ex) {
            if (!economyBridge.deposit(player, amount, currency).success()) {
                plugin.getLogger().severe("Diplomatic letter refund failed for " + player.getUniqueId());
            }
            restoreLetterDraft(ownerUuid, previousDraft);
            plugin.getLogger().severe("Diplomatic letter storage failed: " + ex.getMessage());
            player.sendMessage(msg("diplomacy_letter_storage_failed"));
            return false;
        }
        consumeWritableBook(player);
        clearLetterDraft(player);
        if (plugin.getNationHistoryManager() != null) {
            try {
                plugin.getNationHistoryManager().record(own.getName(), "DIPLOMATIC_LETTER_" + type, values);
                plugin.getNationHistoryManager().record(target.getName(), "DIPLOMATIC_LETTER_" + type, values);
            } catch (RuntimeException ex) {
                plugin.getLogger().severe("Diplomatic letter history failed, letter=" + values.get("id") + ": " + ex.getMessage());
                player.sendMessage(msg("diplomacy_letter_history_failed"));
            }
        }
        player.sendMessage(msg("diplomacy_letter_sent", target.getName(), economyBridge.format(cost), values.get("id")));
        for (Player receiver : org.bukkit.Bukkit.getOnlinePlayers()) {
            Nation receiverNation = getNationByResident(receiver.getName());
            if (receiverNation != null && receiverNation.getUUID().equals(target.getUUID())) {
                receiver.sendMessage(msg("diplomacy_letter_received", own.getName(),
                        msg("diplomacy_letter_type_" + type.toLowerCase(java.util.Locale.ROOT)), values.get("id")));
            }
        }
        return true;
    }

    private void loadLetterDrafts(WorldDynamicsEngine plugin) {
        if (letterDraftsLoaded) return;
        letterDrafts.putAll(plugin.getDataStorageManager()
                .loadStringKeyed(LETTER_DRAFT_STORAGE_CATEGORY, DiplomacyDraft.class));
        letterDraftsLoaded = true;
    }

    private void saveLetterDrafts() {
        plugin.getDataStorageManager().saveStringKeyed(LETTER_DRAFT_STORAGE_CATEGORY, letterDrafts);
    }

    private void restoreLetterDraft(String ownerUuid, DiplomacyDraft previous) {
        if (previous == null) letterDrafts.remove(ownerUuid);
        else letterDrafts.put(ownerUuid, previous);
        try {
            saveLetterDrafts();
        } catch (RuntimeException exception) {
            plugin.getLogger().severe("Could not restore diplomatic letter draft for "
                    + ownerUuid + ": " + exception.getMessage());
        }
    }

    private void clearLetterDraft(Player player) {
        String ownerUuid = player.getUniqueId().toString();
        DiplomacyDraft previous = letterDrafts.remove(ownerUuid);
        try {
            saveLetterDrafts();
        } catch (RuntimeException exception) {
            if (previous != null) letterDrafts.put(ownerUuid, previous);
            plugin.getLogger().severe("Could not clear diplomatic letter draft for "
                    + ownerUuid + ": " + exception.getMessage());
        }
    }

    private DiplomacyDraft createLetterDraft(Player player, Nation own, Nation target,
                                               String type, String body, String submittedId) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("ownerUuid", player.getUniqueId().toString());
        values.put("senderNationUuid", own.getUUID().toString());
        values.put("targetNationUuid", target.getUUID().toString());
        values.put("sender", own.getName());
        values.put("target", target.getName());
        values.put("author", player.getName());
        values.put("authorUuid", player.getUniqueId().toString());
        values.put("type", type);
        values.put("body", body);
        values.put("submittedLetterId", submittedId);
        return new DiplomacyDraft(values);
    }

    private boolean hasWritableBook(Player player) {
        return player.getInventory().getItemInMainHand().getType() == Material.WRITABLE_BOOK;
    }

    private void consumeWritableBook(Player player) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (!hasWritableBook(player)) return;
        if (hand.getAmount() <= 1) player.getInventory().setItemInMainHand(null);
        else hand.setAmount(hand.getAmount() - 1);
    }

    private String parseLetterType(String value) {
        if (value == null) return "";
        return switch (value.trim().toLowerCase(java.util.Locale.ROOT)) {
            case "insult", "侮辱" -> "INSULT";
            case "notice", "通知" -> "NOTICE";
            case "request", "请求" -> "REQUEST";
            default -> "";
        };
    }

    private boolean invalidDialogText(String value) {
        return value.codePoints().anyMatch(codePoint -> Character.isISOControl(codePoint)
                && codePoint != '\n' && codePoint != '\r' && codePoint != '\t');
    }

    private boolean handleSetTrading(CommandSender sender, String targetNationName, String[] args, JavaPlugin plugin) {
        Nation senderNation = getNationByResident(sender.getName());
        if (senderNation == null) {
            sender.sendMessage(TextColors.RED + msg("diplomacy_must_be_in_nation"));
            return true;
        }

        if (!hasDiplomaticAuthority(sender)) {
            sender.sendMessage(TextColors.RED + msg("diplomacy_no_authority_trading"));
            return true;
        }

        if (nationManager.getNation(targetNationName) == null) {
            sender.sendMessage(TextColors.RED + msg("nation_not_found_with_name", targetNationName));
            return true;
        }

        boolean tradingEnabled = args[3].equalsIgnoreCase("enabled");
        WDEnation senderWdeNation = nationManager.getNation(senderNation.getName());
        if (senderWdeNation != null) {
            senderWdeNation.setTradingStatus(targetNationName, tradingEnabled);
            sender.sendMessage(TextColors.GREEN + msg("diplomacy_trading_set", tradingEnabled ? msg("common_enabled") : msg("common_disabled"), targetNationName));
            nationManager.saveNations();
        } else {
            sender.sendMessage(TextColors.RED + msg("diplomacy_own_nation_data_missing"));
        }

        return true;
    }

    public Nation getNationByResident(String residentName) {
        try {
            Resident resident = TownyUniverse.getInstance().getResident(residentName);
            if (resident != null) {
                if (resident.hasTown()) {
                    Town town = resident.getTown();
                    if (town.hasNation()) {
                        return town.getNation();
                    }
                }
            }
        } catch (NotRegisteredException e) {
            e.printStackTrace();
        }

        return null;
    }

    private boolean hasDiplomaticAuthority(CommandSender sender) {
        if (!(sender instanceof Player)) {
            return false;
        }

        Player player = (Player) sender;
        String senderName = player.getName();

        try {
            Resident resident = TownyUniverse.getInstance().getResident(senderName);
            if (resident != null && resident.hasTown() && resident.getTown().hasNation()) {
                Nation senderNation = resident.getTown().getNation();
                if (nationManager.hasNationExecutiveAuthority(senderNation.getName(), senderName)) {
                    return true;
                }

                WDEnation wdeNation = nationManager.getNation(senderNation.getName());
                if (wdeNation != null) {
                    if (senderName.equalsIgnoreCase(wdeNation.getGovernmentLeader()) ||
                            senderName.equalsIgnoreCase(wdeNation.getArmyCommander())) {
                        return true;
                    }
                }
            }
        } catch (NotRegisteredException e) {
            e.printStackTrace();
        }

        return false;
    }

    private boolean hasDiplomaticLetterAuthority(Player player, Nation nation) {
        Nation currentNation = getNationByResident(player.getName());
        if (currentNation == null || !currentNation.getUUID().equals(nation.getUUID())) return false;
        var registry = WorldDynamicsEngine.getInstance().getGovernmentPositionRegistry();
        return hasDiplomaticAuthority(player)
                || registry != null && registry.hasCapability(
                        nation.getName(), player.getName(),
                        com.thatguycy.worlddynamicsengine.api.government.GovernmentPositionRegistry
                                .CAPABILITY_DIPLOMATIC_LETTER);
    }

    private boolean handleViewTradingRelations(CommandSender sender, String nationName, JavaPlugin plugin) {
        WDEnation nation = nationManager.getNation(nationName);
        if (nation == null) {
            sender.sendMessage(TextColors.RED + msg("nation_not_found_with_name", nationName));
            return true;
        }

        Map<String, Boolean> tradingStatus = nation.getTradingStatus();
        if (tradingStatus == null || tradingStatus.isEmpty()) {
            sender.sendMessage(TextColors.YELLOW + msg("diplomacy_no_trading_relations", nationName));
            return true;
        }

        sender.sendMessage(TextColors.GREEN + msg("diplomacy_trading_relations_header", nationName));
        tradingStatus.forEach((otherNation, status) -> {
            String statusText = status ? msg("common_enabled") : msg("common_disabled");
            sender.sendMessage(TextColors.GOLD + otherNation + ": " + statusText);
        });

        return true;
    }

    private boolean handleViewDiplomaticRelations(CommandSender sender, String nationName, JavaPlugin plugin) {
        WDEnation nation = nationManager.getNation(nationName);
        if (nation == null) {
            sender.sendMessage(TextColors.RED + msg("nation_not_found_with_name", nationName));
            return true;
        }

        Map<String, String> diplomaticRelations = nation.getDiplomaticRelations();
        if (diplomaticRelations == null || diplomaticRelations.isEmpty()) {
            sender.sendMessage(TextColors.YELLOW + msg("diplomacy_no_relations", nationName));
            return true;
        }

        sender.sendMessage(TextColors.GREEN + msg("diplomacy_relations_header", nationName));
        diplomaticRelations.forEach((otherNation, relation) -> {
            sender.sendMessage(TextColors.GOLD + otherNation + ": " + relation);
        });

        return true;
    }

    public VisitResult checkVisit(String diplomatNationName, String destinationNationName, NationManager nationManager) {
        WDEnation diplomatNation = nationManager.getNation(diplomatNationName);
        WDEnation destinationNation = nationManager.getNation(destinationNationName);
        EconomyBridge.Charge zeroCharge = WorldDynamicsEngine.getInstance().getEconomyBridge() != null
                ? WorldDynamicsEngine.getInstance().getEconomyBridge().charge(java.math.BigDecimal.ZERO, WorldDynamicsEngine.getInstance().getDefaultEconomyCurrency())
                : new EconomyBridge.Charge(java.math.BigDecimal.ZERO, WorldDynamicsEngine.getInstance().getDefaultEconomyCurrency());

        if (diplomatNation == null || destinationNation == null) {
            return new VisitResult(false, zeroCharge, "diplomacy_visit_not_permitted");
        }
        if (orgManager != null && WorldDynamicsEngine.getInstance().getWarManager().hasActiveWarBetween(diplomatNationName, destinationNationName)) {
            return new VisitResult(false, zeroCharge, "diplomacy_visit_not_permitted");
        }
        if (orgManager != null && orgManager.isNationTradeSanctionedBy(diplomatNationName, destinationNationName)) {
            return new VisitResult(false, zeroCharge, "diplomacy_visit_blocked_by_trade_sanction");
        }

        String statusToDestination = diplomatNation.getDiplomaticRelations().get(destinationNationName);
        String statusFromDestination = destinationNation.getDiplomaticRelations().get(diplomatNationName);
        boolean hasUnconditionalPassage = nationManager.hasUnconditionalPassage(destinationNationName, diplomatNationName);

        if (!hasUnconditionalPassage && ("unfriendly".equalsIgnoreCase(statusToDestination) || "unfriendly".equalsIgnoreCase(statusFromDestination))) {
            return new VisitResult(false, zeroCharge, "diplomacy_visit_not_permitted");
        }

        EconomyBridge.Charge price = hasUnconditionalPassage
                ? zeroCharge
                : WorldDynamicsEngine.getInstance().getDiplomacyVisitCostNeutralNoneCharge();
        if ("friendly".equalsIgnoreCase(statusToDestination) && "friendly".equalsIgnoreCase(statusFromDestination)) {
            price = WorldDynamicsEngine.getInstance().getDiplomacyVisitCostFriendlyCharge();
        } else if (Boolean.TRUE.equals(diplomatNation.getTradingStatus().get(destinationNationName))
                && Boolean.TRUE.equals(destinationNation.getTradingStatus().get(diplomatNationName))) {
            price = zeroCharge;
        }

        return new VisitResult(true, price, null);
    }

    /**
     * 封装外交访问是否成功、实际费用或失败原因，供调用方展示。
     */
    public static class VisitResult {
        private final boolean allowed;
        private final EconomyBridge.Charge price;
        private final String messageKey;

        public VisitResult(boolean allowed, EconomyBridge.Charge price, String messageKey) {
            this.allowed = allowed;
            this.price = price;
            this.messageKey = messageKey == null || messageKey.isBlank() ? "diplomacy_visit_not_permitted" : messageKey;
        }

        public boolean isAllowed() {
            return allowed;
        }

        public EconomyBridge.Charge getPrice() {
            return price;
        }

        public String getMessageKey() {
            return messageKey;
        }
    }

    public boolean handleVisit(CommandSender sender, String destinationNationName, NationManager nationManager, ResidentManager residentManager, EconomyBridge economyBridge) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(TextColors.RED + msg("common_only_players"));
            return true;
        }

        Player player = (Player) sender;
        if (economyBridge == null) {
            player.sendMessage(TextColors.RED + msg("diplomacy_economy_provider_missing"));
            return true;
        }

        Resident townyResident = TownyUniverse.getInstance().getResident(player.getUniqueId());
        if (townyResident == null) {
            player.sendMessage(TextColors.RED + msg("diplomacy_towny_data_missing"));
            return true;
        }

        Town playerTown;
        Nation playerNation;
        try {
            if (!townyResident.hasTown()) {
                player.sendMessage(TextColors.RED + msg("diplomacy_must_be_in_nation"));
                return true;
            }

            playerTown = townyResident.getTown();
            if (!playerTown.hasNation()) {
                player.sendMessage(TextColors.RED + msg("diplomacy_must_be_in_nation"));
                return true;
            }

            playerNation = playerTown.getNation();
        } catch (NotRegisteredException e) {
            player.sendMessage(TextColors.RED + msg("diplomacy_towny_nation_missing"));
            return true;
        }

        if (playerNation == null) {
            player.sendMessage(TextColors.RED + msg("diplomacy_must_be_in_nation"));
            return true;
        }

        String playerNationName = playerNation.getName();
        WDEnation destinationNation = nationManager.getNation(destinationNationName);
        if (destinationNation == null) {
            player.sendMessage(TextColors.RED + msg("diplomacy_destination_nation_not_found"));
            return true;
        }

        Location capitalSpawnLocation = nationManager.getCapitalSpawnLocation(destinationNation);
        if (capitalSpawnLocation == null) {
            player.sendMessage(TextColors.RED + msg("diplomacy_capital_spawn_missing"));
            return true;
        }

        // 检查访问费用及玩家是否有足够余额
        VisitResult visitResult = checkVisit(playerNationName, destinationNationName, nationManager);
        EconomyBridge.Charge cost = visitResult.getPrice();
        if (!visitResult.isAllowed()) {
            player.sendMessage(TextColors.RED + msg(visitResult.getMessageKey()));
            return true;
        }

        if (!economyBridge.has(player, cost)) {
            player.sendMessage(TextColors.RED + msg("diplomacy_not_enough_money_visit", economyBridge.format(cost)));
            return true;
        }

        if (!economyBridge.withdraw(player, cost).success()) {
            player.sendMessage(TextColors.RED + msg("diplomacy_not_enough_money_visit", economyBridge.format(cost)));
            return true;
        }
        player.sendMessage(TextColors.GREEN + msg("diplomacy_visit_success", destinationNationName, economyBridge.format(cost)));
        player.teleport(capitalSpawnLocation);
        return true;
    }

    private String msg(String key, Object... args) {
        return WorldDynamicsEngine.getInstance().formatLocaleMessage(key, args);
    }
}
