package it.adryh.scirocca.core.gui;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.entity.Player;

/** Finestre native di Minecraft per scrivere testi e importi. */
public final class Dialogs {

    private static final int WIDTH = 240;
    private static final int BUTTON_WIDTH = 150;

    /** Un campo di testo. */
    public record Field(String key, Component label, int maxLength, String initial) {
    }

    private Dialogs() {
    }

    /**
     * Mostra la finestra; {@code then} riceve i testi nell'ordine dei campi, sul thread
     * principale, solo se il giocatore preme il pulsante di conferma.
     */
    public static void ask(Player player, Executor mainThread, Component title, Component body,
                           List<Field> fields, Component confirm, Component cancel,
                           BiConsumer<Player, List<String>> then) {
        DialogAction submit = DialogAction.customClick((view, audience) -> {
            if (audience instanceof Player clicker) {
                List<String> values = fields.stream()
                        .map(field -> Objects.requireNonNullElse(view.getText(field.key()), "").trim())
                        .toList();
                mainThread.execute(() -> then.accept(clicker, values));
            }
        }, ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(5)).build());

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(title)
                        .body(List.of(DialogBody.plainMessage(body, WIDTH)))
                        .inputs(fields.stream()
                                .map(field -> DialogInput.text(field.key(), field.label())
                                        .width(WIDTH)
                                        .maxLength(field.maxLength())
                                        .initial(field.initial())
                                        .build())
                                .toList())
                        .build())
                .type(DialogType.confirmation(
                        ActionButton.create(confirm, null, BUTTON_WIDTH, submit),
                        ActionButton.create(cancel, null, BUTTON_WIDTH, null))));
        player.showDialog(dialog);
    }
}
