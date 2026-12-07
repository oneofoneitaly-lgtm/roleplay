package it.adryh.scirocca.core.world;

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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.AbstractHorse;
import org.bukkit.entity.Donkey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Horse;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.NotNull;

/**
 * Stalle: cavalli e asini da noleggiare (a tempo) o da comprare (per sempre).
 * Lo staff segna con {@code /stalla crea} i punti dove le cavalcature compaiono; il giocatore apre il menu
 * parlando con lo Stalliere (tipo di NPC con {@code stalla: true}, in npc.yml "stalliere-noleggio") e la cavalcatura lo aspetta al punto
 * di stalla piu' vicino a quell'NPC. Fuori dalle stalle non c'e' modo di farle comparire.
 */
public final class StableModule implements SciroccaModule, Listener, TabExecutor {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final int[] OWNED_SLOTS = {30, 31, 32, 33, 34};

    private final City city;
    private final Map<String, Stable> stables = new LinkedHashMap<>();
    /** Cavalcature comprate: giocatore -> elenco (tipo:colore:disegno). */
    private final Map<UUID, List<String>> owned = new HashMap<>();
    /** Cavalcatura fuori dalla stalla: giocatore -> animale. */
    private final Map<UUID, Active> active = new HashMap<>();

    /** La cavalcatura in uso: nome e fine del noleggio (0 = di proprieta'). Per la HUD. */
    public record Ride(String name, long endsAt) { }

    public Ride rideOf(UUID id) {
        Active a = active.get(id);
        if (a == null) {
            return null;
        }
        org.bukkit.entity.Entity horse = Bukkit.getEntity(a.horse);
        if (horse == null || !horse.isValid()) {
            return null;
        }
        net.kyori.adventure.text.Component name = horse.customName();
        String plain = name == null ? "Cavalcatura"
                : net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(name);
        return new Ride(plain, a.endsAt);
    }
    /** Animale -> giocatore, per riconoscere le cavalcature della stalla. */
    private final Map<UUID, UUID> byHorse = new HashMap<>();
    private BukkitTask ticker;

    private record Stable(String id, String name, String world, double x, double y, double z, float yaw) {
        Location location() {
            World w = Bukkit.getWorld(world);
            return w == null ? null : new Location(w, x, y, z, yaw, 0f);
        }
    }

    private static final class Active {
        final UUID horse;
        /** Quando scade il noleggio; zero se la cavalcatura e' di proprieta'. */
        final long endsAt;
        boolean warned;

        Active(UUID horse, long endsAt) {
            this.horse = horse;
            this.endsAt = endsAt;
        }
    }

    private record Mount(boolean donkey, Horse.Color color, Horse.Style style) {

        static Mount random(boolean donkey) {
            ThreadLocalRandom r = ThreadLocalRandom.current();
            Horse.Color[] colors = Horse.Color.values();
            Horse.Style[] styles = Horse.Style.values();
            return new Mount(donkey, colors[r.nextInt(colors.length)], styles[r.nextInt(styles.length)]);
        }

        static Mount decode(String text) {
            String[] part = text.split(":");
            try {
                return new Mount(part[0].equals("DONKEY"), Horse.Color.valueOf(part[1]), Horse.Style.valueOf(part[2]));
            } catch (RuntimeException exception) {
                return new Mount(false, Horse.Color.BROWN, Horse.Style.NONE);
            }
        }

        String encode() {
            return (donkey ? "DONKEY" : "HORSE") + ":" + color.name() + ":" + style.name();
        }

        String label() {
            if (donkey) {
                return "Asino";
            }
            return "Cavallo " + switch (color) {
                case WHITE -> "bianco";
                case CREAMY -> "crema";
                case CHESTNUT -> "sauro";
                case BROWN -> "baio";
                case BLACK -> "nero";
                case GRAY -> "grigio";
                case DARK_BROWN -> "morello";
            };
        }
    }

    private final it.adryh.scirocca.core.vip.VipModule vips;

    private final it.adryh.scirocca.core.rig.RigModule rigs;

    public StableModule(City city, it.adryh.scirocca.core.vip.VipModule vips, it.adryh.scirocca.core.rig.RigModule rigs) {
        this.city = city;
        this.rigs = rigs;
        this.vips = vips;
    }

    @Override
    public String id() {
        return "stalle";
    }

