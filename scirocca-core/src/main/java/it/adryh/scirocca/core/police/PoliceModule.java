package it.adryh.scirocca.core.police;

import it.adryh.scirocca.api.bank.AccountId;
import it.adryh.scirocca.api.bank.Money;
import it.adryh.scirocca.api.bank.TransactionType;
import it.adryh.scirocca.api.bank.TransferRequest;
import it.adryh.scirocca.api.interaction.InspectionCard;
import it.adryh.scirocca.api.interaction.InspectionProvider;
import it.adryh.scirocca.api.interaction.InspectionTarget;
import it.adryh.scirocca.api.interaction.MenuContext;
import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.city.Items;
import it.adryh.scirocca.core.city.Places;
import it.adryh.scirocca.core.city.PlayerCommand;
import it.adryh.scirocca.core.city.Weapons;
import it.adryh.scirocca.core.jobs.JobService;
import it.adryh.scirocca.core.jobs.Restraints;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Horse;
import org.bukkit.entity.Player;
import org.bukkit.Material;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.scheduler.BukkitTask;

/** Manette, perquisizioni, multe, prigione e armeria di servizio. */
public final class PoliceModule implements SciroccaModule, Listener, InspectionProvider {

    private static final String PROVIDER_ID = "scirocca:police";
    private static final long CUFF_COOLDOWN_MILLIS = 1000;
    private static final int FRISK_LINES = 8;

    private final City city;
    private final JobService jobs;
    private final Restraints restraints;
    private final Places places;
    /** Ammanettati con l'istante in cui le manette si aprono da sole. */
    private final Map<UUID, Long> cuffedUntil = new HashMap<>();
    /** Detenuti connessi con l'istante di scarcerazione. */
    private final Map<UUID, Long> jailedUntil = new HashMap<>();

    /** Millisecondi che mancano alla fine della pena; 0 se non e' in prigione (per la HUD). */
    public long jailLeftMillis(UUID id) {
        Long until = jailedUntil.get(id);
        return until == null ? 0 : Math.max(0, until - System.currentTimeMillis());
    }
    private final Map<UUID, Long> lastCuff = new HashMap<>();
    private final Map<UUID, Long> lastArmory = new HashMap<>();
    private final Map<UUID, Long> pilloryUntil = new HashMap<>();
    private final Map<UUID, Horse> steeds = new HashMap<>();
    private BukkitTask ticker;

    public PoliceModule(City city, JobService jobs, Restraints restraints, Places places) {
        this.city = city;
        this.jobs = jobs;
        this.restraints = restraints;
        this.places = places;
    }

    @Override
    public String id() {
        return "polizia";
    }

    @Override
    public Set<String> dependsOn() {
        return Set.of("lavori");
    }

    @Override
    public void enable() {
        Bukkit.getPluginManager().registerEvents(this, city.plugin());
        city.interactions().registerProvider(PROVIDER_ID, 90, this);
        city.bind("multa", new PlayerCommand(city, this::fineCommand));
        city.bind("arresta", new PlayerCommand(city, this::arrest));
        city.bind("rilascia", new PlayerCommand(city, this::releaseCommand));
        city.bind("sentenza", new PlayerCommand(city, this::sentenceCommand));
        city.bind("detenuti", new PlayerCommand(city, (player, args) -> detainees(player)));
        city.bind("gogna", new PlayerCommand(city, this::pilloryCommand));
        city.bind("ordine", new PlayerCommand(city, this::orderCommand));
        city.bind("destriero", new PlayerCommand(city, (player, args) -> steed(player)));
        city.bind("prigione", new PlayerCommand(city, this::jailSetup,
                (player, args) -> args.length == 1
                        ? City.matching(List.of("imposta", "uscita"), args[0]) : List.of()));
        city.bind("armeria", new PlayerCommand(city, this::armory,
                (player, args) -> args.length == 1 ? City.matching(
                        Weapons.offers(city, "armi.polizia").stream().map(Weapons.Offer::weapon).toList(),
                        args[0]) : List.of()));
        ticker = Bukkit.getScheduler().runTaskTimer(city.plugin(), this::tick, 20, 20);
        Bukkit.getOnlinePlayers().forEach(this::loadSentence);
    }

