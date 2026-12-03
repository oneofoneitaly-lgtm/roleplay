package it.adryh.scirocca.core.roles;

import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.city.PlayerCommand;
import it.adryh.scirocca.core.jobs.JobService;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/**
 * Le abilità dei mestieri: clero, nobiltà, artigiani, lavoratori e fuorilegge.
 * Ogni abilità funziona solo a chi ha il lavoro giusto ed è in servizio (o agli admin).
 */
public final class MestieriModule implements SciroccaModule, Listener {

    private static final List<String> COMMANDS = List.of("benedici", "scomunica", "editto", "onora", "convoca",
            "meditazione", "ripara", "inforna", "offri", "banditore", "tingi", "borseggia", "minaccia",
            "nascondi", "furia", "elemosina", "bivacco", "abilita");

    private static final Set<String> NOBLES = Set.of("re", "regina", "principe", "duca", "conte", "barone", "lord");
    private static final Set<String> COURT = Set.of("re", "regina", "principe", "duca", "conte", "barone", "lord",
            "cancelliere", "consigliere", "vescovo");
    private static final List<Material> MEALS = List.of(Material.BREAD, Material.COOKED_BEEF,
            Material.COOKED_PORKCHOP, Material.COOKED_CHICKEN, Material.COOKED_MUTTON, Material.COOKED_COD,
            Material.COOKED_SALMON, Material.BAKED_POTATO);
    private static final Set<PotionEffectType> CURSES = Set.of(PotionEffectType.POISON, PotionEffectType.WITHER,
            PotionEffectType.SLOWNESS, PotionEffectType.WEAKNESS, PotionEffectType.BLINDNESS,
            PotionEffectType.NAUSEA, PotionEffectType.HUNGER, PotionEffectType.MINING_FATIGUE);

    /** Cosa sa fare ogni lavoro: mostrato da /abilita. */
    private static final Map<String, String> HELP = Map.ofEntries(
            Map.entry("re", "/editto <testo> · /onora <nick> · /convoca <nick>"),
            Map.entry("regina", "/editto <testo> · /onora <nick> · /convoca <nick>"),
            Map.entry("principe", "/editto <testo> · /onora <nick> · /convoca <nick>"),
            Map.entry("duca", "/editto <testo> · /convoca <nick>"),
            Map.entry("conte", "/editto <testo> · /convoca <nick>"),
            Map.entry("barone", "/editto <testo> · /convoca <nick>"),
            Map.entry("lord", "/editto <testo> · /convoca <nick>"),
            Map.entry("cancelliere", "/editto <testo> · /convoca <nick>"),
            Map.entry("consigliere", "/convoca <nick>"),
            Map.entry("vescovo", "/benedici [nick] · /scomunica <nick|revoca> · /convoca <nick> · /meditazione"),
            Map.entry("sacerdote", "/benedici [nick] · /meditazione"),
            Map.entry("monaco", "/meditazione"),
            Map.entry("coltivatore", "raccolti maturi: doppio raccolto"),
            Map.entry("allevatore", "allevamento: a volte nasce un cucciolo in più"),
            Map.entry("pescatore", "pesca: a volte prendi il doppio"),
            Map.entry("cacciatore", "caccia: a volte bottino doppio"),
            Map.entry("macellaio", "animali uccisi: a volte carne doppia"),
            Map.entry("boscaiolo", "tronchi: a volte uno in più"),
            Map.entry("minatore", "minerali: a volte uno in più"),
            Map.entry("fabbro", "/ripara (serve 1 lingotto di ferro)"),
            Map.entry("armaiolo", "/ripara (serve 1 lingotto di ferro)"),
            Map.entry("fornaio", "/inforna (3 grano → 4 pane)"),
            Map.entry("oste", "/offri <nick> · /banditore <testo>"),
            Map.entry("taverniere", "/offri <nick> · /banditore <testo>"),
            Map.entry("mercante", "/banditore <testo>"),
            Map.entry("sarto", "/tingi <colore> (armatura di cuoio in mano)"),
            Map.entry("stalliere", "/destriero"),
            Map.entry("ladro", "/borseggia <nick> (accucciato, vicino)"),
            Map.entry("bandito", "/minaccia <nick>"),
            Map.entry("contrabbandiere", "/nascondi"),
            Map.entry("mercenario", "/furia"),
            Map.entry("mendicante", "/elemosina"),
            Map.entry("vagabondo", "/bivacco"));

