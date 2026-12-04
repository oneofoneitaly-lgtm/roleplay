package it.adryh.scirocca.core.roles;

import it.adryh.scirocca.api.bank.AccountId;
import it.adryh.scirocca.api.bank.Money;
import it.adryh.scirocca.api.bank.TransactionType;
import it.adryh.scirocca.api.bank.TransferRequest;
import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.city.PlayerCommand;
import it.adryh.scirocca.core.jobs.JobService;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.inventory.ItemStack;

/**
 * Soldi tra i mestieri: vendite di persona, rapine, ingaggi dei mercenari e doni reali.
 * Ogni proposta aspetta la risposta di chi deve pagare: /accetta o /rifiuta.
 */
public final class CommerceModule implements SciroccaModule, Listener {

    private static final Set<String> TRADERS = Set.of("mercante", "oste", "taverniere", "fabbro", "armaiolo",
            "fornaio", "macellaio", "sarto", "coltivatore", "allevatore", "pescatore", "cacciatore",
            "boscaiolo", "minatore", "stalliere", "contrabbandiere");
    private static final Set<String> GIVERS = Set.of("re", "regina", "principe");
    private static final long OFFER_SECONDS = 60;
    private static final long MAX_SALE = 1_000_000;
    private static final long MAX_ROBBERY = 10_000;
    private static final long MAX_HIRE = 100_000;
    private static final long MAX_GIFT = 50_000;

    private enum Kind { SALE, DEMAND, HIRE }

    /** Una proposta: {@code payer} deve pagare {@code cents} a {@code payee}. */
    private record Offer(Kind kind, UUID payee, UUID payer, long cents, ItemStack item, String reason,
                         long expiresAt) {
    }

    private final City city;
    private final JobService jobs;
    private final Map<UUID, Offer> pending = new HashMap<>();
    private final Map<UUID, Long> lastGift = new HashMap<>();

    public CommerceModule(City city, JobService jobs) {
        this.city = city;
        this.jobs = jobs;
    }

    @Override
    public String id() {
        return "commercio";
    }

    @Override
    public Set<String> dependsOn() {
        return Set.of("lavori");
    }

    @Override
    public void enable() {
        Bukkit.getPluginManager().registerEvents(this, city.plugin());
        city.bind("vendi", new PlayerCommand(city, this::sell));
        city.bind("rapina", new PlayerCommand(city, this::rob));
        city.bind("ingaggio", new PlayerCommand(city, this::hire));
        city.bind("accetta", new PlayerCommand(city, (player, args) -> accept(player),
                (player, args) -> java.util.List.of()));
        city.bind("rifiuta", new PlayerCommand(city, (player, args) -> refuse(player),
                (player, args) -> java.util.List.of()));
        city.bind("dono", new PlayerCommand(city, this::gift));
    }

    @Override
    public void disable() {
        HandlerList.unregisterAll(this);
        city.unbind("vendi", "rapina", "ingaggio", "accetta", "rifiuta", "dono");
        pending.clear();
        lastGift.clear();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        pending.remove(uuid);
        pending.values().removeIf(offer -> offer.payee().equals(uuid));
    }

    // ---- aiuti ----

    private boolean allowed(Player player, Set<String> ids) {
        if (player.hasPermission(City.ADMIN) || ids.stream().anyMatch(id -> jobs.isOnDuty(player, id))) {
            return true;
        }
        city.send(player, "duty-required");
        return false;
    }

    private void tell(Player player, String text) {
        city.send(player, "role-info", Placeholder.unparsed("msg", text));
    }

    private void fail(Player player, String text) {
        city.send(player, "role-err", Placeholder.unparsed("msg", text));
    }

