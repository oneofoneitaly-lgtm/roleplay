package it.adryh.scirocca.core.rig;

import it.adryh.scirocca.api.bank.AccountId;
import it.adryh.scirocca.api.bank.Money;
import it.adryh.scirocca.api.bank.TransactionType;
import it.adryh.scirocca.api.bank.TransferRequest;
import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.api.text.SmallCapsText;
import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.gui.Menu;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.NotNull;

/**
 * Cosmetici medievali in 3D che puo' comprare chiunque: tre per la testa (cappello piumato, cappuccio, elmo) e tre per
 * la schiena (mantello, faretra, zaino). Si comprano dal Sarto (NPC con {@code cosmetici: true}) e si indossano o
 * tolgono da /cosmetici. Prezzi in citta.yml ({@code cosmetici.<id>}).
 */
public final class CosmeticsModule implements SciroccaModule, Listener, TabExecutor {

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private record Item(String id, String name, String slot, String description, String defaultPrice,
                        RigModule.Kind kind) {
    }

    private static final List<Item> CATALOG = List.of(
            new Item("cappello", "Cappello piumato", "testa", "Feltro e piume rosse, da menestrello.", "150", RigModule.Kind.HEAD),
            new Item("cappuccio", "Cappuccio da viandante", "testa", "Lana verde per chi viaggia di notte.", "100", RigModule.Kind.HEAD),
            new Item("elmo", "Elmo a nasale", "testa", "Acciaio con il cimiero dorato.", "400", RigModule.Kind.HEAD),
            new Item("mantello", "Mantello di lana", "schiena", "Pelliccia al collo; svolazza quando corri.", "350", RigModule.Kind.BACK),
            new Item("faretra", "Faretra con frecce", "schiena", "Cuoio e penne d'oca.", "250", RigModule.Kind.BACK),
            new Item("zaino", "Zaino da viaggio", "schiena", "Cuoio, fibbia dorata e coperta arrotolata.", "200", RigModule.Kind.BACK));

    private static final int[] HEAD_SLOTS = {11, 13, 15};
    private static final int[] BACK_SLOTS = {29, 31, 33};

    private final City city;
    private final RigModule rigs;
    private final Map<UUID, Set<String>> owned = new HashMap<>();
    private final Map<UUID, Map<String, String>> worn = new HashMap<>();

    public CosmeticsModule(City city, RigModule rigs) {
        this.city = city;
        this.rigs = rigs;
    }

    @Override
    public String id() {
        return "cosmetici";
    }

    @Override
    public void enable() {
        load();
        Bukkit.getPluginManager().registerEvents(this, city.plugin());
        city.bind("cosmetici", this);
        for (Player player : Bukkit.getOnlinePlayers()) {
            apply(player);
        }
    }

    @Override
    public void disable() {
        HandlerList.unregisterAll(this);
        city.unbind("cosmetici");
        owned.clear();
        worn.clear();
    }

    // ---- salvataggio ----

    private File file() {
        return new File(city.plugin().getDataFolder(), "cosmetici-dati.yml");
    }

