package it.adryh.scirocca.core.text;

import it.adryh.scirocca.api.text.SmallCapsText;
import it.adryh.scirocca.api.text.Theme;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.logging.Level;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

/** Testi di messages.yml, con i valori del jar come riserva per le chiavi mancanti. */
public final class Messages {

    private final YamlConfiguration texts;
    private final Theme theme;

    private Messages(YamlConfiguration texts, Theme theme) {
        this.texts = texts;
        this.theme = theme;
    }

    public static Messages load(JavaPlugin plugin, Theme theme) {
        File file = new File(plugin.getDataFolder(), "messages.yml");
        if (file.exists() && version(file) < bundledVersion(plugin)) {
            // Testi nuovi nel jar: il vecchio file resta come copia di sicurezza.
            File backup = new File(plugin.getDataFolder(), "messages-vecchio.yml");
            backup.delete();
            if (!file.renameTo(backup)) {
                plugin.getLogger().warning("Impossibile aggiornare messages.yml: resta il vecchio.");
            }
        }
        if (!file.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        YamlConfiguration texts = YamlConfiguration.loadConfiguration(file);
        try (InputStream bundled = plugin.getResource("messages.yml")) {
            if (bundled != null) {
                try (Reader reader = new InputStreamReader(bundled, StandardCharsets.UTF_8)) {
                    texts.setDefaults(YamlConfiguration.loadConfiguration(reader));
                }
            }
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Impossibile leggere i messaggi predefiniti", e);
        }
        return new Messages(texts, theme);
    }

    private static int version(File file) {
        return YamlConfiguration.loadConfiguration(file).getInt("versione", 1);
    }

    private static int bundledVersion(JavaPlugin plugin) {
        try (InputStream bundled = plugin.getResource("messages.yml")) {
            if (bundled == null) {
                return 1;
            }
            try (Reader reader = new InputStreamReader(bundled, StandardCharsets.UTF_8)) {
                return YamlConfiguration.loadConfiguration(reader).getInt("versione", 1);
            }
        } catch (IOException e) {
            return 1;
        }
    }

    /** Testo senza prefisso, per menu e righe di elenco. */
    public Component get(String key, TagResolver... placeholders) {
        String template = texts.getString(key);
        if (template == null) {
            return Component.text("Messaggio mancante: " + key);
        }
        return theme.render(template, placeholders);
    }

    /** Il testo com'è scritto nel file, per chi lo disegna da sé (la HUD). */
    public String raw(String key) {
        // Senza secondo argomento: solo così Bukkit usa le riserve del jar per le chiavi nuove.
        String value = texts.getString(key);
        return value == null ? key : value;
    }

    /** Un testo su più righe ({@code <newline>} nel file), per le descrizioni degli oggetti. */
    public List<Component> lines(String key, TagResolver... placeholders) {
        String template = texts.getString(key);
        if (template == null) {
            return List.of(Component.text("Messaggio mancante: " + key));
        }
        return Arrays.stream(template.split("<newline>"))
                .map(line -> theme.render(line, placeholders))
                .toList();
    }

    /** Come {@link #get}, in maiuscoletto: per chat e barra delle azioni. */
    public Component chat(String key, TagResolver... placeholders) {
        return SmallCapsText.of(get(key, placeholders));
    }

    /** Messaggio in chat con il prefisso cittadino. */
    public void send(CommandSender receiver, String key, TagResolver... placeholders) {
        receiver.sendMessage(chat("prefix").append(chat(key, placeholders)));
    }
}
