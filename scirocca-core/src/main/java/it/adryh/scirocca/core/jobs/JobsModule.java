package it.adryh.scirocca.core.jobs;

import it.adryh.scirocca.api.bank.AccountId;
import it.adryh.scirocca.api.bank.Money;
import it.adryh.scirocca.api.bank.TransactionType;
import it.adryh.scirocca.api.bank.TransferRequest;
import it.adryh.scirocca.api.interaction.InspectionCard;
import it.adryh.scirocca.api.interaction.InspectionProvider;
import it.adryh.scirocca.api.interaction.InspectionTarget;
import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.core.bank.AtmModule;
import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.city.Items;
import it.adryh.scirocca.core.city.PlayerCommand;
import it.adryh.scirocca.core.gui.Menu;
import it.adryh.scirocca.core.gui.MenuListener;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.scheduler.BukkitTask;

/** Lavori, servizio, stipendi, chiamate, radio, fatture e documenti. */
public final class JobsModule implements SciroccaModule, Listener, InspectionProvider {

    private static final String PROVIDER_ID = "scirocca:jobs";
    private static final long CALL_COOLDOWN_MILLIS = 30_000;
    private static final long INVOICE_MILLIS = 60_000;

    private record Invoice(UUID worker, TransferRequest request, long expiresAt) {
    }

    private final City city;
    private final JobService jobs;
    private final Restraints restraints;
    private final AtmModule atm;
    private final BooleanSupplier atmActive;
    private final it.adryh.scirocca.core.city.Places places;
    private final it.adryh.scirocca.core.vip.VipModule vips;
    private final Map<UUID, Long> lastCall = new HashMap<>();
    /** Fatture in attesa, per destinatario. */
    private final Map<UUID, Invoice> invoices = new HashMap<>();
    private BukkitTask salaries;
    private JobNpcs npcs;
    private MenuListener menuListener;

    public JobsModule(City city, JobService jobs, Restraints restraints, AtmModule atm,
                      BooleanSupplier atmActive,
                      it.adryh.scirocca.core.city.Places places, it.adryh.scirocca.core.vip.VipModule vips) {
        this.city = city;
        this.vips = vips;
        this.places = places;
        this.jobs = jobs;
        this.restraints = restraints;
        this.atm = atm;
        this.atmActive = atmActive;
    }

    @Override
    public String id() {
        return "lavori";
    }

    @Override
    public Set<String> dependsOn() {
        return Set.of("interaction", "bank");
    }

    @Override
    public void enable() {
        Bukkit.getPluginManager().registerEvents(this, city.plugin());
        Bukkit.getPluginManager().registerEvents(restraints, city.plugin());
        npcs = new JobNpcs(city, places, this::openJobMenu);
        menuListener = new MenuListener(city.plugin());
        Bukkit.getPluginManager().registerEvents(menuListener, city.plugin());
        Bukkit.getPluginManager().registerEvents(npcs, city.plugin());
        npcs.start();
        city.interactions().registerProvider(PROVIDER_ID, 70, this);
        city.bind("lavoro", new PlayerCommand(city, this::jobCommand, this::completeJob));
        city.bind("servizio", new PlayerCommand(city, (player, args) -> toggleDuty(player)));
        city.bind("chiama", new PlayerCommand(city, this::call,
                (player, args) -> args.length == 1 ? City.matching(callable(), args[0]) : List.of()));
        city.bind("radio", new PlayerCommand(city, this::radio));
        city.bind("fattura", new PlayerCommand(city, this::invoice));
        long period = Math.max(1, city.settings().number("stipendi.intervallo-minuti")) * 60L * 20;
        salaries = Bukkit.getScheduler().runTaskTimer(city.plugin(), this::paySalaries, period, period);
        Bukkit.getOnlinePlayers().forEach(this::load);
    }