    private final City city;
    private final JobService jobs;
    private final Random random = new Random();
    private final Map<String, Long> cooldowns = new HashMap<>();
    private final Set<UUID> excommunicated = new HashSet<>();

    public MestieriModule(City city, JobService jobs) {
        this.city = city;
        this.jobs = jobs;
    }

    @Override
    public String id() {
        return "mestieri";
    }

    @Override
    public Set<String> dependsOn() {
        return Set.of("lavori");
    }

    @Override
    public void enable() {
        Bukkit.getPluginManager().registerEvents(this, city.plugin());
        city.bind("benedici", new PlayerCommand(city, this::bless));
        city.bind("scomunica", new PlayerCommand(city, this::excommunicate));
        city.bind("editto", new PlayerCommand(city, this::edict));
        city.bind("onora", new PlayerCommand(city, this::honour));
        city.bind("convoca", new PlayerCommand(city, this::summon));
        city.bind("meditazione", new PlayerCommand(city, (player, args) -> meditate(player)));
        city.bind("ripara", new PlayerCommand(city, (player, args) -> repair(player)));
        city.bind("inforna", new PlayerCommand(city, (player, args) -> bake(player)));
        city.bind("offri", new PlayerCommand(city, this::offerMeal));
        city.bind("banditore", new PlayerCommand(city, this::crier));
        city.bind("tingi", new PlayerCommand(city, this::dye, (player, args) -> City.matching(
                Arrays.stream(DyeColor.values()).map(color -> color.name().toLowerCase(Locale.ROOT)).toList(),
                args[args.length - 1])));
        city.bind("borseggia", new PlayerCommand(city, this::pickpocket));
        city.bind("minaccia", new PlayerCommand(city, this::threaten));
        city.bind("nascondi", new PlayerCommand(city, (player, args) -> hide(player)));
        city.bind("furia", new PlayerCommand(city, (player, args) -> rage(player)));
        city.bind("elemosina", new PlayerCommand(city, (player, args) -> beg(player)));
        city.bind("bivacco", new PlayerCommand(city, (player, args) -> camp(player)));
        city.bind("abilita", new PlayerCommand(city, (player, args) -> help(player)));
    }

    @Override
    public void disable() {
        HandlerList.unregisterAll(this);
        city.unbind(COMMANDS.toArray(String[]::new));
        cooldowns.clear();
        excommunicated.clear();
    }

    // ---- aiuti ----

    /** Vero se il giocatore ha uno di questi lavori ed è in servizio (o è admin); altrimenti avvisa. */
    private boolean allowed(Player player, Set<String> ids) {
        if (player.hasPermission(City.ADMIN) || ids.stream().anyMatch(id -> jobs.isOnDuty(player, id))) {
            return true;
        }
        city.send(player, "duty-required");
        return false;
    }

    private boolean allowed(Player player, String... ids) {
        return allowed(player, Set.of(ids));
    }

    private boolean passive(Player player, String... ids) {
        return Arrays.stream(ids).anyMatch(id -> jobs.isOnDuty(player, id));
    }

    /** Vero se l'abilità è pronta; altrimenti dice quanti secondi mancano. */
    private boolean ready(Player player, String key, int seconds) {
        long now = System.currentTimeMillis();
        String id = player.getUniqueId() + key;
        Long until = cooldowns.get(id);
        if (until != null && until > now) {
            city.send(player, "role-cooldown", Placeholder.unparsed("seconds",
                    Long.toString((until - now) / 1000 + 1)));
            return false;
        }
        cooldowns.put(id, now + seconds * 1000L);
        return true;
    }

