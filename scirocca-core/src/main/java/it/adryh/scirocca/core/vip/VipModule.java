package it.adryh.scirocca.core.vip;

import it.adryh.scirocca.api.bank.Money;
import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.api.text.SmallCapsText;
import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.city.CitySettings;
import it.adryh.scirocca.core.gui.Menu;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

/**
 * Gradi VIP: il grado di un giocatore e' il piu' alto per cui ha il permesso {@code scirocca.vip.<id>}.
 * I vantaggi (home, cavalcature, sconto alle stalle) si leggono da vip.yml. {@code /vip dai} aggiunge il gruppo
 * LuckPerms vip_<id> con {@code parent add}, quindi il ruolo principale del giocatore non cambia.
 */
public final class VipModule implements SciroccaModule, TabExecutor {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final Pattern NICK = Pattern.compile("[A-Za-z0-9_]{3,16}");
    private static final int[] SLOTS = {19, 20, 21, 22, 23, 24, 25, 31};

    /** Un grado VIP: i vantaggi numerici e le righe di testo del menu. */
    public record Tier(String id, String name, String color, Material icon, int homes, int mounts, int discount,
                       int bonus, int houses, int speed, int shop, long salary, List<String> extra) {
    }

    private final City city;
    /** Dal grado piu' basso al piu' alto. */
    private final List<Tier> tiers = new ArrayList<>();
    private String howToBuy = "";

    public VipModule(City city) {
        this.city = city;
    }

    @Override
    public String id() {
        return "vip";
    }

    @Override
    public void enable() {
        load();
        city.bind("vip", this);
    }

    @Override
    public void disable() {
        city.unbind("vip");
        tiers.clear();
    }

    private void load() {
        tiers.clear();
        var settings = CitySettings.load(city.plugin(), "vip.yml").raw();
        howToBuy = settings.getString("acquisto");
        if (howToBuy == null) {
            howToBuy = "";
        }
        ConfigurationSection root = settings.getConfigurationSection("gradi");
        if (root == null) {
            return;
        }
        for (String id : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(id);
            if (s == null) {
                continue;
            }
            Material icon = Material.matchMaterial(String.valueOf(s.getString("icona")));
            tiers.add(new Tier(id, s.getString("nome"), s.getString("colore"),
                    icon == null ? Material.PAPER : icon, s.getInt("home-extra"), s.getInt("cavalcature-extra"),
                    s.getInt("sconto-stalle"), s.getInt("bonus-economia"), s.getInt("case-extra"),
                    s.getInt("velocita-cavalcature"), s.getInt("sconto-negozi"),
                    Money.parse(String.valueOf(s.getString("stipendio"))).orElse(0L), s.getStringList("extra")));
        }
    }

    // ---- vantaggi ----

    public List<Tier> tiers() {
        return List.copyOf(tiers);
    }

    /** Il grado VIP piu' alto del giocatore, se ne ha uno. */
    public Optional<Tier> tierOf(Player player) {
        for (int i = tiers.size() - 1; i >= 0; i--) {
            String node = "scirocca.vip." + tiers.get(i).id();
            if (player.isPermissionSet(node) && player.hasPermission(node)) {
                return Optional.of(tiers.get(i));
            }
        }
        return Optional.empty();
    }

    /** Home in piu' rispetto al limite normale. */
    public int homes(Player player) {
        return tierOf(player).map(Tier::homes).orElse(0);
    }

    /** Cavalcature comprate in piu' rispetto al limite normale. */
    public int mounts(Player player) {
        return tierOf(player).map(Tier::mounts).orElse(0);
    }

    /** Lo sconto alle stalle applicato a un importo in centesimi. */
    public long discounted(Player player, long cents) {
        int percent = tierOf(player).map(Tier::discount).orElse(0);
        return percent <= 0 ? cents : Math.round(cents * (100 - Math.min(percent, 90)) / 100.0);
    }

    /** Case in affitto in piu' rispetto al limite normale. */
    public int houses(Player player) {
        return tierOf(player).map(Tier::houses).orElse(0);
    }

    /** Moltiplicatore di velocita' delle cavalcature (1.0 senza VIP). */
    public double speedFactor(Player player) {
        return 1.0 + tierOf(player).map(Tier::speed).orElse(0) / 100.0;
    }