    @Override
    public void disable() {
        if (salaries != null) {
            salaries.cancel();
            salaries = null;
        }
        HandlerList.unregisterAll(this);
        HandlerList.unregisterAll(restraints);
        if (npcs != null) {
            npcs.stop();
            HandlerList.unregisterAll(npcs);
            npcs = null;
        }
        if (menuListener != null) {
            HandlerList.unregisterAll(menuListener);
            menuListener = null;
        }
        restraints.releaseAll();
        city.interactions().unregisterProvider(PROVIDER_ID);
        city.unbind("lavoro", "servizio", "chiama", "radio", "fattura");
        Bukkit.getOnlinePlayers().forEach(this::removeKit);
        jobs.clear();
        invoices.clear();
        lastCall.clear();
    }

    private void load(Player player) {
        // Il servizio non sopravvive alla disconnessione: la dotazione va restituita.
        removeKit(player);
        city.await(null, city.database().query(
                connection -> city.repository().findJob(connection, player.getUniqueId())), job -> {
            if (player.isOnline()) {
                jobs.assign(player.getUniqueId(), job.orElse(JobService.CITIZEN));
                autoDuty(player);
            }
        });
    }

    private void removeKit(Player player) {
        city.items().removeAll(player, Items.HANDCUFFS);
        city.items().removeAll(player, Items.MEDKIT);
        NamespacedKey tag = kitKey();
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            if (contents[i] != null && contents[i].hasItemMeta() && contents[i].getItemMeta()
                    .getPersistentDataContainer().has(tag, PersistentDataType.BYTE)) {
                player.getInventory().setItem(i, null);
            }
        }
    }

    private NamespacedKey kitKey() {
        return new NamespacedKey(city.plugin(), "job_kit");
    }

    /** Dotazione con oggetti del gioco: "mc:BOW" oppure "mc:ARROW:32". Si toglie a fine servizio. */
    private void giveVanilla(Player player, String entry) {
        String[] parts = entry.substring(3).split(":");
        Material material = Material.matchMaterial(parts[0]);
        if (material == null) {
            return;
        }
        int amount = parts.length > 1 && parts[1].matches("\\d{1,2}") ? Integer.parseInt(parts[1]) : 1;
        ItemStack item = new ItemStack(material, amount);
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(kitKey(), PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        Items.give(player, item);
    }

    // ---- /lavoro ----

    private void jobCommand(Player player, String[] args) {
        String sub = args.length == 0 ? "info" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "info" -> {
                Job job = jobs.of(player.getUniqueId());
                city.send(player, "job-info", jobName(job),
                        Placeholder.unparsed("salary", Money.format(job.salaryCents())),
                        Placeholder.component("duty", city.messages().get(
                                jobs.isOnDuty(player.getUniqueId()) ? "word-yes" : "word-no")));
            }
            case "lista" -> jobs.all().values().forEach(job -> player.sendMessage(city.messages().chat(
                    "job-list-line", Placeholder.unparsed("id", job.id()), jobName(job),
                    Placeholder.unparsed("salary", Money.format(job.salaryCents())))));
            case "lascia" -> setJob(player, player, jobs.citizen());
            case "imposta" -> assignCommand(player, args);
            case "npc" -> npcCommand(player, args);
            case "scegli" -> chooseCommand(player, args);
            default -> city.send(player, "job-usage");
        }
    }

    private void assignCommand(Player player, String[] args) {
        if (args.length < 3) {
            city.send(player, "job-usage");
            return;
        }
        Job job = jobs.all().get(JobIds.normalize(args[2]));
        if (job == null) {
            city.send(player, "job-unknown");
            return;
        }
        boolean admin = player.hasPermission(City.ADMIN);
        Player target = city.onlinePlayer(player, args[1]);
        if (target == null) {
            return;
        }
        // Chi e' in servizio puo' dare (e togliere) solo i rank elencati in "nomina" del suo rank.
        Job mine = jobs.of(player.getUniqueId());
        boolean onDuty = jobs.isOnDuty(player.getUniqueId());
        String current = jobs.of(target.getUniqueId()).id();
        boolean givable = job.id().equals(JobService.CITIZEN) || mine.appoints().contains(job.id());
        boolean removable = current.equals(JobService.CITIZEN) || mine.appoints().contains(current);
        if (!admin && !(onDuty && givable && removable && !target.equals(player))) {
            city.send(player, onDuty && !mine.appoints().isEmpty() ? "job-appoint-denied" : "no-permission");
            return;
        }
        setJob(player, target, job);
    }

    // ---- NPC dei mestieri ----

    private void npcCommand(Player player, String[] args) {
        if (!player.hasPermission(City.ADMIN)) {
            city.send(player, "no-permission");
            return;
        }
        if (args.length > 1 && args[1].equalsIgnoreCase("rimuovi")) {
            city.send(player, npcs.removeNearest(player.getLocation()) ? "job-npc-removed" : "job-npc-none");
            return;
        }
        npcs.place(player.getLocation());
        city.send(player, "job-npc-placed");
    }

    private static final Map<String, Material> ICONS = Map.ofEntries(
            Map.entry("coltivatore", Material.WHEAT), Map.entry("allevatore", Material.LEAD),
            Map.entry("pescatore", Material.FISHING_ROD), Map.entry("cacciatore", Material.BOW),
            Map.entry("boscaiolo", Material.IRON_AXE), Map.entry("minatore", Material.IRON_PICKAXE),
            Map.entry("monaco", Material.BOOK), Map.entry("fabbro", Material.ANVIL),
            Map.entry("armaiolo", Material.IRON_SWORD), Map.entry("fornaio", Material.BREAD),
            Map.entry("macellaio", Material.PORKCHOP), Map.entry("oste", Material.HONEY_BOTTLE),
            Map.entry("mercante", Material.EMERALD), Map.entry("taverniere", Material.BARREL),
            Map.entry("sarto", Material.SHEARS), Map.entry("stalliere", Material.SADDLE),
            Map.entry("ladro", Material.TRIPWIRE_HOOK), Map.entry("bandito", Material.CROSSBOW),
            Map.entry("contrabbandiere", Material.ENDER_CHEST), Map.entry("mercenario", Material.DIAMOND_SWORD),
            Map.entry("mendicante", Material.BOWL), Map.entry("vagabondo", Material.STICK));
    private static final int[] SLOTS = {10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25,
        28, 29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43};

    /** Il menu dei lavori liberi: un clic e il mestiere e' tuo. */
    private void openJobMenu(Player player) {
        Menu menu = new Menu(city.messages().get("gui-jobs-title"));
        List<Job> free = jobs.all().values().stream().filter(Job::free).toList();
        for (int i = 0; i < free.size() && i < SLOTS.length; i++) {
            Job job = free.get(i);
            ItemStack item = new ItemStack(ICONS.getOrDefault(job.id(), Material.PAPER));
            ItemMeta meta = item.getItemMeta();
            meta.displayName(jobLabel(job));
            meta.lore(city.messages().lines("gui-jobs-lore",
                    Placeholder.unparsed("salary", Money.format(job.salaryCents()))));
            item.setItemMeta(meta);
            menu.button(SLOTS[i], item, viewer -> {
                viewer.closeInventory();
                if (!npcs.isNear(viewer)) {
                    return;
                }
                if (restraints.isRestrained(viewer)) {
                    return;
                }
                setJob(viewer, viewer, job);
            });
        }
        ItemStack leave = new ItemStack(Material.BARRIER);
        ItemMeta leaveMeta = leave.getItemMeta();
        leaveMeta.displayName(city.messages().get("gui-jobs-leave"));
        leave.setItemMeta(leaveMeta);
        menu.button(49, leave, viewer -> {
            viewer.closeInventory();
            if (npcs.isNear(viewer) && !restraints.isRestrained(viewer)) {
                setJob(viewer, viewer, jobs.citizen());
            }
        });
        menu.open(player);
    }

    /** I lavori liberi si prendono da soli. */
    private void chooseCommand(Player player, String[] args) {
        Job job = args.length < 2 ? null : jobs.all().get(JobIds.normalize(args[1]));
        if (job == null || !job.free()) {
            city.send(player, "job-choose-usage", Placeholder.unparsed("jobs", String.join(", ",
                    jobs.all().values().stream().filter(Job::free).map(Job::id).toList())));
            return;
        }
        if (!restraints.isRestrained(player)) {
            setJob(player, player, job);
        }
    }

    private void setJob(Player author, Player target, Job job) {
        city.await(author, city.database().transaction(connection ->
                city.repository().saveJob(connection, target.getUniqueId(), job.id())), ignored -> {
            if (!target.isOnline()) {
                return;
            }
            removeKit(target);
            jobs.assign(target.getUniqueId(), job.id());
            city.send(target, "job-assigned", jobName(job));
            autoDuty(target);
            if (!author.equals(target)) {
                city.send(author, "job-assigned-other",
                        Placeholder.unparsed("player", target.getName()), jobName(job));
            }
        });
    }

    private List<String> completeJob(Player player, String[] args) {
        if (args.length == 1) {
            return City.matching(List.of("info", "lista", "scegli", "lascia", "imposta", "npc"), args[0]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("scegli")) {
            return City.matching(jobs.all().values().stream()
                    .filter(Job::free).map(Job::id).toList(), args[1]);
        }
        if (args.length == 3) {
            return City.matching(List.copyOf(jobs.all().keySet()), args[2]);
        }
        return City.playerNames(player, args[args.length - 1]);
    }

    private TagResolver jobName(Job job) {
        return Placeholder.component("job", jobLabel(job));
    }

    private Component jobLabel(Job job) {
        return city.theme().render("<" + job.color() + "><name>",
                Placeholder.unparsed("name", job.name()));
    }

    // ---- servizio e stipendi ----

    private void toggleDuty(Player player) {
        Job job = jobs.of(player.getUniqueId());
        if (job.id().equals(JobService.CITIZEN)) {
            city.send(player, "duty-citizen");
            return;
        }
        if (restraints.isRestrained(player)) {
            return;
        }
        applyDuty(player, job, !jobs.isOnDuty(player.getUniqueId()));
    }

    /** I lavori base (liberi) entrano in servizio da soli: non serve /servizio. */
    private void autoDuty(Player player) {
        Job job = jobs.of(player.getUniqueId());
        if (job.free() && !job.id().equals(JobService.CITIZEN) && !jobs.isOnDuty(player.getUniqueId())) {
            applyDuty(player, job, true);
        }
    }

    private void applyDuty(Player player, Job job, boolean duty) {
        jobs.setDuty(player.getUniqueId(), duty);
        if (duty) {
            job.kit().stream().filter(entry -> entry.startsWith("mc:"))
                    .forEach(entry -> giveVanilla(player, entry));
            job.kit().stream()
                    .filter(Items::isKnown)
                    .filter(type -> !city.items().carries(player, type))
                    .forEach(type -> Items.give(player, city.items().create(type)));
        } else {
            removeKit(player);
        }
        city.send(player, duty ? "duty-on" : "duty-off", jobName(job));
    }

    private void paySalaries() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            long vipPay = vips.salary(player);
            if (vipPay > 0) {
                String tier = vips.tierOf(player).map(t -> t.name()).orElse("");
                city.charge(player, TransferRequest.of(AccountId.TREASURY, AccountId.player(player.getUniqueId()),
                        vipPay, TransactionType.SALARY, "Stipendio VIP " + tier), () -> city.send(player, "salary",
                        Placeholder.unparsed("amount", Money.format(vipPay))));
            }
            Job job = jobs.isOnDuty(player.getUniqueId())
                    ? jobs.of(player.getUniqueId()) : jobs.citizen();
            if (job.salaryCents() <= 0) {
                continue;
            }
            long pay = vips.boost(player, job.salaryCents());
            TransferRequest salary = TransferRequest.of(AccountId.TREASURY,
                    AccountId.player(player.getUniqueId()), pay,
                    TransactionType.SALARY, "Stipendio " + job.name());
            city.charge(player, salary, () -> city.send(player, "salary",
                    Placeholder.unparsed("amount", Money.format(pay))));
        }
    }

    // ---- chiamate e radio ----

    private List<String> callable() {
        // I corpi di polizia si chiamano tutti insieme con "polizia".
        return jobs.all().values().stream().filter(Job::callable)
                .map(job -> job.police() ? JobIds.LAW : job.id()).distinct().toList();
    }

    private void call(Player player, String[] args) {
        Job service = args.length == 0 ? null : jobs.all().get(JobIds.normalize(args[0]));
        if (service == null || !service.callable()) {
            city.send(player, "call-usage", Placeholder.unparsed("services", String.join(", ", callable())));
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastCall.getOrDefault(player.getUniqueId(), 0L) < CALL_COOLDOWN_MILLIS) {
            city.send(player, "call-wait");
            return;
        }
        List<Player> responders = service.police() ? jobs.policeOnDuty() : jobs.onDuty(service.id());
        TagResolver called = service.police()
                ? Placeholder.component("job", city.messages().get("word-police"))
                : jobName(service);
        if (responders.isEmpty()) {
            city.send(player, "call-nobody", called);
            return;
        }
        lastCall.put(player.getUniqueId(), now);
        String text = args.length > 1
                ? String.join(" ", Arrays.copyOfRange(args, 1, args.length)) : "Richiesta di intervento";
        Location at = player.getLocation();
        responders.forEach(responder -> {
            city.send(responder, "call-received",
                    Placeholder.unparsed("player", player.getName()),
                    Placeholder.unparsed("message", text),
                    Placeholder.unparsed("position",
                            at.getBlockX() + " " + at.getBlockY() + " " + at.getBlockZ()));
            if (responder.getWorld().equals(at.getWorld())) {
                // La bussola indica il luogo della chiamata.
                responder.setCompassTarget(at);
            }
            responder.playSound(responder.getLocation(), "minecraft:block.bell.use", 0.8f, 1.4f);
        });
        city.send(player, "call-sent", called);
    }

    private void radio(Player player, String[] args) {
        if (!jobs.isOnDuty(player.getUniqueId())) {
            city.send(player, "duty-required");
            return;
        }
        if (args.length == 0) {
            city.send(player, "radio-usage");
            return;
        }
        Job job = jobs.of(player.getUniqueId());
        String text = String.join(" ", args);
        // Le forze dell'ordine hanno una radio comune.
        (job.police() ? jobs.policeOnDuty() : jobs.onDuty(job.id())).forEach(colleague -> colleague.sendMessage(city.messages().chat("radio-line",
                Placeholder.component("badge", JobService.badge(city.theme(), job)),
                Placeholder.unparsed("player", player.getName()),
                Placeholder.unparsed("message", text))));
    }

    // ---- fatture ----

    private void invoice(Player player, String[] args) {
        if (args.length == 1 && args[0].equalsIgnoreCase("accetta")) {
            Invoice pending = invoices.remove(player.getUniqueId());
            if (pending == null || pending.expiresAt() < System.currentTimeMillis()) {
                city.send(player, "invoice-none");
                return;
            }
            city.charge(player, pending.request(), () -> {
                city.send(player, "invoice-paid");
                Player worker = Bukkit.getPlayer(pending.worker());
                if (worker != null) {
                    city.send(worker, "invoice-collected", Placeholder.unparsed("player", player.getName()));
                }
            });
            return;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("rifiuta")) {
            city.send(player, invoices.remove(player.getUniqueId()) == null
                    ? "invoice-none" : "invoice-refused");
            return;
        }
        if (!jobs.isOnDuty(player.getUniqueId())) {
            city.send(player, "duty-required");
            return;
        }
        OptionalLong amount = args.length < 2 ? OptionalLong.empty() : Money.parse(args[1]);
        if (amount.isEmpty() || amount.getAsLong() <= 0
                || amount.getAsLong() > Money.parse(city.plugin().getConfig()
                        .getString("bank.max-transfer", "100000.00")).orElse(10_000_000L)) {
            city.send(player, "invoice-usage");
            return;
        }
        Player client = city.onlinePlayer(player, args[0]);
        if (client == null) {
            return;
        }
        if (client.equals(player) || !City.near(player, client)) {
            city.send(player, "target-too-far");
            return;
        }
        Invoice current = invoices.get(client.getUniqueId());
        if (current != null && current.expiresAt() > System.currentTimeMillis()) {
            city.send(player, "invoice-busy");
            return;
        }
        String reason = args.length > 2
                ? String.join(" ", Arrays.copyOfRange(args, 2, args.length))
                : "Fattura " + jobs.of(player.getUniqueId()).name();
        invoices.put(client.getUniqueId(), new Invoice(player.getUniqueId(),
                TransferRequest.of(AccountId.player(client.getUniqueId()),
                        AccountId.player(player.getUniqueId()), amount.getAsLong(),
                        TransactionType.PAYMENT, reason),
                System.currentTimeMillis() + INVOICE_MILLIS));
        city.send(client, "invoice-received",
                Placeholder.unparsed("player", player.getName()),
                Placeholder.unparsed("amount", Money.format(amount.getAsLong())),
                Placeholder.unparsed("reason", reason));
        city.send(player, "invoice-sent");
    }

    // ---- documento e menu sulle persone ----

    @Override
    public void contribute(Player viewer, InspectionTarget target, InspectionCard.Builder card) {
        if (!(target instanceof InspectionTarget.OfEntity(var entity))
                || !(entity instanceof Player subject) || subject.equals(viewer)) {
            return;
        }
        if (city.items().carries(viewer, Items.DOCUMENT)) {
            card.action(city.messages().get("menu-document"), menu -> {
                menu.close();
                if (City.near(viewer, subject)) {
                    showDocument(viewer, subject);
                }
            });
        }
        if (atmActive.getAsBoolean() && jobs.isOnDuty(viewer, JobService.BANKER)) {
            card.action(city.messages().get("menu-issue-card"), menu -> {
                menu.close();
                if (City.near(viewer, subject) && jobs.isOnDuty(viewer, JobService.BANKER)) {
                    atm.issueCard(subject);
                    city.send(viewer, "card-issuing", Placeholder.unparsed("player", subject.getName()));
                }
            });
        }
    }

    private void showDocument(Player owner, Player reader) {
        Component job = jobLabel(jobs.of(owner.getUniqueId()));
        reader.sendMessage(city.messages().chat("document-header"));
        var identity = it.adryh.scirocca.core.city.Identities.of(owner.getUniqueId());
        reader.sendMessage(city.messages().chat("card-lore-owner",
                Placeholder.unparsed("player", identity != null ? identity.full() : owner.getName())));
        if (identity != null) {
            reader.sendMessage(city.messages().chat("role-info", Placeholder.unparsed("msg",
                    "Età: " + identity.age() + " · Sesso: " + identity.sexLabel())));
        }
        reader.sendMessage(city.messages().chat("document-job", Placeholder.component("job", job)));
        city.send(owner, "document-shown", Placeholder.unparsed("player", reader.getName()));
    }

    // ---- eventi ----

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        load(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        removeKit(event.getPlayer());
        jobs.forget(event.getPlayer().getUniqueId());
        invoices.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        event.getDrops().removeIf(item -> {
            String type = city.items().typeOf(item);
            return Items.HANDCUFFS.equals(type) || Items.MEDKIT.equals(type);
        });
        // Dopo la morte il servizio termina: la dotazione si riprende con /servizio.
        jobs.setDuty(event.getEntity().getUniqueId(), false);
        removeKitNextTick(event.getEntity());
    }

    /** Dopo la morte i lavori base tornano in servizio da soli. */
    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(city.plugin(), () -> {
            if (player.isOnline()) {
                autoDuty(player);
            }
        });
    }

    /** Con keepInventory attivo la dotazione resta addosso: va tolta dopo l'evento. */
    private void removeKitNextTick(Player player) {
        Bukkit.getScheduler().runTask(city.plugin(), () -> removeKit(player));
    }

    @EventHandler
    public void onDrop(PlayerDropItemEvent event) {
        String type = city.items().typeOf(event.getItemDrop().getItemStack());
        if (Items.HANDCUFFS.equals(type) || Items.MEDKIT.equals(type)) {
            event.setCancelled(true);
        }
    }
}
