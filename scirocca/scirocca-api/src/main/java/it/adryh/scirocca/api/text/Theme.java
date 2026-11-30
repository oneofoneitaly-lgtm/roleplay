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
    private static final Key GUI_FONT = Key.key("scirocca", "gui");
    private static final Key SMALL_FONT = Key.key("scirocca", "small");

    /** Spazi negativi di gui.json: portano il cursore sull'angolo del menu e poi sul titolo. */
    private static final String TO_CORNER = "\uF801";
    private static final String TO_TITLE = "\uF802";

    /** Sfondi dei menu definiti in resource-pack/assets/scirocca/font/gui.json. */
    private static final Map<String, String> MENUS = Map.ofEntries(
            Map.entry("principale", "\uE101"),
            Map.entry("principale_capo", "\uE102"),
            Map.entry("fonda", "\uE103"),
            Map.entry("fonda_invito", "\uE104"),
            Map.entry("elenco", "\uE105"),
            Map.entry("membro", "\uE106"),
            Map.entry("cassa", "\uE107"),
            Map.entry("conferma", "\uE108"),
            Map.entry("kit", "\uE109"));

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
            Map.entry("ruolo_lspd", "\uE011"),
            Map.entry("ruolo_sceriffo", "\uE012"),
            Map.entry("ruolo_fbi", "\uE013"),
            Map.entry("ruolo_medico", "\uE014"),
            Map.entry("ruolo_pompiere", "\uE015"),
            Map.entry("ruolo_bancario", "\uE016"),
            Map.entry("ruolo_avvocato", "\uE017"),
            Map.entry("ruolo_giudice", "\uE018"),
            Map.entry("ruolo_meccanico", "\uE019"),
            Map.entry("ruolo_tassista", "\uE01A"),
            Map.entry("ruolo_corriere", "\uE01B"),
            Map.entry("ruolo_camionista", "\uE01C"),
            Map.entry("ruolo_netturbino", "\uE01D"),
            Map.entry("ruolo_contadino", "\uE01E"),
            Map.entry("ruolo_pescatore", "\uE01F"),
            Map.entry("ruolo_minatore", "\uE020"),
            Map.entry("ruolo_boscaiolo", "\uE021"),
            Map.entry("ruolo_cuoco", "\uE022"),
            Map.entry("ruolo_barista", "\uE023"),
            Map.entry("ruolo_giornalista", "\uE024"),
            Map.entry("ruolo_sindaco", "\uE025"));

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

    /** Vero se i giocatori ricevono la resource pack: senza, niente glifi o modelli propri. */
    public boolean iconsEnabled() {
        return iconsEnabled;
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

    /** L'icona senza spazi attorno; vuoto alle stesse condizioni di {@link #icon}. */
    public Optional<Component> glyph(String name) {
        String glyph = ICONS.get(name);
        if (!iconsEnabled || glyph == null) {
            return Optional.empty();
        }
        return Optional.of(Component.text(glyph)
                .font(ICON_FONT)
                .color(TextColor.color(0xFFFFFF)));
    }

    /** Testo in maiuscoletto piccolo; senza resource pack resta testo normale. */
    public Component small(Component text) {
        return iconsEnabled ? text.font(SMALL_FONT) : text;
    }

    /**
     * Titolo di un menu da sei righe: davanti al testo mette lo sfondo disegnato.
     * Senza resource pack resta il solo testo.
     */
    public Component menuTitle(String background, Component title) {
        String glyph = MENUS.get(background);
        if (!iconsEnabled || glyph == null) {
            return title;
        }
        return Component.empty()
                .append(Component.text(TO_CORNER + glyph + TO_TITLE)
                        .font(GUI_FONT)
                        .color(TextColor.color(0xFFFFFF)))
                .append(title);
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
