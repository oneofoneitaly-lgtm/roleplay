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
    /** Come sopra per l'incudine (il titolo parte piu' a destra): sfondi dei quattro passi della creazione del personaggio. */
    private static final String TO_ANVIL_CORNER = "\uF803";
    private static final String TO_ANVIL_TITLE = "\uF804";
    private static final String[] IDENTITY_STEPS = {"\uE10E", "\uE10F", "\uE110", "\uE111"};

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
            Map.entry("kit", "\uE109"),
            Map.entry("guida", "\uE10A"),
            Map.entry("guida_dettaglio", "\uE10B"),
            Map.entry("negozio", "\uE10C"),
            Map.entry("banca", "\uE10D"));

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
            Map.entry("ruolo_re", "\uE011"),
            Map.entry("ruolo_regina", "\uE012"),
            Map.entry("ruolo_principe", "\uE013"),
            Map.entry("ruolo_duca", "\uE014"),
            Map.entry("ruolo_conte", "\uE015"),
            Map.entry("ruolo_barone", "\uE016"),
            Map.entry("ruolo_lord", "\uE017"),
            Map.entry("ruolo_cancelliere", "\uE018"),
            Map.entry("ruolo_consigliere", "\uE019"),
            Map.entry("ruolo_guardia_reale", "\uE01A"),
            Map.entry("ruolo_guardia_civile", "\uE01B"),
            Map.entry("ruolo_capitano", "\uE01C"),
            Map.entry("ruolo_cavaliere", "\uE01D"),
            Map.entry("ruolo_soldato", "\uE01E"),
            Map.entry("ruolo_arciere", "\uE01F"),
            Map.entry("ruolo_boia", "\uE020"),
            Map.entry("ruolo_carceriere", "\uE021"),
            Map.entry("ruolo_giudice", "\uE022"),
            Map.entry("ruolo_vescovo", "\uE023"),
            Map.entry("ruolo_sacerdote", "\uE024"),
            Map.entry("ruolo_monaco", "\uE025"),
            Map.entry("ruolo_guaritore", "\uE026"),
            Map.entry("ruolo_coltivatore", "\uE027"),
            Map.entry("ruolo_allevatore", "\uE028"),
            Map.entry("ruolo_pescatore", "\uE029"),
            Map.entry("ruolo_cacciatore", "\uE02A"),
            Map.entry("ruolo_boscaiolo", "\uE02B"),
            Map.entry("ruolo_minatore", "\uE02C"),
            Map.entry("ruolo_fabbro", "\uE02D"),
            Map.entry("ruolo_armaiolo", "\uE02E"),
            Map.entry("ruolo_fornaio", "\uE02F"),
            Map.entry("ruolo_macellaio", "\uE030"),
            Map.entry("ruolo_oste", "\uE031"),
            Map.entry("ruolo_mercante", "\uE032"),
            Map.entry("ruolo_taverniere", "\uE033"),
            Map.entry("ruolo_sarto", "\uE034"),
            Map.entry("ruolo_stalliere", "\uE035"),
            Map.entry("ruolo_ladro", "\uE036"),
            Map.entry("ruolo_bandito", "\uE037"),
            Map.entry("ruolo_contrabbandiere", "\uE038"),
            Map.entry("ruolo_mercenario", "\uE039"),
            Map.entry("ruolo_mendicante", "\uE03A"),
            Map.entry("ruolo_vagabondo", "\uE03B"),
            Map.entry("ruolo_staff_founder", "\uE03C"),
            Map.entry("ruolo_staff_owner", "\uE03D"),
            Map.entry("ruolo_staff_sradmin", "\uE03E"),
            Map.entry("ruolo_staff_admin", "\uE03F"),
            Map.entry("ruolo_staff_srmod", "\uE040"),
            Map.entry("ruolo_staff_mod", "\uE041"),
            Map.entry("ruolo_staff_helper", "\uE042"),
            Map.entry("ruolo_staff_trainee", "\uE043"),
            Map.entry("ruolo_tag_youtuber", "\uE044"),
            Map.entry("ruolo_tag_media", "\uE045"),
            Map.entry("ruolo_tag_partner", "\uE046"),
            Map.entry("vip_bronzo", "\uE047"),
            Map.entry("vip_argento", "\uE048"),
            Map.entry("vip_oro", "\uE049"),
            Map.entry("vip_platino", "\uE04A"),
            Map.entry("vip_ametista", "\uE04B"),
            Map.entry("vip_zaffiro", "\uE04C"),
            Map.entry("vip_smeraldo", "\uE04D"),
            Map.entry("vip_rubino", "\uE04E"));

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

    /** Titolo dell'incudine di creazione del personaggio, con lo sfondo del passo (0 nome ... 3 sesso). */
    public Component identityTitle(int step, Component fallback) {
        if (!iconsEnabled || step < 0 || step >= IDENTITY_STEPS.length) {
            return fallback;
        }
        // Lo sfondo disegna gia' titolo e domanda: dopo di lui non resta testo da scrivere.
        return Component.text(TO_ANVIL_CORNER + IDENTITY_STEPS[step] + TO_ANVIL_TITLE)
                .font(GUI_FONT)
                .color(TextColor.color(0xFFFFFF));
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
