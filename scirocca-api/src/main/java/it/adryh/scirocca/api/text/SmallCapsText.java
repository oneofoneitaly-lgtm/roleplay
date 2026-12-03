package it.adryh.scirocca.api.text;

import java.util.List;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;

/** Applica il maiuscoletto a un testo già composto, senza perdere colori e pulsanti. */
public final class SmallCapsText {

    private static final Key DEFAULT_FONT = Key.key("minecraft", "default");

    private SmallCapsText() {
    }

    /** Le parti con un font proprio (icone, menu) non vengono toccate. */
    public static Component of(Component component) {
        Key font = component.style().font();
        if (font != null && !font.equals(DEFAULT_FONT)) {
            return component;
        }
        Component result = component;
        if (component instanceof TextComponent text) {
            result = text.content(SmallCaps.of(text.content()));
        }
        List<Component> children = result.children();
        if (children.isEmpty()) {
            return result;
        }
        return result.children(children.stream().map(SmallCapsText::of).toList());
    }
}