    @Override
    public void disable() {
        if (ticker != null) {
            ticker.cancel();
            ticker = null;
        }
        HandlerList.unregisterAll(this);
        city.interactions().unregisterProvider(PROVIDER_ID);
        city.unbind("multa", "arresta", "rilascia", "prigione", "armeria", "sentenza", "detenuti", "gogna",
                "ordine", "destriero");
        steeds.values().forEach(Horse::remove);
        steeds.clear();
        pilloryUntil.clear();
        for (UUID uuid : Set.copyOf(cuffedUntil.keySet())) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                restraints.remove(player, Restraints.Kind.CUFFED);
            }
        }
        cuffedUntil.clear();
        // Le pene restano nel database e vengono ricaricate al prossimo avvio.
        jailedUntil.clear();
    }

    private boolean onDuty(Player player) {
        return jobs.isPoliceOnDuty(player);
    }

    /** Controlli comuni a ogni azione di polizia fatta di persona. */
    private boolean canActOn(Player officer, Player subject) {
        if (!onDuty(officer) || restraints.isRestrained(officer)) {
            city.send(officer, "duty-required");
            return false;
        }
        if (subject.equals(officer) || !City.near(officer, subject)) {
            city.send(officer, "target-too-far");
            return false;
        }
        return true;
    }

    // ---- manette ----

    private void toggleCuffs(Player officer, Player subject) {
        if (!canActOn(officer, subject)) {
            return;
        }
        if (!city.items().carries(officer, Items.HANDCUFFS)) {
            city.send(officer, "cuffs-missing");
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastCuff.getOrDefault(officer.getUniqueId(), 0L) < CUFF_COOLDOWN_MILLIS) {
            return;
        }
        lastCuff.put(officer.getUniqueId(), now);
        if (restraints.has(subject, Restraints.Kind.CUFFED)) {
            uncuff(subject);
            city.send(officer, "cuffs-off-officer", Placeholder.unparsed("player", subject.getName()));
        } else {
            long minutes = Math.max(1, city.settings().number("polizia.manette-massimo-minuti"));
            cuffedUntil.put(subject.getUniqueId(), now + minutes * 60_000);
            restraints.add(subject, Restraints.Kind.CUFFED);
            city.send(subject, "cuffs-on", Placeholder.unparsed("player", officer.getName()));
            city.send(officer, "cuffs-on-officer", Placeholder.unparsed("player", subject.getName()));
        }
        subject.getWorld().playSound(subject.getLocation(), "minecraft:block.chain.place", 1f, 1.2f);
    }

    private void uncuff(Player subject) {
        cuffedUntil.remove(subject.getUniqueId());
        restraints.remove(subject, Restraints.Kind.CUFFED);
        city.send(subject, "cuffs-off");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onUseCuffs(PlayerInteractEntityEvent event) {
        Player officer = event.getPlayer();
        if (event.getHand() == EquipmentSlot.HAND
                && event.getRightClicked() instanceof Player subject
                && city.items().is(officer.getInventory().getItemInMainHand(), Items.HANDCUFFS)) {
            event.setCancelled(true);
            toggleCuffs(officer, subject);
        }
    }

    // ---- menu sulle persone ----

    @Override
    public void contribute(Player viewer, InspectionTarget target, InspectionCard.Builder card) {
        if (!(target instanceof InspectionTarget.OfEntity(var entity))
                || !(entity instanceof Player subject) || subject.equals(viewer) || !onDuty(viewer)) {
            return;
        }
        boolean cuffed = restraints.has(subject, Restraints.Kind.CUFFED);
        card.action(city.messages().get(cuffed ? "menu-uncuff" : "menu-cuff"), menu -> {
            menu.close();
            toggleCuffs(viewer, subject);
        });
        if (cuffed) {
            card.action(city.messages().get("menu-frisk"), menu -> frisk(menu, subject));
        }
        card.action(city.messages().get("menu-fine"), menu -> showFines(menu, subject));
    }

    private void frisk(MenuContext menu, Player subject) {
        Player officer = menu.viewer();
        if (!canActOn(officer, subject) || !restraints.has(subject, Restraints.Kind.CUFFED)) {
            menu.close();
            return;
        }
        // Oggetti uguali sommati, con il nome che il giocatore vede.
        Map<Component, Integer> found = new LinkedHashMap<>();
        for (ItemStack item : subject.getInventory().getContents()) {
            if (item == null || item.getType().isAir()) {
                continue;
            }
            ItemMeta meta = item.getItemMeta();
            Component name = meta != null && meta.hasDisplayName()
                    ? meta.displayName() : Component.translatable(item.getType().translationKey());
            found.merge(name, item.getAmount(), Integer::sum);
        }
        InspectionCard.Builder card = InspectionCard.builder().title(city.messages().get("frisk-title",
                Placeholder.unparsed("player", subject.getName())));
        if (found.isEmpty()) {
            card.line(city.messages().get("frisk-empty"));
        }
        found.entrySet().stream().limit(FRISK_LINES).forEach(entry -> card.line(
                city.messages().get("frisk-line",
                        Placeholder.component("item", entry.getKey()),
                        Placeholder.unparsed("amount", Integer.toString(entry.getValue())))));
        if (found.size() > FRISK_LINES) {
            card.line(city.messages().get("frisk-more",
                    Placeholder.unparsed("amount", Integer.toString(found.size() - FRISK_LINES))));
            // L'elenco completo arriva in chat.
            found.forEach((name, amount) -> officer.sendMessage(city.messages().chat("frisk-line",
                    Placeholder.component("item", name),
                    Placeholder.unparsed("amount", Integer.toString(amount)))));
        }
        menu.show(card.build());
        city.send(subject, "frisk-warning", Placeholder.unparsed("player", officer.getName()));
    }

    // ---- multe ----

    private void showFines(MenuContext menu, Player subject) {
        InspectionCard.Builder card = InspectionCard.builder()
                .title(city.messages().get("fine-title", Placeholder.unparsed("player", subject.getName())))
                .line(city.messages().get("pay-choose"));
        city.settings().raw().getStringList("polizia.multe-rapide").stream()
                .map(Money::parse)
                .filter(amount -> amount.isPresent() && amount.getAsLong() > 0)
                .mapToLong(OptionalLong::getAsLong)
                .limit(InspectionCard.MAX_ACTIONS)
                .forEach(cents -> card.action(
                        city.messages().get("menu-amount", Placeholder.unparsed("amount", Money.format(cents))),
                        context -> {
                            context.close();
                            fine(context.viewer(), subject, cents, "Multa");
                        }));
        menu.show(card.build());
    }

    private void fineCommand(Player officer, String[] args) {
        OptionalLong amount = args.length < 2 ? OptionalLong.empty() : Money.parse(args[1]);
        if (amount.isEmpty() || amount.getAsLong() <= 0 || args.length < 3) {
            city.send(officer, "fine-usage");
            return;
        }
        Player subject = city.onlinePlayer(officer, args[0]);
        if (subject != null) {
            fine(officer, subject, amount.getAsLong(),
                    String.join(" ", Arrays.copyOfRange(args, 2, args.length)));
        }
    }

    private void fine(Player officer, Player subject, long cents, String reason) {
        if (!canActOn(officer, subject)) {
            return;
        }
        long maximum = city.settings().cents("polizia.multa-massima");
        if (cents > maximum) {
            city.send(officer, "bank-over-limit", Placeholder.unparsed("limit", Money.format(maximum)));
            return;
        }
        TransferRequest request = TransferRequest.of(AccountId.player(subject.getUniqueId()),
                AccountId.TREASURY, cents, TransactionType.FINE,
                reason + " (agente " + officer.getName() + ")");
        city.await(officer, city.bank().transfer(request), result -> {
            if (!result.successful()) {
                city.send(officer, "fine-failed", Placeholder.unparsed("player", subject.getName()));
                return;
            }
            city.send(officer, "fine-done", Placeholder.unparsed("player", subject.getName()),
                    Placeholder.unparsed("amount", Money.format(cents)));
            city.send(subject, "fine-received", Placeholder.unparsed("amount", Money.format(cents)),
                    Placeholder.unparsed("reason", reason));
        });
    }

    // ---- prigione ----

    private void jailSetup(Player player, String[] args) {
        if (!player.hasPermission(City.ADMIN)) {
            city.send(player, "no-permission");
            return;
        }
        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "imposta" -> {
                places.set(Places.JAIL, player.getLocation());
                city.send(player, "place-saved", Placeholder.unparsed("place", "prigione"));
            }
            case "uscita" -> {
                places.set(Places.JAIL_EXIT, player.getLocation());
                city.send(player, "place-saved", Placeholder.unparsed("place", "uscita"));
            }
            default -> city.send(player, "jail-usage");
        }
    }

    private void arrest(Player officer, String[] args) {
        int minutes = 0;
        if (args.length >= 2 && args[1].matches("\\d{1,4}")) {
            minutes = Integer.parseInt(args[1]);
        }
        int maximum = city.settings().number("polizia.arresto-massimo-minuti");
        if (minutes < 1 || minutes > maximum) {
            city.send(officer, "arrest-usage", Placeholder.unparsed("limit", Integer.toString(maximum)));
            return;
        }
        Player subject = city.onlinePlayer(officer, args[0]);
        if (subject == null || !canActOn(officer, subject)) {
            return;
        }
        if (!restraints.has(subject, Restraints.Kind.CUFFED)) {
            city.send(officer, "arrest-needs-cuffs");
            return;
        }
        imprison(officer, subject, minutes, args.length > 2
                ? String.join(" ", Arrays.copyOfRange(args, 2, args.length)) : "Nessuna causale");
    }

    /** Mette in cella: usato dall'arresto delle guardie e dalla sentenza del giudice. */
    private void imprison(Player officer, Player subject, int minutes, String reason) {
        Location jail = places.get(Places.JAIL).orElse(null);
        if (jail == null || places.get(Places.JAIL_EXIT).isEmpty()) {
            city.send(officer, "jail-not-set");
            return;
        }
        long releaseAt = System.currentTimeMillis() + minutes * 60_000L;
        String duration = Integer.toString(minutes);
        city.await(officer, city.database().transaction(connection ->
                city.repository().saveSentence(connection, subject.getUniqueId(), releaseAt)), ignored -> {
            // Se intanto si è disconnesso, la pena parte al rientro.
            if (subject.isOnline()) {
                uncuff(subject);
                jailedUntil.put(subject.getUniqueId(), releaseAt);
                subject.teleport(jail);
                city.send(subject, "arrested", Placeholder.unparsed("minutes", duration),
                        Placeholder.unparsed("reason", reason));
            }
            city.send(officer, "arrest-done", Placeholder.unparsed("player", subject.getName()),
                    Placeholder.unparsed("minutes", duration));
        });
    }

    private void releaseCommand(Player author, String[] args) {
        if (!onDuty(author) && !author.hasPermission(City.ADMIN)) {
            city.send(author, "duty-required");
            return;
        }
        if (args.length < 1) {
            city.send(author, "release-usage");
            return;
        }
        Player subject = city.onlinePlayer(author, args[0]);
        if (subject == null) {
            return;
        }
        if (subject.equals(author) && !author.hasPermission(City.ADMIN)) {
            city.send(author, "no-permission");
            return;
        }
        if (jailedUntil.containsKey(subject.getUniqueId())) {
            release(subject);
        } else if (restraints.has(subject, Restraints.Kind.CUFFED)) {
            uncuff(subject);
        } else {
            city.send(author, "release-none");
            return;
        }
        city.send(author, "release-done", Placeholder.unparsed("player", subject.getName()));
    }

    private void release(Player player) {
        // Tolto dalla mappa prima del teletrasporto, altrimenti verrebbe bloccato.
        jailedUntil.remove(player.getUniqueId());
        city.await(null, city.database().transaction(connection ->
                city.repository().deleteSentence(connection, player.getUniqueId())), ignored -> { });
        places.get(Places.JAIL_EXIT).ifPresent(player::teleport);
        city.send(player, "released");
    }

    private void loadSentence(Player player) {
        city.await(null, city.database().query(connection ->
                city.repository().findSentence(connection, player.getUniqueId())), sentence -> {
            if (sentence.isEmpty() || !player.isOnline()) {
                return;
            }
            if (sentence.getAsLong() <= System.currentTimeMillis()) {
                release(player);
                return;
            }
            jailedUntil.put(player.getUniqueId(), sentence.getAsLong());
            places.get(Places.JAIL).ifPresent(player::teleport);
        });
    }

    private boolean insideJail(Location position) {
        // Se il luogo non esiste più non si blocca nessuno.
        return places.get(Places.JAIL).isEmpty() || places.isNear(position, Places.JAIL,
                Math.max(2, city.settings().number("polizia.raggio-prigione")));
    }

    private void tick() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, Long> entry : List.copyOf(cuffedUntil.entrySet())) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null) {
                continue;
            }
            if (!restraints.has(player, Restraints.Kind.CUFFED)) {
                // Rimosse altrove, per esempio dalla morte.
                cuffedUntil.remove(entry.getKey());
            } else if (entry.getValue() <= now) {
                uncuff(player);
            }
        }
        for (Map.Entry<UUID, Long> entry : List.copyOf(pilloryUntil.entrySet())) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player != null && entry.getValue() <= now) {
                pilloryUntil.remove(entry.getKey());
                player.removePotionEffect(PotionEffectType.GLOWING);
                city.send(player, "pillory-over");
            }
        }
        for (Map.Entry<UUID, Horse> entry : List.copyOf(steeds.entrySet())) {
            Player owner = Bukkit.getPlayer(entry.getKey());
            if (owner == null || !canSteed(owner) || !entry.getValue().isValid()) {
                entry.getValue().remove();
                steeds.remove(entry.getKey());
            }
        }
        for (Map.Entry<UUID, Long> entry : List.copyOf(jailedUntil.entrySet())) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null) {
                continue;
            }
            long remaining = entry.getValue() - now;
            if (remaining <= 0) {
                release(player);
            } else {
                player.sendActionBar(city.messages().chat("jail-countdown", Placeholder.unparsed("time",
                        String.format(Locale.ROOT, "%d:%02d", remaining / 60_000, remaining / 1000 % 60))));
            }
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        loadSentence(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        // Le manette restano a chi si disconnette; la pena resta nel database.
        jailedUntil.remove(event.getPlayer().getUniqueId());
        Horse horse = steeds.remove(event.getPlayer().getUniqueId());
        if (horse != null) {
            horse.remove();
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onMove(PlayerMoveEvent event) {
        if (pilloryUntil.containsKey(event.getPlayer().getUniqueId())
                && (event.getFrom().getBlockX() != event.getTo().getBlockX()
                || event.getFrom().getBlockZ() != event.getTo().getBlockZ())) {
            event.setTo(event.getFrom());
            return;
        }
        if (jailedUntil.containsKey(event.getPlayer().getUniqueId()) && !insideJail(event.getTo())) {
            places.get(Places.JAIL).ifPresent(event::setTo);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (jailedUntil.containsKey(event.getPlayer().getUniqueId()) && !insideJail(event.getTo())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        if (jailedUntil.containsKey(event.getPlayer().getUniqueId())) {
            places.get(Places.JAIL).ifPresent(event::setRespawnLocation);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onBreak(BlockBreakEvent event) {
        if (jailedUntil.containsKey(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onPlace(BlockPlaceEvent event) {
        if (jailedUntil.containsKey(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    // ---- giudice, carceriere, boia, capitano, cavaliere ----

    /** Chi può avere un destriero: il cavaliere in servizio, lo stalliere (sempre) e gli admin. */
    private boolean canSteed(Player player) {
        return isJob(player, "cavaliere") || jobs.of(player.getUniqueId()).id().equals("stalliere");
    }

    private boolean isJob(Player player, String id) {
        return jobs.isOnDuty(player, id) || player.hasPermission(City.ADMIN);
    }

    /** Il giudice condanna a distanza, senza manette: la pena parte subito. */
    private void sentenceCommand(Player judge, String[] args) {
        if (!isJob(judge, "giudice")) {
            city.send(judge, "duty-required");
            return;
        }
        int maximum = city.settings().number("polizia.arresto-massimo-minuti");
        if (args.length < 2 || !args[1].matches("\\d{1,4}") || Integer.parseInt(args[1]) < 1
                || Integer.parseInt(args[1]) > maximum) {
            city.send(judge, "sentence-usage", Placeholder.unparsed("limit", Integer.toString(maximum)));
            return;
        }
        Player subject = city.onlinePlayer(judge, args[0]);
        if (subject == null || (subject.equals(judge) && !judge.hasPermission(City.ADMIN))) {
            return;
        }
        imprison(judge, subject, Integer.parseInt(args[1]), args.length > 2
                ? String.join(" ", Arrays.copyOfRange(args, 2, args.length)) : "Sentenza del giudice");
    }

    /** L'elenco dei carcerati e del tempo che resta, per guardie, carcerieri e giudici. */
    private void detainees(Player viewer) {
        if (!onDuty(viewer) && !isJob(viewer, "giudice")) {
            city.send(viewer, "duty-required");
            return;
        }
        long now = System.currentTimeMillis();
        if (jailedUntil.isEmpty()) {
            city.send(viewer, "detainees-none");
            return;
        }
        city.send(viewer, "detainees-header");
        for (Map.Entry<UUID, Long> entry : jailedUntil.entrySet()) {
            Player prisoner = Bukkit.getPlayer(entry.getKey());
            long minutes = Math.max(1, (entry.getValue() - now) / 60_000 + 1);
            city.send(viewer, "detainees-line",
                    Placeholder.unparsed("player", prisoner == null ? "?" : prisoner.getName()),
                    Placeholder.unparsed("minutes", Long.toString(minutes)));
        }
    }

    /** Il boia mette alla gogna: il condannato resta fermo, davanti a tutti. */
    private void pilloryCommand(Player executioner, String[] args) {
        if (!isJob(executioner, "boia")) {
            city.send(executioner, "duty-required");
            return;
        }
        if (args.length < 2) {
            city.send(executioner, "pillory-usage");
            return;
        }
        Player subject = city.onlinePlayer(executioner, args[0]);
        if (subject == null) {
            return;
        }
        if (args[1].equalsIgnoreCase("libera")) {
            if (pilloryUntil.remove(subject.getUniqueId()) != null) {
                subject.removePotionEffect(PotionEffectType.GLOWING);
                city.send(executioner, "pillory-freed", Placeholder.unparsed("player", subject.getName()));
            }
            return;
        }
        if (!args[1].matches("[1-5]") || subject.equals(executioner) || !City.near(executioner, subject)) {
            city.send(executioner, "pillory-usage");
            return;
        }
        int minutes = Integer.parseInt(args[1]);
        pilloryUntil.put(subject.getUniqueId(), System.currentTimeMillis() + minutes * 60_000L);
        subject.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, minutes * 1200, 0, false, false));
        for (Player witness : subject.getWorld().getPlayers()) {
            if (witness.getLocation().distanceSquared(subject.getLocation()) <= 40 * 40) {
                city.send(witness, "pillory-announce", Placeholder.unparsed("player", subject.getName()),
                        Placeholder.unparsed("minutes", Integer.toString(minutes)));
            }
        }
    }

    /** Il capitano da' un ordine a tutte le guardie in servizio. */
    private void orderCommand(Player captain, String[] args) {
        if (!isJob(captain, "capitano")) {
            city.send(captain, "duty-required");
            return;
        }
        if (args.length == 0) {
            city.send(captain, "order-usage");
            return;
        }
        String text = String.join(" ", args);
        for (Player guard : jobs.policeOnDuty()) {
            city.send(guard, "order-line", Placeholder.unparsed("captain", captain.getName()),
                    Placeholder.unparsed("order", text));
            guard.playSound(guard.getLocation(), org.bukkit.Sound.BLOCK_BELL_USE, 1f, 1f);
        }
    }

    /** Il cavaliere chiama o congeda il suo destriero. */
    private void steed(Player knight) {
        if (!canSteed(knight)) {
            city.send(knight, "duty-required");
            return;
        }
        Horse current = steeds.remove(knight.getUniqueId());
        if (current != null) {
            current.remove();
            city.send(knight, "steed-dismissed");
            return;
        }
        Horse horse = knight.getWorld().spawn(knight.getLocation(), Horse.class, spawned -> {
            spawned.setPersistent(false);
            spawned.setRemoveWhenFarAway(false);
            spawned.setAdult();
            spawned.setTamed(true);
            spawned.setOwner(knight);
            spawned.getInventory().setSaddle(new ItemStack(Material.SADDLE));
            AttributeInstance speed = spawned.getAttribute(Attribute.MOVEMENT_SPEED);
            if (speed != null) {
                speed.setBaseValue(0.3);
            }
            AttributeInstance jump = spawned.getAttribute(Attribute.JUMP_STRENGTH);
            if (jump != null) {
                jump.setBaseValue(0.7);
            }
            spawned.customName(city.messages().get("steed-name", Placeholder.unparsed("player", knight.getName())));
        });
        horse.addPassenger(knight);
        steeds.put(knight.getUniqueId(), horse);
        city.send(knight, "steed-called");
    }

    // ---- armeria ----

    private void armory(Player player, String[] args) {
        if (args.length == 1 && args[0].equalsIgnoreCase("imposta")) {
            if (player.hasPermission(City.ADMIN)) {
                places.set(Places.ARMORY, player.getLocation());
                city.send(player, "place-saved", Placeholder.unparsed("place", "armeria"));
            } else {
                city.send(player, "no-permission");
            }
            return;
        }
        if (!onDuty(player)) {
            city.send(player, "duty-required");
            return;
        }
        if (!places.isNear(player.getLocation(), Places.ARMORY, City.REACH)) {
            city.send(player, "armory-far");
            return;
        }
        List<Weapons.Offer> offers = Weapons.offers(city, "armi.polizia");
        Weapons.Offer offer = args.length == 0 ? null : Weapons.find(offers, args[0]).orElse(null);
        if (offer == null) {
            city.send(player, "armory-header");
            offers.forEach(entry -> player.sendMessage(city.messages().chat("armory-line",
                    Placeholder.unparsed("command", "/armeria " + entry.weapon()),
                    Placeholder.unparsed("name", entry.name()),
                    Placeholder.unparsed("price", "dotazione"))));
            return;
        }
        long now = System.currentTimeMillis();
        long wait = city.settings().number("armi.attesa-polizia-secondi") * 1000L;
        if (now - lastArmory.getOrDefault(player.getUniqueId(), 0L) < wait) {
            city.send(player, "armory-wait");
            return;
        }
        if (Weapons.give(city, player, offer)) {
            lastArmory.put(player.getUniqueId(), now);
            city.send(player, "armory-given", Placeholder.unparsed("name", offer.name()));
        } else {
            city.send(player, "armory-unavailable");
        }
    }
}
