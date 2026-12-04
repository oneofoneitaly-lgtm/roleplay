package it.adryh.scirocca.core.roles;

import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.gui.Menu;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/**
 * Il menu della guida: nove riquadri grandi (disegnati nello sfondo della resource pack) e,
 * cliccandone uno, una pagina con i passi spiegati. Testi in guida.yml, sezione {@code menu}.
 */
final class GuidaMenus {

    /** Oggetto invisibile della resource pack: copre i riquadri disegnati nello sfondo. */
    private static final NamespacedKey INVISIBLE = new NamespacedKey("scirocca", "vuoto");
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final int WRAP = 38;
    private static final int HEADER_SLOT = 4;
    private static final int FIRST_STEP_SLOT = 9;
    private static final int LAST_STEP_SLOT = 35;

    /** Colonna, riga, larghezza, altezza: come {@code MENUS["guida"]} in tools/menu.py. */
    private record Tile(String id, int column, int row, int width, int height) {
        int centerSlot() {
            return row * 9 + column + (width - 1) / 2;
        }
    }

    private static final List<Tile> TILES = List.of(
            new Tile("start", 0, 1, 3, 2), new Tile("personaggio", 3, 1, 3, 2), new Tile("mestieri", 6, 1, 3, 2),
            new Tile("monete", 0, 3, 3, 2), new Tile("banca", 3, 3, 3, 2), new Tile("case", 6, 3, 3, 2),
            new Tile("legge", 0, 5, 3, 1), new Tile("clan", 3, 5, 3, 1), new Tile("comandi", 6, 5, 3, 1));
    private static final Tile BACK = new Tile("indietro", 0, 5, 3, 1);
    private static final Tile CLOSE = new Tile("chiudi", 6, 5, 3, 1);

    private record Step(String title, Material icon, String text) {
    }

    private record Topic(String id, String title, Material icon, String summary, List<Step> steps) {
    }

    private final City city;
    private final Map<String, Topic> topics = new LinkedHashMap<>();
    private String title = "Guida";
    private List<String> welcome = List.of();

    GuidaMenus(City city) {
        this.city = city;
    }

    void load(ConfigurationSection menu) {
        topics.clear();
        if (menu == null) {
            return;
        }
        title = menu.getString("titolo", "Guida");
        welcome = menu.getStringList("benvenuto");
        ConfigurationSection all = menu.getConfigurationSection("argomenti");
        if (all == null) {
            return;
        }
        for (String id : all.getKeys(false)) {
            ConfigurationSection s = all.getConfigurationSection(id);
            if (s == null) {
                continue;
            }
            List<Step> steps = new ArrayList<>();
            List<Map<?, ?>> raw = s.getMapList("passi");
            for (Map<?, ?> step : raw) {
                steps.add(new Step(String.valueOf(step.get("titolo")),
                        material(String.valueOf(step.get("icona")), Material.PAPER),
                        String.valueOf(step.get("testo"))));
            }
            topics.put(id, new Topic(id, s.getString("titolo", id), material(s.getString("icona"), Material.BOOK),
                    s.getString("riassunto", ""), steps));
        }
    }

    boolean isEmpty() {
        return topics.isEmpty();
    }

    private static Material material(String name, Material fallback) {
        Material found = name == null ? null : Material.matchMaterial(name);
        return found == null ? fallback : found;
    }

    // ---- menu principale ----

    void open(Player player) {
        Menu menu = new Menu(city.theme().menuTitle("guida", Component.text(title, NamedTextColor.WHITE)));
        List<Component> welcomeLore = new ArrayList<>();
        welcome.forEach(line -> welcomeLore.addAll(wrap(line, NamedTextColor.GRAY)));
        menu.item(HEADER_SLOT, item(Material.NETHER_STAR, MM.deserialize("<gold><bold>Benvenuto a Scirocca"),
                welcomeLore, false));
        for (Tile tile : TILES) {
            Topic topic = topics.get(tile.id());
            if (topic == null) {
                continue;
            }
            List<Component> lore = new ArrayList<>(wrap(topic.summary(), NamedTextColor.GRAY));
            lore.add(Component.empty());
            lore.add(MM.deserialize("<yellow>Clic per leggere"));
            place(menu, tile, topic.icon(), MM.deserialize("<white><bold>" + escape(topic.title())), lore,
                    viewer -> openTopic(viewer, topic));
        }
        menu.open(player);
    }

