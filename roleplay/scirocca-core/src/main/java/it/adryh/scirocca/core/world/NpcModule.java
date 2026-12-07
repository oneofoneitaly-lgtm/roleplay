package it.adryh.scirocca.core.world;

import it.adryh.scirocca.api.bank.AccountId;
import it.adryh.scirocca.api.bank.Money;
import it.adryh.scirocca.api.bank.TransactionType;
import it.adryh.scirocca.api.bank.TransferRequest;
import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.api.text.SmallCapsText;
import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.city.CitySettings;
import it.adryh.scirocca.core.gui.Menu;
import it.adryh.scirocca.core.roles.Coins;
import it.adryh.scirocca.core.city.Items;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.NotNull;

/**
 * NPC utili per far girare il gioco anche con pochi giocatori: il fabbro che forgia armi e armature con i
 * materiali, l'oste, il contadino, il mastro attrezzi... Tipi, dialoghi, ricette e prezzi stanno in npc.yml.
 * Lo staff li piazza con /png crea <tipo>.
 */
public final class NpcModule implements SciroccaModule, Listener, TabExecutor {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final int[] SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25,
        28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43};

    private final City city;
    private final NamespacedKey key;
    private final Map<String, Type> types = new LinkedHashMap<>();
    private final Map<String, Placed> placed = new LinkedHashMap<>();
    private final Map<String, Mannequin> spawned = new HashMap<>();
    private Coins coins;
    private BukkitTask task;

    private record Recipe(String label, Material result, int amount, Map<Material, Integer> cost, int fee) {
    }

    private record Sale(Material item, int amount, int price) {
    }

    /** Prelievo in banca: ogni moneta d'oro vale {@code centsPerCoin} centesimi del conto. */
    private record Withdraw(long centsPerCoin, List<Integer> amounts) {
    }

    /** Anagrafe: il documento si ritira gratis la prima volta e poi dopo {@code waitMillis}, o subito a pagamento. */
    private record Registry(long waitMillis, long rushCents) {
    }

    private record Type(String id, String name, List<String> dialogue, List<Recipe> forge, List<Sale> sales,
                        Withdraw withdraw, Registry registry, boolean stable, boolean vip, boolean cosmetics) {
    }

    private record Placed(String id, String type, String world, double x, double y, double z, float yaw) {
    }

    /** I tipi che hanno una skin propria (tools/skin_npc.py). */
    private static final java.util.Set<String> SKINNED = java.util.Set.of("fabbro", "attrezzi", "oste", "contadino",
            "stalliere", "stalliere-noleggio", "banchiere", "guida", "notaio", "anagrafe", "vip", "sarto", "maestro");

    private final StableModule stables;

    /** Dove stanno gli NPC di un tipo (per il tutorial e per la forgia delle monete). */
    public List<Location> locations(String typeId) {
        List<Location> result = new ArrayList<>();
        for (Placed p : placed.values()) {
            World world = Bukkit.getWorld(p.world());
            if (p.type().equals(typeId) && world != null) {
                result.add(new Location(world, p.x(), p.y(), p.z(), p.yaw(), 0f));
            }
        }
        return result;
    }

    /** Per la zecca: c'e' un fabbro NPC vicino all'incudine. */
    public boolean isNear_fabbro(Location at, Double radius) {
        return isNear("fabbro", at, radius);
    }

    /** Vero se c'e' un NPC di quel tipo entro {@code radius} blocchi dal punto. */
    public boolean isNear(String typeId, Location at, double radius) {
        for (Location spot : locations(typeId)) {
            if (spot.getWorld() == at.getWorld() && spot.distanceSquared(at) <= radius * radius) {
                return true;
            }
        }
        return false;
    }

    private final it.adryh.scirocca.core.vip.VipModule vips;

    private final it.adryh.scirocca.core.rig.CosmeticsModule cosmetics;

    public NpcModule(City city, StableModule stables, it.adryh.scirocca.core.vip.VipModule vips,
                     it.adryh.scirocca.core.rig.CosmeticsModule cosmetics) {
        this.city = city;
        this.cosmetics = cosmetics;
        this.stables = stables;
        this.vips = vips;
        this.key = new NamespacedKey(city.plugin(), "png_id");
    }

    @Override
    public String id() {
        return "png";
    }

    @Override
    public void enable() {
        coins = new Coins(city.plugin());
        loadTypes();
        loadPlaced();
        Bukkit.getPluginManager().registerEvents(this, city.plugin());
        city.bind("png", this);
        task = Bukkit.getScheduler().runTaskTimer(city.plugin(), this::tick, 40L, 20L);
    }

    @Override
    public void disable() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        HandlerList.unregisterAll(this);
        spawned.values().forEach(Entity::remove);
        spawned.clear();
        city.unbind("png");
    }

    // ---- configurazione ----

    private void loadTypes() {
        types.clear();
        YamlConfiguration all = CitySettings.load(city.plugin(), "npc.yml").raw();
        ConfigurationSection root = all.getConfigurationSection("tipi");
        // I tipi nuovi del jar (anagrafe, stalliere...) compaiono anche se il npc.yml sul server e' una copia vecchia.
        ConfigurationSection bundled = all.getDefaults() == null ? null
                : all.getDefaults().getConfigurationSection("tipi");
        java.util.Set<String> ids = new java.util.LinkedHashSet<>();
        if (root != null) {
            ids.addAll(root.getKeys(false));
        }
        if (bundled != null) {
            ids.addAll(bundled.getKeys(false));
        }
        for (String id : ids) {
            ConfigurationSection s = root == null ? null : root.getConfigurationSection(id);
            if (s == null && bundled != null) {
                s = bundled.getConfigurationSection(id);
            }
            if (s == null) {
                continue;
            }
            List<Recipe> forge = new ArrayList<>();
            ConfigurationSection f = s.getConfigurationSection("forgia");
            if (f != null) {
                for (String name : f.getKeys(false)) {
                    ConfigurationSection r = f.getConfigurationSection(name);
                    Material result = r == null ? null : Material.matchMaterial(r.getString("oggetto", ""));
                    if (result == null) {
                        continue;
                    }
                    Map<Material, Integer> cost = new LinkedHashMap<>();
                    ConfigurationSection c = r.getConfigurationSection("costo");
                    if (c != null) {
                        for (String material : c.getKeys(false)) {
                            Material m = Material.matchMaterial(material);
                            if (m != null) {
                                cost.put(m, Math.max(1, c.getInt(material)));
                            }
                        }
                    }
                    forge.add(new Recipe(r.getString("nome", name), result, Math.max(1, r.getInt("quantita", 1)),
                            cost, Math.max(0, r.getInt("monete", 0))));
                }
            }
            List<Sale> sales = new ArrayList<>();
            ConfigurationSection v = s.getConfigurationSection("vendita");
            if (v != null) {
                for (String name : v.getKeys(false)) {
                    ConfigurationSection r = v.getConfigurationSection(name);
                    Material item = r == null ? null : Material.matchMaterial(r.getString("oggetto", ""));
                    if (item != null) {
                        sales.add(new Sale(item, Math.max(1, r.getInt("quantita", 1)), Math.max(1, r.getInt("prezzo", 1))));
                    }
                }
            }
            Withdraw withdraw = null;
            ConfigurationSection w = s.getConfigurationSection("prelievo");
            if (w != null) {
                List<Integer> amounts = new ArrayList<>();
                for (int amount : w.getIntegerList("importi")) {
                    if (amount > 0 && amounts.size() < 7) {
                        amounts.add(amount);
                    }
                }
                if (amounts.isEmpty()) {
                    amounts = List.of(1, 5, 10, 25, 50, 100);
                }
                withdraw = new Withdraw(Math.max(1, Math.round(w.getDouble("euro-per-moneta", 1.0) * 100)), amounts);
            }
            Registry registry = null;
            ConfigurationSection d = s.getConfigurationSection("documento");
            if (d != null) {
                registry = new Registry(Math.max(0, d.getLong("attesa-giorni", 7)) * 86_400_000L,
                        Money.parse(d.getString("costo-subito", "100")).orElse(10_000L));
            }
            types.put(id, new Type(id, s.getString("nome", id), s.getStringList("dialogo"), forge, sales, withdraw,
                    registry, s.getBoolean("stalla"), s.getBoolean("vip"), s.getBoolean("cosmetici")));
        }
    }

    private File file() {
        return new File(city.plugin().getDataFolder(), "png-dati.yml");
    }

    private void loadPlaced() {
        placed.clear();
        ConfigurationSection root = YamlConfiguration.loadConfiguration(file()).getConfigurationSection("png");
        if (root == null) {
            return;
        }
        for (String id : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(id);
            if (s != null) {
                placed.put(id, new Placed(id, s.getString("tipo", ""), s.getString("mondo", "world"),
                        s.getDouble("x"), s.getDouble("y"), s.getDouble("z"), (float) s.getDouble("yaw")));
            }
        }
    }

    private void savePlaced() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Placed p : placed.values()) {
            String path = "png." + p.id() + ".";
            yaml.set(path + "tipo", p.type());
            yaml.set(path + "mondo", p.world());
            yaml.set(path + "x", p.x());
            yaml.set(path + "y", p.y());
            yaml.set(path + "z", p.z());
            yaml.set(path + "yaw", p.yaw());
        }
        try {
            yaml.save(file());
        } catch (IOException exception) {
            city.plugin().getLogger().warning("Impossibile salvare png-dati.yml: " + exception.getMessage());
        }
    }

    // ---- entita' ----

    private void tick() {
        spawned.entrySet().removeIf(entry -> {
            if (!placed.containsKey(entry.getKey())) {
                entry.getValue().remove();
                return true;
            }
            return false;
        });
        for (Placed p : placed.values()) {
            Mannequin current = spawned.get(p.id());
            if (current != null && current.isValid()) {
                continue;
            }
            World world = Bukkit.getWorld(p.world());
            Type type = types.get(p.type());
            if (world == null || type == null
                    || !world.isChunkLoaded(((int) Math.floor(p.x())) >> 4, ((int) Math.floor(p.z())) >> 4)) {
                continue;
            }
            Location at = new Location(world, p.x(), p.y(), p.z(), p.yaw(), 0f);
            spawned.put(p.id(), world.spawn(at, Mannequin.class, npc -> {
                npc.setPersistent(false);
                npc.setImmovable(true);
                npc.setInvulnerable(true);
                npc.setGravity(false);
                npc.customName(SmallCapsText.of(MM.deserialize(type.name())));
                npc.setCustomNameVisible(true);
                npc.getPersistentDataContainer().set(key, PersistentDataType.STRING, p.id());
                if (SKINNED.contains(type.id()) && city.theme().iconsEnabled()) {
                    // La skin originale del mestiere (resource pack: textures/entity/npc/<tipo>.png).
                    npc.setProfile(io.papermc.paper.datacomponent.item.ResolvableProfile.resolvableProfile()
                            .skinPatch(skin -> skin.body(net.kyori.adventure.key.Key.key("scirocca",
                                    "entity/npc/" + type.id())))
                            .build());
                }
            }));
        }
    }

    private String npcId(Entity entity) {
        return entity.getPersistentDataContainer().get(key, PersistentDataType.STRING);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDamage(EntityDamageEvent event) {
        if (npcId(event.getEntity()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEntityEvent event) {
        String id = npcId(event.getRightClicked());
        if (id == null) {
            return;
        }
        event.setCancelled(true);
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Placed p = placed.get(id);
        Type type = p == null ? null : types.get(p.type());
        if (type == null) {
            return;
        }
        Player player = event.getPlayer();
        for (String line : type.dialogue()) {
            player.sendMessage(SmallCapsText.of(MM.deserialize(line)));
        }
        if (type.cosmetics() && cosmetics != null) {
            cosmetics.open(player, type.name(), true);
        } else if (type.vip()) {
            vips.openCatalog(player, type.name());
        } else if (type.stable()) {
            stables.open(player, event.getRightClicked().getLocation(), type.name());
        } else if (type.registry() != null) {
            openRegistry(player, type);
        } else if (type.withdraw() != null) {
            openBank(player, type);
        } else if (!type.forge().isEmpty()) {
            openForge(player, type);
        } else if (!type.sales().isEmpty()) {
            openShop(player, type);
        }
    }

    // ---- menu ----

    private ItemStack icon(Material material, int amount, String label, List<String> lore) {
        ItemStack item = new ItemStack(material, Math.min(64, amount));
        ItemMeta meta = item.getItemMeta();
        meta.displayName(SmallCapsText.of(MM.deserialize("<white>" + label).decoration(TextDecoration.ITALIC, false)));
        List<Component> lines = new ArrayList<>();
        for (String line : lore) {
            lines.add(SmallCapsText.of(MM.deserialize(line).decoration(TextDecoration.ITALIC, false)));
        }
        meta.lore(lines);
        item.setItemMeta(meta);
        return item;
    }

    private static String pretty(Material material) {
        return material.name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    private void openForge(Player player, Type type) {
        Menu menu = new Menu(city.theme().menuTitle("negozio", SmallCapsText.of(MM.deserialize(type.name()))));
        for (int i = 0; i < type.forge().size() && i < SLOTS.length; i++) {
            Recipe recipe = type.forge().get(i);
            List<String> lore = new ArrayList<>();
            lore.add("<gray>Materiali:");
            recipe.cost().forEach((material, amount) -> lore.add("<white> " + amount + " x " + pretty(material)));
            lore.add(recipe.fee() > 0 ? "<yellow>Lavorazione: " + vips.shopPrice(player, recipe.fee()) + " monete d'oro"
                    : "<green>Lavorazione gratuita");
            lore.add("<gold>Clic per forgiare");
            menu.button(SLOTS[i], icon(recipe.result(), recipe.amount(), recipe.label(), lore),
                    viewer -> forge(viewer, type, recipe));
        }
        menu.open(player);
    }

    private void forge(Player player, Type type, Recipe recipe) {
        var inventory = player.getInventory();
        for (Map.Entry<Material, Integer> need : recipe.cost().entrySet()) {
            if (!inventory.containsAtLeast(new ItemStack(need.getKey()), need.getValue())) {
                say(player, "<red>Ti manca: " + need.getValue() + " x " + pretty(need.getKey()) + ".");
                reopen(player, type, true);
                return;
            }
        }
        int fee = vips.shopPrice(player, recipe.fee());
        if (coins.count(inventory, false) < fee) {
            say(player, "<red>Servono " + fee + " monete d'oro per la lavorazione.");
            reopen(player, type, true);
            return;
        }
        recipe.cost().forEach((material, amount) -> inventory.removeItem(new ItemStack(material, amount)));
        if (fee > 0) {
            coins.remove(inventory, false, fee);
        }
        Coins.give(player, new ItemStack(recipe.result(), recipe.amount()));
        say(player, "<green>Forgiato: " + recipe.label() + ".");
        reopen(player, type, true);
    }

    private void openShop(Player player, Type type) {
        Menu menu = new Menu(city.theme().menuTitle("negozio", SmallCapsText.of(MM.deserialize(type.name()))));
        for (int i = 0; i < type.sales().size() && i < SLOTS.length; i++) {
            Sale sale = type.sales().get(i);
            menu.button(SLOTS[i], icon(sale.item(), sale.amount(), sale.amount() + " x " + pretty(sale.item()),
                    List.of("<yellow>Prezzo: " + vips.shopPrice(player, sale.price()) + " monete d'oro",
                            "<gold>Clic per comprare")),
                    viewer -> buy(viewer, type, sale));
        }
        menu.open(player);
    }

    private void buy(Player player, Type type, Sale sale) {
        int price = vips.shopPrice(player, sale.price());
        if (coins.count(player.getInventory(), false) < price) {
            say(player, "<red>Servono " + price + " monete d'oro.");
            reopen(player, type, false);
            return;
        }
        coins.remove(player.getInventory(), false, price);
        Coins.give(player, new ItemStack(sale.item(), sale.amount()));
        say(player, "<green>Comprato: " + sale.amount() + " x " + pretty(sale.item()) + ".");
        reopen(player, type, false);
    }

    // ---- anagrafe: il documento d'identita' ----

    private File issuedFile() {
        return new File(city.plugin().getDataFolder(), "documenti-dati.yml");
    }

    private long lastIssued(UUID uuid) {
        return YamlConfiguration.loadConfiguration(issuedFile()).getLong("rilasciato." + uuid, 0L);
    }

    private void markIssued(UUID uuid) {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(issuedFile());
        yaml.set("rilasciato." + uuid, System.currentTimeMillis());
        try {
            yaml.save(issuedFile());
        } catch (IOException exception) {
            city.plugin().getLogger().warning("Impossibile salvare documenti-dati.yml: " + exception.getMessage());
        }
    }

    private static String left(long millis) {
        long hours = Math.max(1, millis / 3_600_000L);
        return hours >= 24 ? (hours / 24) + " giorni e " + (hours % 24) + " ore" : hours + " ore";
    }

    private void openRegistry(Player player, Type type) {
        Menu menu = new Menu(city.theme().menuTitle("negozio", SmallCapsText.of(MM.deserialize(type.name()))));
        long last = lastIssued(player.getUniqueId());
        long remaining = last + type.registry().waitMillis() - System.currentTimeMillis();
        if (city.items().carries(player, Items.DOCUMENT)) {
            menu.item(13, icon(Material.BARRIER, 1, "Hai gia' il tuo documento",
                    List.of("<gray>Se lo perdi torna qui.")));
        } else if (last == 0 || remaining <= 0) {
            menu.button(13, icon(Material.PAPER, 1, "Ritira il documento",
                    List.of("<green>Gratuito", "<gold>Clic per ritirarlo")),
                    viewer -> issue(viewer, false, 0));
        } else {
            long cents = type.registry().rushCents();
            menu.button(13, icon(Material.PAPER, 1, "Ritira subito il documento",
                    List.of("<yellow>Costo: " + Money.format(cents),
                            "<gray>Oppure gratis tra " + left(remaining) + ".", "<gold>Clic per pagare e ritirarlo")),
                    viewer -> issue(viewer, true, cents));
        }
        menu.open(player);
    }

    private void issue(Player player, boolean pay, long cents) {
        player.closeInventory();
        if (city.items().carries(player, Items.DOCUMENT)) {
            say(player, "<red>Hai gia' il tuo documento.");
            return;
        }
        if (!pay) {
            giveDocument(player);
            return;
        }
        TransferRequest request = TransferRequest.of(AccountId.player(player.getUniqueId()), AccountId.TREASURY,
                cents, TransactionType.PAYMENT, "Documento d'identita'");
        city.await(player, city.bank().transfer(request), result -> {
            if (result.successful()) {
                giveDocument(player);
            } else {
                say(player, "<red>Saldo insufficiente: servono " + Money.format(cents) + ".");
            }
        });
    }

    private void giveDocument(Player player) {
        String character = it.adryh.scirocca.core.city.Identities.fullName(player.getUniqueId());
        Items.give(player, city.items().create(Items.DOCUMENT,
                city.messages().get("card-lore-owner",
                        Placeholder.unparsed("player", character != null ? character : player.getName()))));
        markIssued(player.getUniqueId());
        city.send(player, "document-issued");
    }

    // ---- banca: prelievo in monete d'oro ----

    private void openBank(Player player, Type type) {
        city.await(player, city.bank().find(AccountId.player(player.getUniqueId())), account -> {
            if (!player.isOnline()) {
                return;
            }
            if (account.isEmpty()) {
                say(player, "<red>Non hai ancora un conto in banca.");
                return;
            }
            long balance = account.get().balanceCents();
            long per = type.withdraw().centsPerCoin();
            long max = balance / per;
            Menu menu = new Menu(city.theme().menuTitle("banca", SmallCapsText.of(MM.deserialize(type.name()))));
            menu.item(4, icon(Material.PAPER, 1, "Il tuo conto",
                    List.of("<yellow>Saldo: " + Money.format(balance),
                            "<gray>1 moneta d'oro = " + Money.format(per),
                            "<gray>Le monete sono soldo nero: un fabbro le forgia in lingotti.")));
            int[] slots = {19, 20, 21, 22, 23, 24, 25};
            List<Integer> amounts = type.withdraw().amounts();
            for (int i = 0; i < amounts.size(); i++) {
                int amount = amounts.get(i);
                menu.button(slots[i], bankIcon(amount, amount > max, per),
                        viewer -> withdraw(viewer, type, amount));
            }
            if (max > 0) {
                int all = (int) Math.min(max, 2_000_000);
                menu.button(40, bankIcon(all, false, per), viewer -> withdraw(viewer, type, all));
            }
            menu.open(player);
        });
    }

    private ItemStack bankIcon(int amount, boolean tooMuch, long per) {
        return icon(tooMuch ? Material.BARRIER : Material.GOLD_NUGGET, Math.max(1, Math.min(amount, 64)),
                "Preleva " + amount + " monete d'oro",
                List.of(tooMuch ? "<red>Saldo insufficiente" : "<yellow>Costo: " + Money.format(amount * per),
                        tooMuch ? "" : "<gold>Clic per prelevare"));
    }

    private void withdraw(Player player, Type type, int amount) {
        long cents = amount * type.withdraw().centsPerCoin();
        TransferRequest request = TransferRequest.of(AccountId.player(player.getUniqueId()), AccountId.TREASURY,
                cents, TransactionType.PAYMENT, "Prelievo di " + amount + " monete d'oro");
        city.await(player, city.bank().transfer(request), result -> {
            if (result.successful()) {
                int left = amount;
                while (left > 0) {
                    int stack = Math.min(left, 64);
                    Coins.give(player, coins.coin(stack));
                    left -= stack;
                }
                say(player, "<green>Hai prelevato " + amount + " monete d'oro (" + Money.format(cents) + ").");
            } else {
                say(player, "<red>Saldo insufficiente per prelevare " + amount + " monete.");
            }
            Bukkit.getScheduler().runTask(city.plugin(), () -> {
                if (player.isOnline()) {
                    openBank(player, type);
                }
            });
        });
    }

    private void reopen(Player player, Type type, boolean forge) {
        Bukkit.getScheduler().runTask(city.plugin(), () -> {
            if (player.isOnline()) {
                if (forge) {
                    openForge(player, type);
                } else {
                    openShop(player, type);
                }
            }
        });
    }

    private void say(Player player, String text) {
        player.sendMessage(SmallCapsText.of(MM.deserialize(text)));
    }

    // ---- comandi staff ----

    private void info(CommandSender sender, String text) {
        city.send(sender, "role-info", Placeholder.unparsed("msg", text));
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
                             String @NotNull [] args) {
        if (!sender.hasPermission(City.ADMIN)) {
            city.send(sender, "no-permission");
            return true;
        }
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "tipi" -> info(sender, "Tipi: " + String.join(", ", types.keySet()));
            case "lista" -> placed.values().forEach(p -> info(sender, p.id() + " (" + p.type() + ") "
                    + Math.round(p.x()) + " " + Math.round(p.y()) + " " + Math.round(p.z())));
            case "ricarica" -> {
                spawned.values().forEach(Entity::remove);
                spawned.clear();
                loadTypes();
                loadPlaced();
                info(sender, "NPC ricaricati.");
            }
            case "crea" -> {
                if (!(sender instanceof Player player) || args.length < 2 || !types.containsKey(args[1].toLowerCase(Locale.ROOT))) {
                    info(sender, "Uso: /png crea <tipo>. Tipi: " + String.join(", ", types.keySet()));
                    return true;
                }
                String type = args[1].toLowerCase(Locale.ROOT);
                int n = 1;
                while (placed.containsKey(type + n)) {
                    n++;
                }
                Location at = player.getLocation();
                placed.put(type + n, new Placed(type + n, type, at.getWorld().getName(), at.getX(), at.getY(), at.getZ(),
                        at.getYaw()));
                savePlaced();
                tick();
                info(player, "NPC " + type + n + " piazzato.");
            }
            case "rimuovi" -> {
                if (!(sender instanceof Player player)) {
                    return true;
                }
                Placed best = null;
                double bestDistance = 25;
                for (Placed p : placed.values()) {
                    if (p.world().equals(player.getWorld().getName())) {
                        double d = player.getLocation().distanceSquared(new Location(player.getWorld(), p.x(), p.y(), p.z()));
                        if (d <= bestDistance) {
                            bestDistance = d;
                            best = p;
                        }
                    }
                }
                if (best == null) {
                    info(player, "Nessun NPC entro 5 blocchi.");
                } else {
                    placed.remove(best.id());
                    savePlaced();
                    tick();
                    info(player, "NPC " + best.id() + " rimosso.");
                }
            }
            default -> info(sender, "/png crea <tipo> | rimuovi | lista | tipi | ricarica");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias,
                                      String @NotNull [] args) {
        if (args.length == 1) {
            return City.matching(List.of("crea", "rimuovi", "lista", "tipi", "ricarica"), args[0]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("crea")) {
            return City.matching(new ArrayList<>(types.keySet()), args[1]);
        }
        return List.of();
    }
}
