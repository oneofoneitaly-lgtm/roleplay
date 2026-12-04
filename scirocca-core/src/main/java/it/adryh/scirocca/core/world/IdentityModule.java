package it.adryh.scirocca.core.world;

import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.city.CitySettings;
import it.adryh.scirocca.core.city.Identities;
import it.adryh.scirocca.core.city.Identities.Identity;
import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.MenuType;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.view.AnvilView;
import org.jetbrains.annotations.NotNull;

/**
 * Creazione del personaggio con un'incudine: scrivi il nome, premi la barra verde, poi cognome, età e sesso.
 * Alla fine il personaggio si salva e in chat compare sempre "Nome Cognome".
 */
public final class IdentityModule implements SciroccaModule, Listener, TabExecutor {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final int RESULT_SLOT = 2;
    private static final String[] TITLES = {"Scrivi il nome", "Scrivi il cognome", "Scrivi l'età", "Sesso: M o F"};
    private static final String[] HINTS = {"nome", "cognome", "età", "M / F"};

    private final City city;
    private final Map<UUID, Session> sessions = new HashMap<>();
    private boolean openOnJoin = true;
    private int minAge = 14;
    private int maxAge = 99;
    private int maxLength = 16;

    private static final class Session {
        int step;
        String name;
        String surname;
        int age;
        boolean advancing;
        String error;
    }

    public IdentityModule(City city) {
        this.city = city;
    }

    @Override
    public String id() {
        return "identita";
    }

    @Override
    public void enable() {
        YamlConfiguration config = CitySettings.load(city.plugin(), "identita.yml").raw();
        openOnJoin = config.getBoolean("apri-al-primo-accesso", true);
        minAge = Math.max(1, config.getInt("eta-minima", 14));
        maxAge = Math.max(minAge, config.getInt("eta-massima", 99));
        maxLength = Math.max(3, config.getInt("lunghezza-massima", 16));
        Identities.init(new File(city.plugin().getDataFolder(), "identita-dati.yml"));
        Bukkit.getPluginManager().registerEvents(this, city.plugin());
        city.bind("identita", this);
    }

