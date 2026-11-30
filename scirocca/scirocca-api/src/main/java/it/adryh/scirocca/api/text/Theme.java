package it.adryh.scirocca.api.text;

import java.util.Map;
import java.util.Optional;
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
    private static final Map<String, String> ICONS = Map.ofEntries(
            Map.entry("logo", "\uE001"),
            Map.entry("bank", "\uE002"),
            Map.entry("person", "\uE003"),
            Map.entry("market", "\uE004"),
            Map.entry("police", "\uE005"),
            Map.entry("medic", "\uE006"),
            Map.entry("gang", "\uE007"),
            Map.entry("job", "\uE008"),
            Map.entry("ruolo_cittadino", "\uE010"),
            Map.entry("ruolo_polizia", "\uE011"),
            Map.entry("ruolo_medico", "\uE012"),
            Map.entry("ruolo_bancario", "\uE013"),
            Map.entry("ruolo_meccanico", "\uE014"),
            Map.entry("ruolo_tassista", "\uE015"),
            Map.entry("ruolo_giornalista", "\uE016"),
            Map.entry("ruolo_sindaco", "\uE017"));

    private final TagResolver resolver;
    private final boolean iconsEnabled;

    public Theme(boolean iconsEnabled) {
        this.iconsEnabled = iconsEnabled;
        this.resolver = TagResolver.builder()
                .resolver(TagResolver.resolver("accent", Tag.styling(CORAL)))
                .resolver(TagResolver.resolver("warm", Tag.styling(AMBER)))
                .resolver(TagResolver.resolver("ok", Tag.styling(SEA)))
                .resolver(TagResolver.resolver("text", Tag.styling(SAND)))
                .resolver(TagResolver.resolver("muted", Tag.styling(CONCRETE)))
                .resolver(TagResolver.resolver("err", Tag.styling(ALERT)))
                .resolver(TagResolver.resolver("icon", (arguments, context) -> {
                    String name = arguments.popOr("Nome icona mancante").value();
                    return Tag.selfClosingInserting(icon(name).orElse(Component.empty()));
                }))
                .build();
    }

    /**
     * L'icona seguita da uno spazio. Vuoto se il nome è sconosciuto o le icone sono spente:
     * senza resource pack il carattere apparirebbe come un quadrato.
     */
    public Optional<Component> icon(String name) {
        String glyph = ICONS.get(name);
        if (!iconsEnabled || glyph == null) {
            return Optional.empty();
        }
        return Optional.of(Component.text(glyph + " ")
                .font(ICON_FONT)
                .color(TextColor.color(0xFFFFFF)));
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