    /** Prezzo in monete d'oro presso gli NPC, con lo sconto del grado (mai sotto 1, se era almeno 1). */
    public int shopPrice(Player player, int price) {
        int percent = tierOf(player).map(Tier::shop).orElse(0);
        if (price <= 0 || percent <= 0) {
            return price;
        }
        return Math.max(1, (int) Math.round(price * (100 - Math.min(percent, 90)) / 100.0));
    }

    /** Stipendio VIP fisso, in centesimi. */
    public long salary(Player player) {
        return tierOf(player).map(Tier::salary).orElse(0L);
    }

    /** Un guadagno (stipendio, paga del lavoro) aumentato del bonus economia del grado. */
    public long boost(Player player, long amount) {
        int percent = tierOf(player).map(Tier::bonus).orElse(0);
        return percent <= 0 ? amount : Math.round(amount * (100 + percent) / 100.0);
    }

    private List<String> lines(Tier tier) {
        List<String> lines = new ArrayList<>();
        lines.add("<gray>+" + tier.homes() + " home");
        if (tier.mounts() > 0) {
            lines.add("<gray>+" + tier.mounts() + (tier.mounts() == 1 ? " cavalcatura" : " cavalcature")
                    + " da poter comprare");
        }
        lines.add("<gray>" + tier.discount() + "% di sconto a noleggio e acquisto dalle stalle");
        lines.add("<gray>+" + tier.bonus() + "% su stipendio e paga del lavoro");
        if (tier.houses() > 0) {
            lines.add("<gray>+" + tier.houses() + (tier.houses() == 1 ? " casa" : " case") + " in affitto");
        }
        lines.add("<gray>Cavalcature " + tier.speed() + "% piu' veloci, con bardatura colorata");
        lines.add("<gray>" + tier.shop() + "% di sconto dagli NPC (fabbro, oste...)");
        lines.add("<gray>Stipendio VIP: " + Money.format(tier.salary()) + " a ogni paga");
        lines.add("<gray>Effetto speciale quando entri");
        for (String extra : tier.extra()) {
            lines.add("<gray>" + extra);
        }
        return lines;
    }

    // ---- menu dell'NPC ----

    /** Il catalogo di tutti i gradi VIP con i loro vantaggi (solo da guardare). */
    public void openCatalog(Player player, String title) {
        Menu menu = new Menu(city.theme().menuTitle("negozio", SmallCapsText.of(MM.deserialize(title))));
        Optional<Tier> mine = tierOf(player);
        List<Component> intro = new ArrayList<>();
        intro.add(line("<gray>Ogni grado include i vantaggi di quelli sotto."));
        if (!howToBuy.isBlank()) {
            intro.add(line(howToBuy));
        }
        menu.item(4, item(Material.NETHER_STAR, "<white>I gradi VIP", intro));
        for (int i = 0; i < tiers.size() && i < SLOTS.length; i++) {
            Tier tier = tiers.get(i);
            List<Component> lore = new ArrayList<>();
            for (String line : lines(tier)) {
                lore.add(line(line));
            }
            if (mine.isPresent() && mine.get().id().equals(tier.id())) {
                lore.add(line(""));
                lore.add(line("<green>Questo e' il tuo grado"));
            }
            menu.item(SLOTS[i], item(tier.icon(), "<" + tier.color() + ">VIP " + tier.name(), lore));
        }
        menu.open(player);
    }

    private static Component line(String text) {
        return SmallCapsText.of(MM.deserialize(text).decoration(TextDecoration.ITALIC, false));
    }

    private static ItemStack item(Material material, String name, List<Component> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(line(name));
        meta.lore(lore);
        item.setItemMeta(meta);
        return item;
    }

    // ---- comandi ----

    private void info(CommandSender to, String text) {
        city.send(to, "role-info", Placeholder.unparsed("msg", text));
    }

    private void error(CommandSender to, String text) {
        city.send(to, "role-err", Placeholder.unparsed("msg", text));
    }

    private Optional<Tier> find(String id) {
        String wanted = id.toLowerCase(Locale.ROOT);
        return tiers.stream().filter(tier -> tier.id().equals(wanted)).findFirst();
    }