    @Override
    public void disable() {
        for (UUID uuid : new ArrayList<>(sessions.keySet())) {
            Session session = sessions.remove(uuid);
            session.advancing = true;
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                player.closeInventory();
            }
        }
        HandlerList.unregisterAll(this);
        city.unbind("identita");
    }

    // ---- messaggi ----

    private void say(CommandSender to, String text) {
        city.send(to, "role-info", Placeholder.unparsed("msg", text));
    }

    private void fail(CommandSender to, String text) {
        city.send(to, "role-err", Placeholder.unparsed("msg", text));
    }

    // ---- flusso a incudine ----

    private void start(Player player) {
        if (sessions.containsKey(player.getUniqueId())) {
            return;
        }
        Session session = new Session();
        sessions.put(player.getUniqueId(), session);
        say(player, "Crea il tuo personaggio: scrivi nel campo dell'incudine e premi la barra verde.");
        open(player, session);
    }

    private void open(Player player, Session session) {
        String title = "Identità · " + TITLES[session.step];
        AnvilView view = MenuType.ANVIL.builder()
                .location(player.getLocation())
                .checkReachable(false)
                .title(city.theme().identityTitle(session.step, Component.text(title)))
                .build(player);
        view.setItem(0, input(session));
        player.openInventory(view);
        // Un attimo dopo, così il pulsante verde compare subito.
        Bukkit.getScheduler().runTask(city.plugin(), () -> {
            if (player.isOnline() && sessions.get(player.getUniqueId()) == session
                    && player.getOpenInventory() instanceof AnvilView current) {
                current.setItem(0, input(session));
            }
        });
    }

    private ItemStack input(Session session) {
        ItemStack item = new ItemStack(Material.PAPER);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("Scrivi qui " + HINTS[session.step]).decoration(TextDecoration.ITALIC, false));
        List<Component> lore = new ArrayList<>();
        lore.add(Component.text("Cancella questo testo e scrivi.").decoration(TextDecoration.ITALIC, false));
        if (session.error != null) {
            lore.add(MM.deserialize("<red>" + session.error).decoration(TextDecoration.ITALIC, false));
        }
        meta.lore(lore);
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack button(Session session) {
        ItemStack item = new ItemStack(Material.LIME_STAINED_GLASS_PANE);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(MM.deserialize("<green><bold>Fatto").decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                MM.deserialize("<gray>Clic per confermare").decoration(TextDecoration.ITALIC, false)));
        item.setItemMeta(meta);
        return item;
    }

    private Session sessionOf(org.bukkit.inventory.InventoryView view) {
        return view instanceof AnvilView ? sessions.get(view.getPlayer().getUniqueId()) : null;
    }

    @EventHandler
    public void onPrepare(PrepareAnvilEvent event) {
        Session session = sessionOf(event.getView());
        if (session == null) {
            return;
        }
        event.setResult(button(session));
        event.getView().setRepairCost(0);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClick(InventoryClickEvent event) {
        Session session = sessionOf(event.getView());
        if (session == null) {
            return;
        }
        event.setCancelled(true);
        if (event.getRawSlot() != RESULT_SLOT || session.advancing
                || !(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        String typed = ((AnvilView) event.getView()).getRenameText();
        confirm(player, session, typed == null ? "" : typed.strip());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDrag(InventoryDragEvent event) {
        if (sessionOf(event.getView()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        Session session = sessionOf(event.getView());
        if (session == null) {
            return;
        }
        // Gli oggetti dell'incudine sono finti: non devono mai finire al giocatore.
        event.getInventory().clear();
        if (session.advancing) {
            return;
        }
        UUID uuid = event.getPlayer().getUniqueId();
        sessions.remove(uuid);
        if (event.getReason() != InventoryCloseEvent.Reason.DISCONNECT && event.getPlayer() instanceof Player player) {
            say(player, "Creazione annullata. Scrivi /identita per ricominciare.");
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Session session = sessions.remove(event.getPlayer().getUniqueId());
        if (session != null) {
            session.advancing = true;
            if (event.getPlayer().getOpenInventory() instanceof AnvilView view) {
                view.getTopInventory().clear();
            }
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (!openOnJoin) {
            return;
        }
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(city.plugin(), () -> {
            if (player.isOnline() && Identities.of(player.getUniqueId()) == null) {
                start(player);
            }
        }, 60L);
    }

    private void confirm(Player player, Session session, String typed) {
        String problem = null;
        String value = typed;
        switch (session.step) {
            case 0, 1 -> {
                value = cleanName(typed);
                if (value == null) {
                    problem = "Usa solo lettere (2-" + maxLength + "), niente numeri o simboli.";
                } else if (session.step == 1 && Identities.taken(session.name + " " + value, player.getUniqueId())) {
                    problem = "Esiste già un personaggio con questo nome e cognome.";
                }
            }
            case 2 -> {
                try {
                    int age = Integer.parseInt(typed.strip());
                    if (age < minAge || age > maxAge) {
                        problem = "L'età deve essere tra " + minAge + " e " + maxAge + ".";
                    } else {
                        session.age = age;
                    }
                } catch (NumberFormatException exception) {
                    problem = "Scrivi l'età in numeri.";
                }
            }
            default -> {
                String sex = typed.strip().toLowerCase(Locale.ROOT);
                if (sex.equals("m") || sex.equals("maschio")) {
                    value = "M";
                } else if (sex.equals("f") || sex.equals("femmina")) {
                    value = "F";
                } else {
                    problem = "Scrivi M oppure F.";
                }
            }
        }
        if (problem != null) {
            session.error = problem;
            say(player, problem);
            player.playSound(player.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 1f);
            reopen(player, session);
            return;
        }
        session.error = null;
        switch (session.step) {
            case 0 -> session.name = value;
            case 1 -> session.surname = value;
            case 2 -> {
                // l'età è già in session.age
            }
            default -> {
                finish(player, session, value);
                return;
            }
        }
        session.step++;
        player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 1f, 1.2f);
        reopen(player, session);
    }

    /** Chiude e riapre l'incudine con la domanda successiva (o la stessa, dopo un errore). */
    private void reopen(Player player, Session session) {
        session.advancing = true;
        Bukkit.getScheduler().runTask(city.plugin(), () -> {
            player.closeInventory();
            Bukkit.getScheduler().runTask(city.plugin(), () -> {
                if (!player.isOnline() || sessions.get(player.getUniqueId()) != session) {
                    return;
                }
                session.advancing = false;
                open(player, session);
            });
        });
    }

    private void finish(Player player, Session session, String sex) {
        session.advancing = true;
        Identity identity = new Identity(session.name, session.surname, session.age, sex, System.currentTimeMillis());
        // La sessione resta finché l'incudine non è chiusa, così gli oggetti finti vengono ripuliti.
        Bukkit.getScheduler().runTask(city.plugin(), () -> {
            player.closeInventory();
            sessions.remove(player.getUniqueId());
        });
        if (Identities.taken(identity.full(), player.getUniqueId())) {
            fail(player, "Quel nome e cognome è stato appena preso. Riprova con /identita.");
            return;
        }
        Identities.set(player.getUniqueId(), identity);
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1f);
        say(player, "Personaggio salvato: " + identity.full() + ", " + identity.age() + " anni, "
                + identity.sexLabel().toLowerCase(Locale.ROOT) + ". In chat comparirai con questo nome.");
    }

    /** Lettere, spazi, apostrofi e trattini; ogni parola con la maiuscola. Null se non valido. */
    private String cleanName(String text) {
        String clean = text.strip().replaceAll("\\s+", " ");
        if (clean.length() < 2 || clean.length() > maxLength || clean.startsWith("Scrivi qui")) {
            return null;
        }
        StringBuilder out = new StringBuilder();
        boolean upper = true;
        for (char c : clean.toCharArray()) {
            if (Character.isLetter(c)) {
                out.append(upper ? Character.toUpperCase(c) : Character.toLowerCase(c));
                upper = false;
            } else if (c == ' ' || c == '\'' || c == '-') {
                out.append(c);
                upper = true;
            } else {
                return null;
            }
        }
        return out.toString();
    }

    // ---- comando ----

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
                             String @NotNull [] args) {
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        boolean admin = sender.hasPermission(City.ADMIN);
        if (admin && (sub.equals("reset") || sub.equals("info")) && args.length >= 2) {
            OfflinePlayer target = Bukkit.getOfflinePlayer(args[1]);
            Identity identity = Identities.of(target.getUniqueId());
            if (sub.equals("info")) {
                say(sender, identity == null ? args[1] + " non ha un personaggio."
                        : args[1] + ": " + identity.full() + ", " + identity.age() + " anni, " + identity.sexLabel());
            } else if (Identities.remove(target.getUniqueId())) {
                say(sender, "Personaggio di " + args[1] + " cancellato: potrà ricrearlo con /identita.");
            } else {
                say(sender, args[1] + " non ha un personaggio.");
            }
            return true;
        }
        if (!(sender instanceof Player player)) {
            say(sender, "Uso: /identita info|reset <nick>");
            return true;
        }
        Identity own = Identities.of(player.getUniqueId());
        if (own == null) {
            start(player);
        } else {
            say(player, "Il tuo personaggio: " + own.full() + ", " + own.age() + " anni, " + own.sexLabel() + ".");
            if (admin) {
                say(player, "Staff: /identita reset <nick> per farlo ricreare.");
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias,
                                      String @NotNull [] args) {
        if (!sender.hasPermission(City.ADMIN)) {
            return List.of();
        }
        if (args.length == 1) {
            return City.matching(List.of("info", "reset"), args[0]);
        }
        return args.length == 2 ? City.playerNames(sender, args[1]) : List.of();
    }
}