    private static String describe(ItemStack item) {
        return item.getAmount() + "x " + item.getType().name().toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    /** Legge "<nick> <importo>" e controlla importo e distanza; null se qualcosa non va. */
    private Player parse(Player from, String[] args, long maximum, String usage, long[] amount) {
        if (args.length < 2) {
            tell(from, usage);
            return null;
        }
        OptionalLong cents = Money.parse(args[1]);
        if (cents.isEmpty() || cents.getAsLong() <= 0 || cents.getAsLong() > maximum) {
            fail(from, "Importo non valido (massimo " + Money.format(maximum) + ").");
            return null;
        }
        Player other = city.onlinePlayer(from, args[0]);
        if (other == null) {
            return null;
        }
        if (other.equals(from) || !City.near(from, other)) {
            fail(from, "Devi avere la persona vicina, e non puoi scegliere te stesso.");
            return null;
        }
        amount[0] = cents.getAsLong();
        return other;
    }

    private void propose(Player payee, Player payer, Offer offer, String toPayer) {
        pending.put(payer.getUniqueId(), offer);
        tell(payer, toPayer + " (" + Money.format(offer.cents()) + "). Scrivi /accetta o /rifiuta entro "
                + OFFER_SECONDS + " secondi.");
        tell(payee, "Proposta inviata a " + payer.getName() + ".");
    }

    // ---- proposte ----

    private void sell(Player seller, String[] args) {
        if (!allowed(seller, TRADERS)) {
            return;
        }
        ItemStack held = seller.getInventory().getItemInMainHand();
        if (held.getType().isAir()) {
            fail(seller, "Tieni in mano la merce da vendere.");
            return;
        }
        long[] amount = new long[1];
        Player buyer = parse(seller, args, MAX_SALE, "Uso: /vendi <nick> <prezzo> (merce in mano)", amount);
        if (buyer == null) {
            return;
        }
        ItemStack goods = held.clone();
        propose(seller, buyer, new Offer(Kind.SALE, seller.getUniqueId(), buyer.getUniqueId(), amount[0], goods,
                "Vendita: " + describe(goods), expiry()), seller.getName() + " ti vende " + describe(goods));
    }

    private void rob(Player bandit, String[] args) {
        if (!allowed(bandit, Set.of("bandito"))) {
            return;
        }
        long[] amount = new long[1];
        Player victim = parse(bandit, args, MAX_ROBBERY, "Uso: /rapina <nick> <importo>", amount);
        if (victim == null || jobs.isPoliceOnDuty(victim)) {
            return;
        }
        propose(bandit, victim, new Offer(Kind.DEMAND, bandit.getUniqueId(), victim.getUniqueId(), amount[0],
                null, "Rapina", expiry()), bandit.getName() + " pretende il tuo denaro");
    }

    private void hire(Player mercenary, String[] args) {
        if (!allowed(mercenary, Set.of("mercenario"))) {
            return;
        }
        long[] amount = new long[1];
        Player client = parse(mercenary, args, MAX_HIRE, "Uso: /ingaggio <nick> <importo>", amount);
        if (client == null) {
            return;
        }
        propose(mercenary, client, new Offer(Kind.HIRE, mercenary.getUniqueId(), client.getUniqueId(), amount[0],
                null, "Ingaggio mercenario", expiry()), mercenary.getName() + " offre la sua spada");
    }

    private static long expiry() {
        return System.currentTimeMillis() + OFFER_SECONDS * 1000;
    }

    // ---- risposta ----

    private void accept(Player payer) {
        Offer offer = pending.remove(payer.getUniqueId());
        if (offer == null || offer.expiresAt() < System.currentTimeMillis()) {
            fail(payer, "Nessuna proposta in attesa.");
            return;
        }
        Player payee = Bukkit.getPlayer(offer.payee());
        if (payee == null || !City.near(payer, payee)) {
            fail(payer, "La persona si è allontanata: operazione annullata.");
            return;
        }
        if (offer.kind() == Kind.SALE && !holds(payee, offer.item())) {
            fail(payer, "Il venditore non ha più la merce.");
            return;
        }
        TransferRequest request = TransferRequest.of(AccountId.player(payer.getUniqueId()),
                AccountId.player(payee.getUniqueId()), offer.cents(), TransactionType.PAYMENT, offer.reason());
        city.charge(payer, request, () -> {
            if (offer.kind() == Kind.SALE) {
                if (!takeFrom(payee, offer.item())) {
                    // La merce è sparita nel frattempo: si restituisce il denaro.
                    city.bank().transfer(TransferRequest.of(AccountId.player(payee.getUniqueId()),
                            AccountId.player(payer.getUniqueId()), offer.cents(), TransactionType.PAYMENT,
                            "Rimborso: merce non consegnata"));
                    fail(payer, "Merce non consegnata: pagamento rimborsato.");
                    return;
                }
                payer.getInventory().addItem(offer.item().clone()).values().forEach(rest ->
                        payer.getWorld().dropItemNaturally(payer.getLocation(), rest));
            }
            tell(payer, "Hai pagato " + Money.format(offer.cents()) + " a " + payee.getName() + ".");
            tell(payee, payer.getName() + " ha accettato: +" + Money.format(offer.cents()) + ".");
        });
    }

    private void refuse(Player payer) {
        Offer offer = pending.remove(payer.getUniqueId());
        if (offer == null) {
            fail(payer, "Nessuna proposta in attesa.");
            return;
        }
        tell(payer, "Proposta rifiutata.");
        Player payee = Bukkit.getPlayer(offer.payee());
        if (payee != null) {
            tell(payee, payer.getName() + " ha rifiutato.");
        }
    }

    private static boolean holds(Player seller, ItemStack goods) {
        ItemStack held = seller.getInventory().getItemInMainHand();
        return held.isSimilar(goods) && held.getAmount() >= goods.getAmount();
    }

    private static boolean takeFrom(Player seller, ItemStack goods) {
        if (!holds(seller, goods)) {
            return false;
        }
        ItemStack held = seller.getInventory().getItemInMainHand();
        held.setAmount(held.getAmount() - goods.getAmount());
        seller.getInventory().setItemInMainHand(held.getAmount() <= 0 ? null : held);
        return true;
    }

    // ---- dono reale ----

    private void gift(Player ruler, String[] args) {
        if (!allowed(ruler, GIVERS)) {
            return;
        }
        if (args.length < 2) {
            tell(ruler, "Uso: /dono <nick> <importo>");
            return;
        }
        OptionalLong cents = Money.parse(args[1]);
        if (cents.isEmpty() || cents.getAsLong() <= 0 || cents.getAsLong() > MAX_GIFT) {
            fail(ruler, "Importo non valido (massimo " + Money.format(MAX_GIFT) + ").");
            return;
        }
        Player subject = city.onlinePlayer(ruler, args[0]);
        if (subject == null || subject.equals(ruler)) {
            return;
        }
        long now = System.currentTimeMillis();
        if (lastGift.getOrDefault(ruler.getUniqueId(), 0L) + 30_000 > now) {
            fail(ruler, "Attendi qualche secondo tra un dono e l'altro.");
            return;
        }
        lastGift.put(ruler.getUniqueId(), now);
        TransferRequest request = TransferRequest.of(AccountId.TREASURY,
                AccountId.player(subject.getUniqueId()), cents.getAsLong(), TransactionType.PAYMENT,
                "Dono di " + ruler.getName());
        city.await(ruler, city.bank().transfer(request), result -> {
            if (!result.successful()) {
                fail(ruler, "Il tesoro non ha potuto pagare.");
                return;
            }
            tell(ruler, "Hai donato " + Money.format(cents.getAsLong()) + " a " + subject.getName() + ".");
            tell(subject, ruler.getName() + " ti dona " + Money.format(cents.getAsLong()) + " dal tesoro.");
        });
    }
}
