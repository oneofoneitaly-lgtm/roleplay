package it.adryh.scirocca.api.interaction;

import java.util.Objects;
import java.util.function.Consumer;
import net.kyori.adventure.text.Component;

/** Un pulsante olografico. {@code onClick} gira sul thread principale. */
public record MenuAction(Component label, Consumer<MenuContext> onClick) {

    public MenuAction {
        Objects.requireNonNull(label, "label");
        Objects.requireNonNull(onClick, "onClick");
    }
}