    private void tell(Player player, String text) {
        city.send(player, "role-info", Placeholder.unparsed("msg", text));
    }

    private void fail(Player player, String text) {
        city.send(player, "role-err", Placeholder.unparsed("msg", text));
    }

    private void announce(Player to, String who, String text) {
        city.send(to, "role-announce", Placeholder.unparsed("who", who), Placeholder.unparsed("msg", text));
    }

    private void give(Player player, ItemStack stack) {
        player.getInventory().addItem(stack).values()
                .forEach(rest -> player.getWorld().dropItemNaturally(player.getLocation(), rest));
    }

    private Player target(Player player, String[] args) {
        if (args.length == 0) {
            return null;
        }
        return city.onlinePlayer(player, args[0]);
    }

    private static String joined(String[] args, int from) {
        return String.join(" ", Arrays.copyOfRange(args, from, args.length));
    }

    private static void cleanse(Player player) {
        for (PotionEffect effect : List.copyOf(player.getActivePotionEffects())) {
            if (CURSES.contains(effect.getType())) {
                player.removePotionEffect(effect.getType());
            }
        }
    }

    private void help(Player player) {
        String line = HELP.get(jobs.of(player.getUniqueId()).id());
        tell(player, line == null ? "Il tuo rango non ha abilità speciali." : line);
    }

    // ---- clero ----

