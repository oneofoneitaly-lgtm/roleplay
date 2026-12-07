package it.adryh.scirocca.core.roles;

import it.adryh.scirocca.api.bank.AccountId;
import it.adryh.scirocca.api.bank.Money;
import it.adryh.scirocca.api.bank.TransactionType;
import it.adryh.scirocca.api.bank.TransferRequest;
import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.city.CitySettings;
import it.adryh.scirocca.core.city.PlayerCommand;
import it.adryh.scirocca.core.jobs.JobService;
import java.util.List;
import java.util.Set;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/**
 * La zecca del villaggio: le monete d'oro sono soldo nero finché un fabbro non le forgia su un'incudine
 * in lingotti forgiati (denaro vero, che si deposita in banca con /deposita). Il fabbro trattiene una
 * percentuale in monete.
 */
public final class ZeccaModule implements SciroccaModule, Listener {

    private static final Set<Material> ANVILS = Set.of(Material.ANVIL, Material.CHIPPED_ANVIL,
            Material.DAMAGED_ANVIL);

    private final City city;
    private final JobService jobs;
    private final Coins coins;
    private int perIngot;
    private int feePercent;
    private double radius;
    private long ingotCents;
    private boolean soloForge;
    private int soloFee;
    /** Un fabbro NPC vicino all'incudine vale come un fabbro giocatore (la sua commissione non va a nessuno). */
    private java.util.function.BiPredicate<Location, Double> npcSmith = (at, range) -> false;

    public ZeccaModule(City city, JobService jobs) {
        this.city = city;
        this.jobs = jobs;
        this.coins = new Coins(city.plugin());
    }

    public void setNpcSmith(java.util.function.BiPredicate<Location, Double> npcSmith) {
        this.npcSmith = npcSmith;
    }

    @Override
    public String id() {
        return "zecca";
    }

    @Override
    public Set<String> dependsOn() {
        return Set.of("lavori");
    }

    @Override
    public void enable() {
        var config = CitySettings.load(city.plugin(), "zecca.yml").raw();
        perIngot = Math.max(1, config.getInt("monete-per-lingotto", 9));
        feePercent = Math.max(0, Math.min(90, config.getInt("commissione-percento", 10)));
        radius = Math.max(2, config.getDouble("raggio", 8));
        ingotCents = Math.round(config.getDouble("valore-lingotto", 9.0) * 100);
        soloForge = config.getBoolean("forgia-senza-fabbro", false);
        soloFee = Math.max(0, Math.min(90, config.getInt("commissione-senza-fabbro", 30)));
        Bukkit.getPluginManager().registerEvents(this, city.plugin());
        city.bind("deposita", new PlayerCommand(city, (player, args) -> deposit(player),
                (player, args) -> List.of()));
    }

    @Override
    public void disable() {
        HandlerList.unregisterAll(this);
        city.unbind("deposita");
    }

    private void tell(Player player, String text) {
        city.send(player, "role-info", Placeholder.unparsed("msg", text));
    }

    private void fail(Player player, String text) {
        city.send(player, "role-err", Placeholder.unparsed("msg", text));
    }

    /** Monete e lingotti non entrano nelle ricette: il denaro non si trasforma di nascosto. */
    @EventHandler
    public void onPrepare(PrepareItemCraftEvent event) {
        for (ItemStack stack : event.getInventory().getMatrix()) {
            if (coins.isMoney(stack)) {
                event.getInventory().setResult(null);
                return;
            }
        }
    }

    private Player nearestSmith(Location anvil, Player clicker) {
        Player best = null;
        double bestDistance = radius * radius;
        for (Player candidate : anvil.getWorld().getPlayers()) {
            if (!jobs.of(candidate.getUniqueId()).id().equals("fabbro")) {
                continue;
            }
            double distance = candidate.getLocation().distanceSquared(anvil);
            if (distance <= bestDistance) {
                best = candidate;
                bestDistance = distance;
            }
        }
        return best;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onAnvil(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        Player player = event.getPlayer();
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getHand() != EquipmentSlot.HAND
                || block == null || !ANVILS.contains(block.getType())
                || !coins.isCoin(player.getInventory().getItemInMainHand())) {
            return;
        }
        event.setCancelled(true);
        Player smith = nearestSmith(block.getLocation(), player);
        boolean npcForge = smith == null && npcSmith.test(block.getLocation(), radius);
        if (smith == null && !npcForge && !soloForge) {
            fail(player, "Serve un fabbro vicino all'incudine per forgiare le monete.");
            return;
        }
        int total = coins.count(player.getInventory(), false);
        boolean ownWork = smith != null && smith.equals(player);
        int percent = smith == null && !npcForge ? soloFee : feePercent;
        int ingots = 0;
        int fee = 0;
        for (int n = total / perIngot; n >= 1; n--) {
            int cost = ownWork ? 0 : (int) Math.ceil(n * perIngot * percent / 100.0);
            if (n * perIngot + cost <= total) {
                ingots = n;
                fee = cost;
                break;
            }
        }
        if (ingots == 0) {
            fail(player, "Servono almeno " + perIngot + " monete (più la commissione del fabbro).");
            return;
        }
        coins.remove(player.getInventory(), false, ingots * perIngot + fee);
        Coins.give(player, coins.ingot(ingots));
        if (fee > 0 && smith != null) {
            Coins.give(smith, coins.coin(fee));
            tell(smith, player.getName() + " ti paga " + fee + " monete per la forgiatura.");
        }
        block.getWorld().playSound(block.getLocation(), Sound.BLOCK_ANVIL_USE, 1f, 1f);
        tell(player, "Hai forgiato " + ingots + " lingott" + (ingots == 1 ? "o" : "i") + " (commissione " + fee
                + " monete). Ora è denaro vero: /deposita.");
    }

    /** I lingotti forgiati diventano saldo sul conto. */
    private void deposit(Player player) {
        int ingots = coins.count(player.getInventory(), true);
        if (ingots == 0) {
            fail(player, "Non hai lingotti forgiati da depositare.");
            return;
        }
        long cents = ingots * ingotCents;
        coins.remove(player.getInventory(), true, ingots);
        TransferRequest request = TransferRequest.of(AccountId.TREASURY, AccountId.player(player.getUniqueId()),
                cents, TransactionType.PAYMENT, "Deposito di " + ingots + " lingotti forgiati");
        city.await(player, city.bank().transfer(request), result -> {
            if (result.successful()) {
                tell(player, "Depositati " + ingots + " lingotti: +" + Money.format(cents) + " sul conto.");
            } else {
                Coins.give(player, coins.ingot(ingots));
                fail(player, "La banca non ha accettato il deposito: lingotti restituiti.");
            }
        });
    }
}
