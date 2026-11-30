package it.adryh.scirocca.api.text;

import java.util.Map;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.Tag;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;

/**
 * Identità visiva di Scirocca. Nei testi si usano i ruoli ({@code <accent>}, {@code <muted>}),
 * non i colori HEX: la palette si cambia in un punto solo.
 */
public final class Theme {

    public static final TextColor CORAL = TextColor.color(0xFF6B4A);
    public static final TextColor AMBER = TextColor.color(0xFFB547);
    public static final TextColor SEA = TextColor.color(0x2EE6C5);
    public static final TextColor SAND = TextColor.color(0xF2E3C6);
    public static final TextColor CONCRETE = TextColor.color(0x8A93A6);
    public static final TextColor ALERT = TextColor.color(0xFF3B5C);

    private static final Key ICON_FONT = Key.key("scirocca", "icons");

    /** Caratteri dell'area privata Unicode definiti in resource-pack/assets/scirocca/font/icons.json. */
    private static final Map<String, String> ICONS = Map.of(
            "logo", "",
            "bank", "",
            "person", "",
            "market", "");

    private final TagResolver resolver;

    public Theme(boolean iconsEnabled) {
        this.resolver = TagResolver.builder()
                .resolver(TagResolver.resolver("accent", Tag.styling(CORAL)))
                .resolver(TagResolver.resolver("warm", Tag.styling(AMBER)))
                .resolver(TagResolver.resolver("ok", Tag.styling(SEA)))
                .resolver(TagResolver.resolver("text", Tag.styling(SAND)))
                .resolver(TagResolver.resolver("muted", Tag.styling(CONCRETE)))
                .resolver(TagResolver.resolver("err", Tag.styling(ALERT)))
                .resolver(TagResolver.resolver("icon", (arguments, context) -> {
                    String name = arguments.popOr("Nome icona mancante").value();
                    String glyph = ICONS.get(name);
                    if (!iconsEnabled || glyph == null) {
                        // Senza resource pack il carattere apparirebbe come un quadrato vuoto.
                        return Tag.selfClosingInserting(Component.empty());
                    }
                    return Tag.selfClosingInserting(Component.text(glyph + " ")
                            .font(ICON_FONT)
                            .color(TextColor.color(0xFFFFFF)));
                }))
                .build();
    }

    /**
     * Converte un template MiniMessage. I valori scritti dai giocatori vanno passati con
     * {@code Placeholder.unparsed}, mai concatenati al template.
     */
    public Component render(String template, TagResolver... placeholders) {
        return MiniMessage.miniMessage().deserialize(
                template, TagResolver.resolver(resolver, TagResolver.resolver(placeholders)));
    }
}