    private void load() {
        owned.clear();
        worn.clear();
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file());
        ConfigurationSection root = yaml.getConfigurationSection("giocatori");
        if (root == null) {
            return;
        }
        for (String key : root.getKeys(false)) {
            try {
                UUID id = UUID.fromString(key);
                owned.put(id, new HashSet<>(root.getStringList(key + ".posseduti")));
                Map<String, String> slots = new HashMap<>();
                ConfigurationSection w = root.getConfigurationSection(key + ".indossati");
                if (w != null) {
                    for (String slot : w.getKeys(false)) {
                        slots.put(slot, w.getString(slot));
                    }
                }
                worn.put(id, slots);
            } catch (IllegalArgumentException ignored) {
                // chiave non valida: la salto
            }
        }
    }

    private void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<UUID, Set<String>> e : owned.entrySet()) {
            yaml.set("giocatori." + e.getKey() + ".posseduti", new ArrayList<>(e.getValue()));
            for (Map.Entry<String, String> w : worn.getOrDefault(e.getKey(), Map.of()).entrySet()) {
                yaml.set("giocatori." + e.getKey() + ".indossati." + w.getKey(), w.getValue());
            }
        }
        try {
            yaml.save(file());
        } catch (IOException exception) {
            city.plugin().getLogger().warning("Impossibile salvare cosmetici-dati.yml: " + exception.getMessage());
        }
    }

    // ---- logica ----

    private static Item find(String id) {
        for (Item item : CATALOG) {
            if (item.id().equals(id)) {
                return item;
            }
        }
        return null;
    }

    private long price(Item item) {
        return city.settings().cents("cosmetici." + item.id());
    }

    private boolean has(UUID player, String id) {
        return owned.getOrDefault(player, Set.of()).contains(id);
    }

    private String wearing(UUID player, String slot) {
        return worn.getOrDefault(player, Map.of()).get(slot);
    }

    /** Mostra addosso al giocatore cio' che ha scelto di indossare. */
    private void apply(Player player) {
        rigs.detach(player.getUniqueId(), RigModule.Kind.HEAD);
        rigs.detach(player.getUniqueId(), RigModule.Kind.BACK);
        for (Item item : CATALOG) {
            if (item.id().equals(wearing(player.getUniqueId(), item.slot())) && has(player.getUniqueId(), item.id())) {
                rigs.attach(player, item.kind(), "cosm_" + item.id(), "base");
            }
        }
    }

    private void info(CommandSender to, String text) {
        city.send(to, "role-info", Placeholder.unparsed("msg", text));
    }

    private void error(CommandSender to, String text) {
        city.send(to, "role-err", Placeholder.unparsed("msg", text));
    }

    private ItemStack icon(Item item, List<String> lore) {
        ItemStack stack = RigModule.icon("cosm_" + item.id() + "_base_" + rigs.parts("cosm_" + item.id()).stream()
                .findFirst().orElse(item.id()));
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(SmallCapsText.of(MM.deserialize("<white>" + item.name()).decoration(TextDecoration.ITALIC, false)));
        List<Component> lines = new ArrayList<>();
        for (String line : lore) {
            lines.add(SmallCapsText.of(MM.deserialize(line).decoration(TextDecoration.ITALIC, false)));
        }
        meta.lore(lines);
        stack.setItemMeta(meta);
        return stack;
    }

    private ItemStack label(org.bukkit.Material material, String text, List<String> lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(SmallCapsText.of(MM.deserialize("<white>" + text).decoration(TextDecoration.ITALIC, false)));
        List<Component> lines = new ArrayList<>();
        for (String line : lore) {
            lines.add(SmallCapsText.of(MM.deserialize(line).decoration(TextDecoration.ITALIC, false)));
        }
        meta.lore(lines);
        stack.setItemMeta(meta);
        return stack;
    }

    /** Il guardaroba. Con {@code canBuy} (dal Sarto) si possono anche comprare i pezzi che mancano. */
    public void open(Player player, String title, boolean canBuy) {
        try {
            Menu menu = new Menu(city.theme().menuTitle("negozio", SmallCapsText.of(MM.deserialize(title))));
            menu.item(4, label(org.bukkit.Material.PAPER, "Cosmetici medievali",
                    List.of("<gray>Clic su un pezzo per indossarlo o toglierlo.",
                            canBuy ? "<gray>I pezzi che non hai si comprano qui." : "<gray>I pezzi nuovi si comprano dal Sarto.")));
            menu.item(10, label(org.bukkit.Material.IRON_HELMET, "Testa", List.of("<gray>Uno alla volta.")));
            menu.item(28, label(org.bukkit.Material.LEATHER_CHESTPLATE, "Schiena", List.of("<gray>Uno alla volta.")));
            int head = 0, back = 0;
            for (Item item : CATALOG) {
                int slot = item.slot().equals("testa") ? HEAD_SLOTS[head++] : BACK_SLOTS[back++];
                boolean mine = has(player.getUniqueId(), item.id());
                boolean on = item.id().equals(wearing(player.getUniqueId(), item.slot()));
                List<String> lore = new ArrayList<>();
                lore.add("<gray>" + item.description());
                if (mine) {
                    lore.add(on ? "<green>Lo stai indossando. Clic per toglierlo." : "<yellow>Clic per indossarlo.");
                    menu.button(slot, icon(item, lore), viewer -> toggle(viewer, item));
                } else if (canBuy) {
                    lore.add("<gold>Prezzo: " + Money.format(price(item)));
                    lore.add("<yellow>Clic per comprarlo.");
                    menu.button(slot, icon(item, lore), viewer -> buy(viewer, item, title));
                } else {
                    lore.add("<red>Non lo possiedi: compralo dal Sarto.");
                    menu.item(slot, icon(item, lore));
                }
            }
            menu.button(22, label(org.bukkit.Material.BARRIER, "Togli tutto", List.of("<gray>Torni senza cosmetici.")),
                    viewer -> {
                        worn.remove(viewer.getUniqueId());
                        save();
                        apply(viewer);
                        viewer.closeInventory();
                        info(viewer, "Hai tolto i cosmetici.");
                    });
            menu.open(player);
        } catch (RuntimeException exception) {
            city.plugin().getLogger().log(java.util.logging.Level.SEVERE, "Menu cosmetici non aperto", exception);
            error(player, "Menu non aperto: " + exception);
        }
    }

    private void toggle(Player player, Item item) {
        Map<String, String> mine = worn.computeIfAbsent(player.getUniqueId(), k -> new HashMap<>());
        if (item.id().equals(mine.get(item.slot()))) {
            mine.remove(item.slot());
            info(player, item.name() + ": tolto.");
        } else {
            mine.put(item.slot(), item.id());
            info(player, "Ora indossi: " + item.name() + ".");
        }
        save();
        apply(player);
        player.closeInventory();
    }

    private void buy(Player player, Item item, String title) {
        player.closeInventory();
        long cents = price(item);
        TransferRequest request = TransferRequest.of(AccountId.player(player.getUniqueId()), AccountId.TREASURY, cents,
                TransactionType.PAYMENT, "Cosmetico: " + item.name());
        city.await(player, city.bank().transfer(request), result -> {
            if (!player.isOnline()) {
                return;
            }
            if (!result.successful()) {
                error(player, "Saldo insufficiente: servono " + Money.format(cents) + ".");
                return;
            }
            owned.computeIfAbsent(player.getUniqueId(), k -> new HashSet<>()).add(item.id());
            worn.computeIfAbsent(player.getUniqueId(), k -> new HashMap<>()).put(item.slot(), item.id());
            save();
            apply(player);
            info(player, "Hai comprato e indossi: " + item.name() + ".");
        });
    }

    // ---- eventi ----

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(city.plugin(), () -> {
            if (player.isOnline()) {
                apply(player);
            }
        }, 20L);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(city.plugin(), () -> {
            if (player.isOnline()) {
                apply(player);
            }
        }, 10L);
    }

    @EventHandler
    public void onWorld(PlayerChangedWorldEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(city.plugin(), () -> {
            if (player.isOnline()) {
                apply(player);
            }
        }, 5L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        rigs.detachAll(event.getPlayer().getUniqueId());
    }

    // ---- comando ----

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
                             String @NotNull [] args) {
        if (args.length >= 1 && args[0].equalsIgnoreCase("dai")) {
            if (!sender.hasPermission(City.ADMIN)) {
                city.send(sender, "no-permission");
                return true;
            }
            if (args.length < 3 || Bukkit.getPlayerExact(args[1]) == null || find(args[2].toLowerCase(Locale.ROOT)) == null) {
                error(sender, "Uso: /cosmetici dai <nick> <" + String.join("|", CATALOG.stream().map(Item::id).toList()) + ">");
                return true;
            }
            Player target = Bukkit.getPlayerExact(args[1]);
            owned.computeIfAbsent(target.getUniqueId(), k -> new HashSet<>()).add(args[2].toLowerCase(Locale.ROOT));
            save();
            info(sender, "Cosmetico dato a " + target.getName() + ".");
            return true;
        }
        if (!(sender instanceof Player player)) {
            error(sender, "Solo i giocatori possono usarlo.");
            return true;
        }
        open(player, "Guardaroba", false);
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias,
                                      String @NotNull [] args) {
        if (!sender.hasPermission(City.ADMIN)) {
            return List.of();
        }
        if (args.length == 1) {
            return City.matching(List.of("dai"), args[0]);
        }
        if (args.length == 3 && args[0].equalsIgnoreCase("dai")) {
            return City.matching(CATALOG.stream().map(Item::id).toList(), args[2]);
        }
        return List.of();
    }
}