    private void lp(String command) {
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "lp " + command);
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
                             String @NotNull [] args) {
        String sub = args.length == 0 ? "info" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "dai", "togli" -> staff(sender, sub, args);
            case "lista" -> {
                for (Tier tier : tiers) {
                    info(sender, "VIP " + tier.name() + ": +" + tier.homes() + " home, +" + tier.mounts()
                            + " cavalcature, " + tier.discount() + "% di sconto alle stalle, +" + tier.bonus()
                            + "% su stipendio e paga");
                }
            }
            default -> {
                if (!(sender instanceof Player player)) {
                    error(sender, "Uso: /vip lista | dai <nick> <grado> | togli <nick> [grado]");
                    return true;
                }
                Optional<Tier> mine = tierOf(player);
                if (mine.isEmpty()) {
                    info(sender, "Non hai un grado VIP. /vip lista mostra cosa dara' ciascun grado.");
                } else {
                    Tier tier = mine.get();
                    info(sender, "Il tuo grado: VIP " + tier.name() + " (+" + tier.homes() + " home, +"
                            + tier.mounts() + " cavalcature, " + tier.discount() + "% di sconto alle stalle, +" + tier.bonus()
                            + "% su stipendio e paga).");
                }
            }
        }
        return true;
    }

    private void staff(CommandSender sender, String sub, String[] args) {
        if (!sender.hasPermission(City.ADMIN)) {
            city.send(sender, "no-permission");
            return;
        }
        if (args.length < 2 || !NICK.matcher(args[1]).matches()) {
            error(sender, "Uso: /vip dai <nick> <grado> | /vip togli <nick> [grado]");
            return;
        }
        String nick = args[1];
        if (sub.equals("dai")) {
            Optional<Tier> tier = args.length < 3 ? Optional.empty() : find(args[2]);
            if (tier.isEmpty()) {
                error(sender, "Grado non valido. Gradi: " + String.join(", ", tiers.stream().map(Tier::id).toList()));
                return;
            }
            // Un solo grado VIP alla volta, ma il ruolo principale non si tocca: parent add, mai parent set.
            for (Tier other : tiers) {
                if (!other.id().equals(tier.get().id())) {
                    lp("user " + nick + " parent remove vip_" + other.id());
                }
            }
            lp("user " + nick + " parent add vip_" + tier.get().id());
            announceGrant(nick, tier.get());
            runHooks("comandi-dai", nick, tier.get().id());
            info(sender, nick + " ora ha il grado VIP " + tier.get().name() + ". Il suo ruolo principale non e' cambiato.");
            return;
        }
        if (args.length >= 3) {
            Optional<Tier> tier = find(args[2]);
            if (tier.isEmpty()) {
                error(sender, "Grado non valido.");
                return;
            }
            lp("user " + nick + " parent remove vip_" + tier.get().id());
            runHooks("comandi-togli", nick, tier.get().id());
        } else {
            for (Tier tier : tiers) {
                lp("user " + nick + " parent remove vip_" + tier.id());
            }
            runHooks("comandi-togli", nick, "tutti");
        }
        info(sender, "VIP tolto a " + nick + ". Il suo ruolo principale non e' cambiato.");
    }

    private void announceGrant(String nick, Tier tier) {
        String text = CitySettings.load(city.plugin(), "vip.yml").raw().getString("annuncio-acquisto");
        if (text == null || text.isBlank()) {
            return;
        }
        Bukkit.broadcast(SmallCapsText.of(MM.deserialize(text, Placeholder.unparsed("nick", nick),
                Placeholder.unparsed("tier", tier.name()), Placeholder.parsed("c", "<" + tier.color() + ">"))));
    }

    private void runHooks(String key, String nick, String tier) {
        for (String line : CitySettings.load(city.plugin(), "vip.yml").raw().getStringList(key)) {
            if (!line.isBlank()) {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                        line.replace("<nick>", nick).replace("<grado>", tier));
            }
        }
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias,
                                      String @NotNull [] args) {
        boolean admin = sender.hasPermission(City.ADMIN);
        if (args.length == 1) {
            return City.matching(admin ? List.of("info", "lista", "dai", "togli") : List.of("info", "lista"), args[0]);
        }
        if (!admin) {
            return List.of();
        }
        if (args.length == 2) {
            return City.playerNames(sender, args[1]);
        }
        if (args.length == 3) {
            return City.matching(tiers.stream().map(Tier::id).toList(), args[2]);
        }
        return List.of();
    }
}