    private void bless(Player priest, String[] args) {
        if (!allowed(priest, "sacerdote", "vescovo")) {
            return;
        }
        Player subject = args.length == 0 ? priest : city.onlinePlayer(priest, args[0]);
        if (subject == null) {
            return;
        }
        if (!subject.equals(priest) && !City.near(priest, subject)) {
            city.send(priest, "player-too-far");
            return;
        }
        if (excommunicated.contains(subject.getUniqueId())) {
            fail(priest, subject.getName() + " è scomunicato: nessuna benedizione.");
            return;
        }
        if (!ready(priest, "benedici", 120)) {
            return;
        }
        subject.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 20 * 20, 0));
        subject.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 120 * 20, 0));
        subject.playSound(subject.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1f);
        announce(subject, priest.getName(), "ti benedice.");
        if (!subject.equals(priest)) {
            tell(priest, "Hai benedetto " + subject.getName() + ".");
        }
    }

    private void excommunicate(Player bishop, String[] args) {
        if (!allowed(bishop, "vescovo")) {
            return;
        }
        if (args.length < 2 && !(args.length == 1 && args[0].equalsIgnoreCase("revoca"))) {
            tell(bishop, "Uso: /scomunica <nick> · /scomunica revoca <nick>");
            return;
        }
        boolean revoke = args[0].equalsIgnoreCase("revoca");
        Player subject = city.onlinePlayer(bishop, revoke ? args[1] : args[0]);
        if (subject == null) {
            return;
        }
        for (Player each : Bukkit.getOnlinePlayers()) {
            announce(each, bishop.getName(), revoke
                    ? subject.getName() + " è di nuovo accolto in seno alla Chiesa."
                    : subject.getName() + " è scomunicato!");
        }
        if (revoke) {
            excommunicated.remove(subject.getUniqueId());
        } else {
            excommunicated.add(subject.getUniqueId());
        }
    }

    private void meditate(Player player) {
        if (!allowed(player, "monaco", "sacerdote", "vescovo") || !ready(player, "meditazione", 180)) {
            return;
        }
        cleanse(player);
        player.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 15 * 20, 1));
        tell(player, "Mediti in silenzio: corpo e spirito si rinfrancano.");
    }

    // ---- nobiltà e corte ----

    private void edict(Player noble, String[] args) {
        if (!allowed(noble, Set.of("re", "regina", "principe", "duca", "conte", "barone", "lord", "cancelliere"))) {
            return;
        }
        if (args.length == 0) {
            tell(noble, "Uso: /editto <testo>");
            return;
        }
        if (!ready(noble, "editto", 30)) {
            return;
        }
        for (Player each : Bukkit.getOnlinePlayers()) {
            announce(each, "Editto di " + noble.getName(), joined(args, 0));
            each.playSound(each.getLocation(), Sound.BLOCK_BELL_USE, 1f, 0.8f);
        }
    }

    private void honour(Player ruler, String[] args) {
        if (!allowed(ruler, "re", "regina", "principe")) {
            return;
        }
        Player subject = target(ruler, args);
        if (subject == null || subject.equals(ruler)) {
            tell(ruler, "Uso: /onora <nick>");
            return;
        }
        if (!ready(ruler, "onora", 60)) {
            return;
        }
        subject.addPotionEffect(new PotionEffect(PotionEffectType.HERO_OF_THE_VILLAGE, 10 * 60 * 20, 0));
        for (Player each : Bukkit.getOnlinePlayers()) {
            announce(each, ruler.getName(), "onora " + subject.getName() + " per i servigi resi al regno.");
        }
    }

    private void summon(Player noble, String[] args) {
        if (!allowed(noble, COURT)) {
            return;
        }
        Player subject = target(noble, args);
        if (subject == null) {
            tell(noble, "Uso: /convoca <nick>");
            return;
        }
        if (!ready(noble, "convoca", 20)) {
            return;
        }
        announce(subject, noble.getName(), "ti convoca a corte!");
        subject.playSound(subject.getLocation(), Sound.BLOCK_BELL_USE, 1f, 1f);
        tell(noble, subject.getName() + " è stato convocato.");
    }

    // ---- artigiani e locande ----

    private void repair(Player smith) {
        if (!allowed(smith, "fabbro", "armaiolo")) {
            return;
        }
        ItemStack held = smith.getInventory().getItemInMainHand();
        ItemMeta meta = held.getItemMeta();
        if (!(meta instanceof Damageable damageable) || held.getType().getMaxDurability() <= 0
                || damageable.getDamage() == 0) {
            fail(smith, "Tieni in mano un oggetto danneggiato.");
            return;
        }
        PlayerInventory inventory = smith.getInventory();
        if (!inventory.contains(Material.IRON_INGOT)) {
            fail(smith, "Ti serve 1 lingotto di ferro.");
            return;
        }
        if (!ready(smith, "ripara", 30)) {
            return;
        }
        inventory.removeItem(new ItemStack(Material.IRON_INGOT, 1));
        int heal = held.getType().getMaxDurability() / 2;
        damageable.setDamage(Math.max(0, damageable.getDamage() - heal));
        held.setItemMeta(damageable);
        smith.playSound(smith.getLocation(), Sound.BLOCK_ANVIL_USE, 1f, 1f);
        tell(smith, "Oggetto riparato.");
    }

    private void bake(Player baker) {
        if (!allowed(baker, "fornaio")) {
            return;
        }
        if (!baker.getInventory().containsAtLeast(new ItemStack(Material.WHEAT), 3)) {
            fail(baker, "Ti servono 3 grano.");
            return;
        }
        if (!ready(baker, "inforna", 10)) {
            return;
        }
        baker.getInventory().removeItem(new ItemStack(Material.WHEAT, 3));
        give(baker, new ItemStack(Material.BREAD, 4));
        baker.playSound(baker.getLocation(), Sound.BLOCK_FURNACE_FIRE_CRACKLE, 1f, 1f);
        tell(baker, "Hai sfornato 4 pani.");
    }

    private void offerMeal(Player host, String[] args) {
        if (!allowed(host, "oste", "taverniere")) {
            return;
        }
        Player guest = target(host, args);
        if (guest == null) {
            tell(host, "Uso: /offri <nick>");
            return;
        }
        if (!City.near(host, guest)) {
            city.send(host, "player-too-far");
            return;
        }
        Material meal = MEALS.stream().filter(item -> host.getInventory().contains(item)).findFirst().orElse(null);
        if (meal == null) {
            fail(host, "Non hai pane o carne cotta da servire.");
            return;
        }
        if (!ready(host, "offri", 10)) {
            return;
        }
        host.getInventory().removeItem(new ItemStack(meal, 1));
        guest.setFoodLevel(Math.min(20, guest.getFoodLevel() + 8));
        guest.setSaturation(Math.min(20f, guest.getSaturation() + 6f));
        guest.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 5 * 20, 0));
        announce(guest, host.getName(), "ti serve un pasto caldo.");
        tell(host, "Hai servito " + guest.getName() + ".");
    }

    private void crier(Player seller, String[] args) {
        if (!allowed(seller, "mercante", "oste", "taverniere")) {
            return;
        }
        if (args.length == 0) {
            tell(seller, "Uso: /banditore <testo>");
            return;
        }
        if (!ready(seller, "banditore", 30)) {
            return;
        }
        for (Player each : seller.getWorld().getPlayers()) {
            if (each.getLocation().distanceSquared(seller.getLocation()) <= 40 * 40) {
                announce(each, seller.getName(), joined(args, 0));
            }
        }
    }

    private void dye(Player tailor, String[] args) {
        if (!allowed(tailor, "sarto")) {
            return;
        }
        ItemStack held = tailor.getInventory().getItemInMainHand();
        if (args.length == 0 || !(held.getItemMeta() instanceof LeatherArmorMeta leather)) {
            fail(tailor, "Uso: /tingi <colore> con un'armatura di cuoio in mano.");
            return;
        }
        Color color;
        try {
            color = DyeColor.valueOf(args[0].toUpperCase(Locale.ROOT)).getColor();
        } catch (IllegalArgumentException unknown) {
            fail(tailor, "Colore sconosciuto.");
            return;
        }
        leather.setColor(color);
        held.setItemMeta(leather);
        tell(tailor, "Tessuto tinto.");
    }

    // ---- fuorilegge e vagabondi ----

    private void pickpocket(Player thief, String[] args) {
        if (!allowed(thief, "ladro")) {
            return;
        }
        Player victim = target(thief, args);
        if (victim == null || victim.equals(thief)) {
            tell(thief, "Uso: /borseggia <nick> (accucciato, vicino)");
            return;
        }
        if (!thief.isSneaking() || !City.near(thief, victim) || jobs.isPoliceOnDuty(victim)) {
            fail(thief, "Devi essere accucciato e vicino, e non puoi derubare le guardie.");
            return;
        }
        if (!ready(thief, "borseggia", 90)) {
            return;
        }
        if (random.nextInt(100) < 40) {
            fail(victim, "Senti una mano frugarti addosso!");
            fail(thief, "Ti hanno notato!");
            return;
        }
        List<Integer> slots = new java.util.ArrayList<>();
        ItemStack[] contents = victim.getInventory().getStorageContents();
        for (int slot = 0; slot < contents.length; slot++) {
            if (contents[slot] != null && !contents[slot].getType().isAir()) {
                slots.add(slot);
            }
        }
        if (slots.isEmpty()) {
            fail(thief, "Ha le tasche vuote.");
            return;
        }
        int slot = slots.get(random.nextInt(slots.size()));
        ItemStack loot = contents[slot].clone();
        loot.setAmount(1);
        victim.getInventory().removeItem(loot);
        give(thief, loot);
        tell(thief, "Hai rubato: " + loot.getType().name().toLowerCase(Locale.ROOT).replace('_', ' ') + ".");
    }

    private void threaten(Player bandit, String[] args) {
        if (!allowed(bandit, "bandito")) {
            return;
        }
        Player victim = target(bandit, args);
        if (victim == null || victim.equals(bandit) || !City.near(bandit, victim)) {
            tell(bandit, "Uso: /minaccia <nick> (vicino)");
            return;
        }
        if (!ready(bandit, "minaccia", 60)) {
            return;
        }
        victim.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 5 * 20, 1));
        announce(victim, bandit.getName(), "ti punta un coltello alla gola!");
        tell(bandit, "Hai minacciato " + victim.getName() + ".");
    }

    private void hide(Player smuggler) {
        if (!allowed(smuggler, "contrabbandiere") || !ready(smuggler, "nascondi", 180)) {
            return;
        }
        smuggler.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, 15 * 20, 0, false, false));
        tell(smuggler, "Ti confondi nell'ombra per 15 secondi.");
    }

    private void rage(Player mercenary) {
        if (!allowed(mercenary, "mercenario") || !ready(mercenary, "furia", 300)) {
            return;
        }
        mercenary.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 30 * 20, 0));
        tell(mercenary, "La furia della battaglia ti riempie per 30 secondi.");
    }

    private void beg(Player beggar) {
        if (!allowed(beggar, "mendicante") || !ready(beggar, "elemosina", 30)) {
            return;
        }
        for (Player each : beggar.getWorld().getPlayers()) {
            if (each.getLocation().distanceSquared(beggar.getLocation()) <= 15 * 15) {
                announce(each, beggar.getName(), "chiede l'elemosina: «Una moneta per un povero, buon signore!»");
            }
        }
    }

    private void camp(Player wanderer) {
        if (!allowed(wanderer, "vagabondo") || !ready(wanderer, "bivacco", 300)) {
            return;
        }
        AttributeInstance max = wanderer.getAttribute(Attribute.MAX_HEALTH);
        double limit = max == null ? 20 : max.getValue();
        wanderer.setHealth(Math.min(limit, wanderer.getHealth() + 6));
        wanderer.setFoodLevel(Math.min(20, wanderer.getFoodLevel() + 4));
        tell(wanderer, "Ti riposi accanto al fuoco da campo.");
    }

    // ---- bonus passivi ----

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();
        Material type = block.getType();
        boolean bonus = false;
        if (block.getBlockData() instanceof Ageable crop) {
            bonus = passive(player, "coltivatore") && crop.getAge() == crop.getMaximumAge();
        } else if (Tag.LOGS.isTagged(type)) {
            bonus = passive(player, "boscaiolo") && random.nextInt(100) < 25;
        } else if (type.name().endsWith("_ORE") || type == Material.ANCIENT_DEBRIS) {
            bonus = passive(player, "minatore") && random.nextInt(100) < 25;
        }
        if (bonus) {
            ItemStack tool = player.getInventory().getItemInMainHand();
            for (ItemStack drop : block.getDrops(tool, player)) {
                block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.5, 0.5), drop);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFish(PlayerFishEvent event) {
        if (event.getState() == PlayerFishEvent.State.CAUGHT_FISH && event.getCaught() instanceof Item caught
                && passive(event.getPlayer(), "pescatore") && random.nextInt(100) < 30) {
            give(event.getPlayer(), caught.getItemStack().clone());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onKill(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer != null && event.getEntity() instanceof Animals && passive(killer, "cacciatore", "macellaio")
                && random.nextInt(100) < 50) {
            List<ItemStack> copies = event.getDrops().stream().map(ItemStack::clone).toList();
            event.getDrops().addAll(copies);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreed(EntityBreedEvent event) {
        if (event.getBreeder() instanceof Player breeder && passive(breeder, "allevatore")
                && random.nextInt(100) < 30) {
            Entity extra = event.getEntity().getWorld().spawnEntity(event.getEntity().getLocation(),
                    event.getEntityType());
            if (extra instanceof org.bukkit.entity.Ageable young) {
                young.setBaby();
            }
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        String prefix = event.getPlayer().getUniqueId().toString();
        cooldowns.keySet().removeIf(key -> key.startsWith(prefix));
    }
}
