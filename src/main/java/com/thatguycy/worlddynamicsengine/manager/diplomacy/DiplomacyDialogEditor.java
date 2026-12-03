package com.thatguycy.worlddynamicsengine.manager.diplomacy;

import com.thatguycy.worlddynamicsengine.WorldDynamicsEngine;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.input.TextDialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/** 显示可保存草稿的外交文本编辑 Dialog。 */
public final class DiplomacyDialogEditor {
    private DiplomacyDialogEditor() {}

    public static void open(WorldDynamicsEngine plugin, Player player, String title, String hint,
                            String bodyLabel, String initialBody, int maxLength, int maxLines,
                            String saveLabel, String submitLabel, String cancelLabel,
                            List<DialogInput> additionalInputs,
                            BiConsumer<Player, DialogResponseView> save,
                            BiConsumer<Player, DialogResponseView> submit) {
        List<DialogInput> inputs = new ArrayList<>(additionalInputs);
        inputs.add(DialogInput.text("draft_body", Component.text(bodyLabel))
                .width(BookPageText.BOOK_PAGE_TEXT_WIDTH_PIXELS)
                .initial(initialBody == null ? "" : initialBody)
                .maxLength(maxLength)
                .multiline(TextDialogInput.MultilineOptions.create(maxLines, 240))
                .build());
        DialogBase base = DialogBase.builder(Component.text(title))
                .body(List.of(DialogBody.plainMessage(Component.text(hint), 420)))
                .inputs(inputs)
                .canCloseWithEscape(true)
                .afterAction(DialogBase.DialogAfterAction.CLOSE)
                .build();
        ActionButton saveButton = action(plugin, player, saveLabel, save);
        ActionButton submitButton = action(plugin, player, submitLabel, submit);
        ActionButton cancelButton = action(plugin, player, cancelLabel, (viewer, response) -> { });
        DialogType type = DialogType.multiAction(List.of(saveButton, submitButton))
                .columns(2)
                .exitAction(cancelButton)
                .build();
        player.showDialog(Dialog.create(builder -> builder.empty().base(base).type(type)));
    }

    private static ActionButton action(WorldDynamicsEngine plugin, Player player, String label,
                                       BiConsumer<Player, DialogResponseView> callback) {
        return ActionButton.builder(Component.text(label))
                .width(200)
                .action(DialogAction.customClick((response, audience) -> {
                    if (!(audience instanceof Player viewer)
                            || !viewer.getUniqueId().equals(player.getUniqueId())) return;
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (viewer.isOnline() && plugin.isEnabled()) callback.accept(viewer, response);
                    });
                }, ClickCallback.Options.builder()
                        .uses(1)
                        .lifetime(Duration.ofMinutes(10))
                        .build()))
                .build();
    }
}