    // ---- pagina di un argomento ----

    private void openTopic(Player player, Topic topic) {
        Menu menu = new Menu(city.theme().menuTitle("guida_dettaglio",
                Component.text(topic.title(), NamedTextColor.WHITE)));
        List<Component> headLore = new ArrayList<>(wrap(topic.summary(), NamedTextColor.GRAY));
        headLore.add(Component.empty());
        headLore.add(MM.deserialize("<gray>Passa il mouse su ogni numero: spiega cosa fare."));
        menu.item(HEADER_SLOT, item(topic.icon(), MM.deserialize("<gold><bold>" + escape(topic.title())),
                headLore, false));
        int slot = FIRST_STEP_SLOT;
        int number = 1;
        for (Step step : topic.steps()) {
            if (slot > LAST_STEP_SLOT) {
                break;
            }
            List<Component> lore = new ArrayList<>();
            for (String part : step.text().split("\n")) {
                lore.addAll(wrap(part, NamedTextColor.GRAY));
            }
            ItemStack stack = item(step.icon(),
                    MM.deserialize("<yellow><bold>" + number + ".</bold> <white>" + escape(step.title())), lore, false);
            stack.setAmount(Math.min(number, 64));
            menu.item(slot, stack);
            slot++;
            number++;
        }
        place(menu, BACK, Material.ARROW, MM.deserialize("<gray><bold>Indietro"),
                List.of(MM.deserialize("<gray>Torna agli argomenti")), this::open);
        place(menu, CLOSE, Material.BARRIER, MM.deserialize("<red><bold>Chiudi"), List.of(), Player::closeInventory);
        menu.open(player);
    }

    // ---- mattoni ----

    /** Un riquadro: con la resource pack le caselle sono invisibili, senza si vede l'icona al centro. */
    private void place(Menu menu, Tile tile, Material icon, Component name, List<Component> lore,
                       java.util.function.Consumer<Player> action) {
        boolean drawn = city.theme().iconsEnabled();
        for (int row = tile.row(); row < tile.row() + tile.height(); row++) {
            for (int column = tile.column(); column < tile.column() + tile.width(); column++) {
                int slot = row * 9 + column;
                ItemStack stack;
                if (drawn) {
                    stack = item(Material.PAPER, name, lore, true);
                } else {
                    stack = item(slot == tile.centerSlot() ? icon : Material.GRAY_STAINED_GLASS_PANE, name, lore,
                            false);
                }
                menu.button(slot, stack, action);
            }
        }
    }

    private static ItemStack item(Material material, Component name, List<Component> lore, boolean invisible) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(name.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE));
        meta.lore(lore.stream()
                .map(line -> line.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE)).toList());
        meta.addItemFlags(ItemFlag.values());
        if (invisible) {
            meta.setItemModel(INVISIBLE);
        }
        stack.setItemMeta(meta);
        return stack;
    }

    private static String escape(String text) {
        return MM.escapeTags(text);
    }

    /** Spezza un testo in righe corte per la descrizione degli oggetti. */
    private static List<Component> wrap(String text, NamedTextColor color) {
        List<Component> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (line.length() > 0 && line.length() + 1 + word.length() > WRAP) {
                lines.add(Component.text(line.toString(), color));
                line.setLength(0);
            }
            if (line.length() > 0) {
                line.append(' ');
            }
            line.append(word);
        }
        if (line.length() > 0) {
            lines.add(Component.text(line.toString(), color));
        }
        return lines;
    }
}
