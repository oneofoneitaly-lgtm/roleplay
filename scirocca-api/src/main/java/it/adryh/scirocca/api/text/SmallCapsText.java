package it.adryh.scirocca.api.text;

import java.util.List;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;

/** Applica il maiuscoletto a un testo già composto, senza perdere colori e pulsanti. */
public final class SmallCapsText {

    private static final Key DEFAULT_FONT = Key.key("minecraft", "default");
    /** Font che si disegna come quello normale di Minecraft (font/normal.json nella resource pack) ma il maiuscoletto non lo tocca. */
    private static final Key PLAIN_FONT = Key.key("scirocca", "normal");

    private SmallCapsText() {
    }

    /** Un testo che resta col font normale di Minecraft, senza maiuscoletto (per esempio il nome del personaggio). */
    public static Component plain(Component component) {
        return component.font(PLAIN_FONT);
    }

    /** Da chiamare dopo {@link #of}: le parti segnate con {@link #plain} tornano al font normale di Minecraft. */
    public static Component resolve(Component component) {
        Component result = component;
        if (PLAIN_FONT.equals(component.style().font())) {
            result = result.font(DEFAULT_FONT);
        }
        List<Component> children = result.children();
        if (children.isEmpty()) {
            return result;
        }
        return result.children(children.stream().map(SmallCapsText::resolve).toList());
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