    @Override
    public void enable() {
        load();
        Bukkit.getPluginManager().registerEvents(this, city.plugin());
        city.bind("stalla", this);
        ticker = Bukkit.getScheduler().runTaskTimer(city.plugin(), this::tick, 20L, 20L);
    }

    @Override
    public void disable() {
        if (ticker != null) {
            ticker.cancel();
            ticker = null;
        }
        HandlerList.unregisterAll(this);
        city.unbind("stalla");
        for (Active a : new ArrayList<>(active.values())) {
            Entity entity = Bukkit.getEntity(a.horse);
            if (entity != null) {
                entity.remove();
            }
        }
        active.clear();
        byHorse.clear();
        stables.clear();
        owned.clear();
    }

    // ---- salvataggio ----

    private File file() {
        return new File(city.plugin().getDataFolder(), "stalle-dati.yml");
    }

    private void load() {
        stables.clear();
        owned.clear();
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file());
        ConfigurationSection root = yaml.getConfigurationSection("stalle");
        if (root != null) {
            for (String id : root.getKeys(false)) {
                ConfigurationSection s = root.getConfigurationSection(id);
                if (s != null) {
                    stables.put(id, new Stable(id, s.getString("nome", id), s.getString("mondo", "world"),
                            s.getDouble("x"), s.getDouble("y"), s.getDouble("z"), (float) s.getDouble("yaw")));
                }
            }
        }
        ConfigurationSection horses = yaml.getConfigurationSection("cavalcature");
        if (horses != null) {
            for (String key : horses.getKeys(false)) {
                try {
                    owned.put(UUID.fromString(key), new ArrayList<>(horses.getStringList(key)));
                } catch (IllegalArgumentException ignored) {
                    // chiave non valida: la salto
                }
            }
        }
    }

    private void save() {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Stable s : stables.values()) {
            String p = "stalle." + s.id() + ".";
            yaml.set(p + "nome", s.name());
            yaml.set(p + "mondo", s.world());
            yaml.set(p + "x", s.x());
            yaml.set(p + "y", s.y());
            yaml.set(p + "z", s.z());
            yaml.set(p + "yaw", s.yaw());
        }
        for (Map.Entry<UUID, List<String>> e : owned.entrySet()) {
            if (!e.getValue().isEmpty()) {
                yaml.set("cavalcature." + e.getKey(), e.getValue());
            }
        }
        try {
            yaml.save(file());
        } catch (IOException exception) {
            city.plugin().getLogger().warning("Impossibile salvare stalle-dati.yml: " + exception.getMessage());
        }
    }

    // ---- impostazioni ----

    private long rentCents(Player player, boolean donkey) {
        return vips.discounted(player,
                city.settings().cents(donkey ? "stalle.asino-noleggio" : "stalle.cavallo-noleggio"));
    }

    private long buyCents(Player player, boolean donkey) {
        return vips.discounted(player,
                city.settings().cents(donkey ? "stalle.asino-acquisto" : "stalle.cavallo-acquisto"));
    }

    private int rentMinutes() {
        return Math.max(1, city.settings().number("stalle.noleggio-minuti"));
    }

    private int maxOwned(Player player) {
        return Math.max(1, Math.min(OWNED_SLOTS.length,
                city.settings().number("stalle.max-posseduti") + vips.mounts(player)));
    }

    // ---- stalle ----

    /** La stalla piu' vicina al punto (stesso mondo, entro il raggio), oppure null. */
    private Stable nearest(Location from) {
        double radius = Math.max(5, city.settings().number("stalle.raggio"));
        Stable best = null;
        double bestDistance = radius * radius;
        for (Stable s : stables.values()) {
            if (from.getWorld() == null || !from.getWorld().getName().equals(s.world())) {
                continue;
            }
            double dx = s.x() - from.getX();
            double dy = s.y() - from.getY();
            double dz = s.z() - from.getZ();
            double d = dx * dx + dy * dy + dz * dz;
            if (d <= bestDistance) {
                best = s;
                bestDistance = d;
            }
        }
        return best;
    }

    // ---- menu ----

    private ItemStack icon(Material material, String label, List<String> lore) {
        ItemStack item = new ItemStack(material);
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

    private void info(CommandSender to, String text) {
        city.send(to, "role-info", Placeholder.unparsed("msg", text));
    }

    private void error(CommandSender to, String text) {
        city.send(to, "role-err", Placeholder.unparsed("msg", text));
    }

    /** Apre il menu della stalla: {@code npc} e' il punto in cui sta lo Stalliere. */
    public void open(Player player, Location npc, String title) {
        try {
            openMenu(player, npc, title);
        } catch (Throwable exception) {
            city.plugin().getLogger().log(java.util.logging.Level.SEVERE, "Menu della stalla non aperto", exception);
            error(player, "Menu della stalla non aperto: " + exception);
        }
    }

    private void openMenu(Player player, Location npc, String title) {
        Stable stable = nearest(npc);
        if (stable == null) {
            error(player, "Qui la stalla non e' ancora pronta: avvisa lo staff.");
            return;
        }
        Menu menu = new Menu(city.theme().menuTitle("negozio", SmallCapsText.of(MM.deserialize(title))));
        UUID id = player.getUniqueId();
        Active out = live(id);
        if (out != null) {
            String when = out.endsAt == 0 ? "<gray>E' tua: non scade."
                    : "<gray>Il noleggio scade tra " + minutesLeft(out) + ".";
            menu.item(4, icon(Material.PAPER, "Hai gia' una cavalcatura", List.of(when,
                    "<gray>Riponila per poterne chiamare un'altra.")));
            menu.button(22, icon(Material.BARRIER, "Riponi la cavalcatura", List.of("<gold>Clic per riporla")),
                    viewer -> {
                        viewer.closeInventory();
                        release(viewer.getUniqueId());
                        info(viewer, "Hai riportato la cavalcatura alla stalla.");
                    });
            menu.open(player);
            return;
        }
        menu.item(4, icon(Material.PAPER, "Stalla " + stable.name(), List.of(
                "<gray>La cavalcatura ti aspetta qui:",
                "<white>" + stable.name())));

        menu.item(10, icon(Material.CLOCK, "Noleggio", List.of("<gray>Dura " + rentMinutes() + " minuti,",
                "<gray>poi torna alla stalla.")));
        menu.button(12, icon(Material.HORSE_SPAWN_EGG, "Noleggia un cavallo", List.of(
                "<yellow>Costo: " + Money.format(rentCents(player, false)), "<gold>Clic per noleggiarlo")),
                viewer -> rent(viewer, npc, false));
        menu.button(14, icon(Material.DONKEY_SPAWN_EGG, "Noleggia un asino", List.of(
                "<yellow>Costo: " + Money.format(rentCents(player, true)), "<gold>Clic per noleggiarlo")),
                viewer -> rent(viewer, npc, true));

        List<String> mine = owned.getOrDefault(id, List.of());
        boolean full = mine.size() >= maxOwned(player);
        menu.item(19, icon(Material.GOLD_INGOT, "Acquisto", List.of("<gray>Resta tuo per sempre.",
                "<gray>Ne puoi avere " + maxOwned(player) + ".")));
        menu.button(21, buyIcon(player, false, full), viewer -> buy(viewer, npc, false));
        menu.button(23, buyIcon(player, true, full), viewer -> buy(viewer, npc, true));

        menu.item(28, icon(Material.SADDLE, "Le tue cavalcature", List.of("<gray>Clic per chiamarle,",
                "<gray>sono gratis.")));
        for (int i = 0; i < mine.size() && i < OWNED_SLOTS.length; i++) {
            Mount mount = Mount.decode(mine.get(i));
            int index = i;
            menu.button(OWNED_SLOTS[i], icon(mount.donkey() ? Material.DONKEY_SPAWN_EGG : Material.HORSE_SPAWN_EGG,
                    mount.label(), List.of("<gold>Clic per chiamarlo")),
                    viewer -> summonOwned(viewer, npc, index));
        }
        menu.open(player);
    }

    private ItemStack buyIcon(Player player, boolean donkey, boolean full) {
        String what = donkey ? "un asino" : "un cavallo";
        if (full) {
            return icon(Material.BARRIER, "Compra " + what, List.of("<red>Hai gia' il massimo di cavalcature."));
        }
        return icon(donkey ? Material.DONKEY_SPAWN_EGG : Material.HORSE_SPAWN_EGG, "Compra " + what,
                List.of("<yellow>Costo: " + Money.format(buyCents(player, donkey)), "<gold>Clic per comprarlo"));
    }

    private String minutesLeft(Active a) {
        long minutes = Math.max(1, (a.endsAt - System.currentTimeMillis() + 59_999L) / 60_000L);
        return minutes + (minutes == 1 ? " minuto" : " minuti");
    }

    // ---- azioni ----

    private void pay(Player player, long cents, String reason, Runnable onSuccess) {
        player.closeInventory();
        TransferRequest request = TransferRequest.of(AccountId.player(player.getUniqueId()), AccountId.TREASURY,
                cents, TransactionType.PAYMENT, reason);
        city.await(player, city.bank().transfer(request), result -> {
            if (!player.isOnline()) {
                return;
            }
            if (result.successful()) {
                onSuccess.run();
            } else {
                error(player, "Saldo insufficiente: servono " + Money.format(cents) + ".");
            }
        });
    }

    private void rent(Player player, Location npc, boolean donkey) {
        if (live(player.getUniqueId()) != null) {
            player.closeInventory();
            error(player, "Hai gia' una cavalcatura: riponila prima.");
            return;
        }
        Stable stable = nearest(npc);
        if (stable == null || stable.location() == null) {
            player.closeInventory();
            error(player, "La stalla non e' disponibile.");
            return;
        }
        Mount mount = Mount.random(donkey);
        pay(player, rentCents(player, donkey), "Noleggio " + (donkey ? "asino" : "cavallo"), () -> {
            long ends = System.currentTimeMillis() + rentMinutes() * 60_000L;
            if (bring(player, stable, mount, ends)) {
                info(player, (donkey ? "L'asino" : "Il cavallo") + " ti aspetta alla stalla " + stable.name()
                        + ". Il noleggio dura " + rentMinutes() + " minuti.");
            }
        });
    }

    private void buy(Player player, Location npc, boolean donkey) {
        UUID id = player.getUniqueId();
        if (owned.getOrDefault(id, List.of()).size() >= maxOwned(player)) {
            player.closeInventory();
            error(player, "Hai gia' il massimo di cavalcature.");
            return;
        }
        Mount mount = Mount.random(donkey);
        pay(player, buyCents(player, donkey), "Acquisto " + (donkey ? "asino" : "cavallo"), () -> {
            List<String> mine = owned.computeIfAbsent(id, k -> new ArrayList<>());
            mine.add(mount.encode());
            save();
            info(player, "Hai comprato: " + mount.label() + ". Torna alla stalla per chiamarlo quando vuoi.");
        });
    }

    private void summonOwned(Player player, Location npc, int index) {
        player.closeInventory();
        List<String> mine = owned.getOrDefault(player.getUniqueId(), List.of());
        Stable stable = nearest(npc);
        if (index >= mine.size() || stable == null || stable.location() == null) {
            error(player, "La stalla non e' disponibile.");
            return;
        }
        if (live(player.getUniqueId()) != null) {
            error(player, "Hai gia' una cavalcatura: riponila prima.");
            return;
        }
        Mount mount = Mount.decode(mine.get(index));
        if (bring(player, stable, mount, 0L)) {
            info(player, mount.label() + " ti aspetta alla stalla " + stable.name() + ".");
        }
    }

    /** Fa comparire la cavalcatura alla stalla. */
    private boolean bring(Player player, Stable stable, Mount mount, long endsAt) {
        Location at = stable.location();
        if (at == null || at.getWorld() == null) {
            error(player, "La stalla non e' disponibile.");
            return false;
        }
        release(player.getUniqueId());
        double baseSpeed = city.settings().raw().getDouble(mount.donkey() ? "stalle.velocita-asino" : "stalle.velocita-cavallo",
                mount.donkey() ? 0.17 : 0.24);
        double jump = city.settings().raw().getDouble(mount.donkey() ? "stalle.salto-asino" : "stalle.salto-cavallo",
                mount.donkey() ? 0.5 : 0.7);
        double speed = baseSpeed * vips.speedFactor(player);
        AbstractHorse horse;
        if (mount.donkey()) {
            horse = at.getWorld().spawn(at, Donkey.class, d -> prepare(d, player, mount, speed, jump));
        } else {
            horse = at.getWorld().spawn(at, Horse.class, h -> {
                h.setColor(mount.color());
                h.setStyle(mount.style());
                prepare(h, player, mount, speed, jump);
            });
        }
        vips.tierOf(player).ifPresent(tier -> dress(horse, mount, tier));
        active.put(player.getUniqueId(), new Active(horse.getUniqueId(), endsAt));
        byHorse.put(horse.getUniqueId(), player.getUniqueId());
        return true;
    }

    /** Solo estetica: nome nel colore del grado e, per i cavalli, una bardatura di cuoio dello stesso colore. */
    private void dress(AbstractHorse horse, Mount mount, it.adryh.scirocca.core.vip.VipModule.Tier tier) {
        horse.customName(MM.deserialize("<" + tier.color() + ">" + mount.label()));
        // Cavallo 3D animato del grado: la cavalcatura vera resta invisibile (serve per la sella e il movimento).
        var raw = city.settings().raw();
        boolean model = !raw.contains("stalle.cavalli-3d") || raw.getBoolean("stalle.cavalli-3d");
        if (model && rigs.attach(horse, it.adryh.scirocca.core.rig.RigModule.Kind.HORSE, "cavallo", tier.id())) {
            horse.setInvisible(true);
            hideSaddle(horse);
            return;
        }
        if (horse instanceof Horse h) {
            ItemStack armor = new ItemStack(Material.LEATHER_HORSE_ARMOR);
            org.bukkit.inventory.meta.LeatherArmorMeta meta = (org.bukkit.inventory.meta.LeatherArmorMeta) armor.getItemMeta();
            meta.setColor(org.bukkit.Color.fromRGB(Integer.parseInt(tier.color().substring(1), 16)));
            armor.setItemMeta(meta);
            h.getInventory().setArmor(armor);
        }
    }

    /** Sella con l'aspetto trasparente (resource pack), cosi' non copre il modello 3D. */
    private void hideSaddle(AbstractHorse horse) {
        try {
            ItemStack saddle = new ItemStack(Material.SADDLE);
            ItemMeta meta = saddle.getItemMeta();
            var equippable = meta.getEquippable();
            equippable.setSlot(org.bukkit.inventory.EquipmentSlot.SADDLE);
            equippable.setModel(new org.bukkit.NamespacedKey("scirocca", "trasparente"));
            meta.setEquippable(equippable);
            saddle.setItemMeta(meta);
            horse.getInventory().setSaddle(saddle);
        } catch (RuntimeException exception) {
            city.plugin().getLogger().warning("Sella trasparente non applicata: " + exception);
        }
    }

    private void prepare(AbstractHorse horse, Player owner, Mount mount, double speed, double jump) {
        horse.setAdult();
        horse.setTamed(true);
        horse.setOwner(owner);
        // Non si salva col mondo: se il chunk si scarica, la cavalcatura sparisce e basta.
        horse.setPersistent(false);
        horse.getInventory().setSaddle(new ItemStack(Material.SADDLE));
        horse.customName(MM.deserialize("<gold>" + mount.label()));
        horse.setCustomNameVisible(false);
        AttributeInstance movement = horse.getAttribute(Attribute.MOVEMENT_SPEED);
        if (movement != null) {
            movement.setBaseValue(speed);
        }
        AttributeInstance jumping = horse.getAttribute(Attribute.JUMP_STRENGTH);
        if (jumping != null) {
            jumping.setBaseValue(jump);
        }
    }

    /** La cavalcatura del giocatore se esiste ancora; altrimenti pulisce il registro. */
    private Active live(UUID player) {
        Active a = active.get(player);
        if (a == null) {
            return null;
        }
        Entity entity = Bukkit.getEntity(a.horse);
        if (entity == null || entity.isDead()) {
            forget(player);
            return null;
        }
        return a;
    }

    private void forget(UUID player) {
        Active a = active.remove(player);
        if (a != null) {
            byHorse.remove(a.horse);
        }
    }

    /** Toglie la cavalcatura del giocatore dal mondo. */
    private void release(UUID player) {
        Active a = active.get(player);
        if (a == null) {
            return;
        }
        Entity entity = Bukkit.getEntity(a.horse);
        if (entity != null) {
            entity.remove();
        }
        forget(player);
    }

    private void tick() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, Active> e : new ArrayList<>(active.entrySet())) {
            UUID id = e.getKey();
            Active a = e.getValue();
            Entity entity = Bukkit.getEntity(a.horse);
            if (entity == null || entity.isDead()) {
                forget(id);
                continue;
            }
            if (a.endsAt == 0) {
                continue;
            }
            Player player = Bukkit.getPlayer(id);
            if (now >= a.endsAt) {
                release(id);
                if (player != null) {
                    info(player, "Il noleggio e' finito: la cavalcatura e' tornata alla stalla.");
                }
            } else if (!a.warned && a.endsAt - now <= 60_000L) {
                a.warned = true;
                if (player != null) {
                    info(player, "Il noleggio scade tra un minuto.");
                }
            }
        }
    }

    // ---- eventi ----

    @EventHandler
    public void onMount(EntityMountEvent event) {
        UUID owner = byHorse.get(event.getMount().getUniqueId());
        if (owner != null && event.getEntity() instanceof Player player && !player.getUniqueId().equals(owner)
                && !player.hasPermission(City.ADMIN)) {
            event.setCancelled(true);
            error(player, "Questa cavalcatura non e' tua.");
        }
    }

    /** Niente inventario del cavallo: non si puo' togliere la sella ne' caricarlo. */
    @EventHandler
    public void onInventory(InventoryOpenEvent event) {
        if (event.getInventory().getHolder() instanceof Entity entity && byHorse.containsKey(entity.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onDeath(EntityDeathEvent event) {
        UUID owner = byHorse.get(event.getEntity().getUniqueId());
        if (owner != null) {
            event.getDrops().clear();
            event.setDroppedExp(0);
            forget(owner);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        release(event.getPlayer().getUniqueId());
    }

    // ---- comandi staff ----

    private static String slug(String name) {
        return name.toLowerCase(Locale.ROOT).trim().replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
    }

    private static String join(String[] args, int from) {
        return String.join(" ", java.util.Arrays.copyOfRange(args, from, args.length)).trim();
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
            case "crea" -> {
                if (!(sender instanceof Player player)) {
                    error(sender, "Solo in gioco.");
                    return true;
                }
                String name = join(args, 1);
                String id = slug(name);
                if (id.isEmpty()) {
                    error(sender, "Uso: /stalla crea <nome>  (mettiti dove devono comparire le cavalcature)");
                    return true;
                }
                Location at = player.getLocation();
                stables.put(id, new Stable(id, name, at.getWorld().getName(), at.getX(), at.getY(), at.getZ(),
                        at.getYaw()));
                save();
                info(sender, "Stalla '" + name + "' creata qui. Metti uno stalliere-noleggio vicino (/png crea stalliere-noleggio): "
                        + "vale per le stalle entro " + city.settings().number("stalle.raggio") + " blocchi.");
            }
            case "elimina" -> {
                Stable removed = stables.remove(slug(join(args, 1)));
                if (removed == null) {
                    error(sender, "Non esiste una stalla con quel nome. Vedi /stalla lista");
                } else {
                    save();
                    info(sender, "Stalla '" + removed.name() + "' eliminata.");
                }
            }
            case "lista" -> {
                if (stables.isEmpty()) {
                    info(sender, "Nessuna stalla. Creane una con /stalla crea <nome>");
                }
                for (Stable s : stables.values()) {
                    info(sender, s.name() + " (" + s.id() + ") - " + s.world() + " " + Math.round(s.x()) + " "
                            + Math.round(s.y()) + " " + Math.round(s.z()));
                }
            }
            case "vai" -> {
                Stable s = stables.get(slug(join(args, 1)));
                if (!(sender instanceof Player player)) {
                    error(sender, "Solo in gioco.");
                } else if (s == null || s.location() == null) {
                    error(sender, "Non esiste una stalla con quel nome. Vedi /stalla lista");
                } else {
                    player.teleport(s.location());
                }
            }
            default -> info(sender, "Uso: /stalla crea <nome> | elimina <nome> | lista | vai <nome>");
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
            return City.matching(List.of("crea", "elimina", "lista", "vai"), args[0]);
        }
        if (args.length == 2 && List.of("elimina", "vai").contains(args[0].toLowerCase(Locale.ROOT))) {
            return City.matching(new ArrayList<>(stables.keySet()), args[1]);
        }
        return List.of();
    }
}
