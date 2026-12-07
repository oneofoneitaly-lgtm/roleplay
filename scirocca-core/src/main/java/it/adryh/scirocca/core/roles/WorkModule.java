package it.adryh.scirocca.core.roles;

import it.adryh.scirocca.api.bank.AccountId;
import it.adryh.scirocca.api.bank.Money;
import it.adryh.scirocca.api.bank.TransactionType;
import it.adryh.scirocca.api.bank.TransferRequest;
import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.city.CitySettings;
import it.adryh.scirocca.core.jobs.Job;
import it.adryh.scirocca.core.jobs.JobService;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Sheep;
import org.bukkit.entity.Tameable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.FurnaceExtractEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerShearEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

/**
 * I mestieri si fanno lavorando davvero: coltivare, mungere, scavare, tagliare, pescare, cacciare,
 * forgiare, cucinare. Ogni azione guadagna qualche centesimo (paghe.yml); la somma si accumula
 * e arriva sul conto a intervalli regolari, con un tetto orario contro gli abusi.
 */
public final class WorkModule implements SciroccaModule, Listener {

    private final City city;
    private final JobService jobs;
    private final Coins coins;
    /** lavoro → chiave azione → centesimi. */
    private final Map<String, Map<String, Long>> rates = new HashMap<>();
    private final Set<String> blockKeys = new HashSet<>();
    private final Set<String> placed = new HashSet<>();
    private final Map<UUID, Long> unpaid = new HashMap<>();
    /** Azioni pagate dall'ultimo obiettivo raggiunto (per la HUD). */
    private final Map<UUID, Integer> goalDone = new HashMap<>();

    /** Dimensione dell'obiettivo del mestiere; 0 = spento. */
    public int goalSize() {
        return Math.max(0, city.settings().raw().getInt("hud.obiettivo"));
    }

    /** Che cosa si conta per quel mestiere (RACCOLTI, PESCATI...); null se il mestiere non e' pagato. */
    public String goalVerb(String jobId) {
        if (!rates.containsKey(jobId)) {
            return null;
        }
        return switch (jobId) {
            case "coltivatore" -> "RACCOLTI";
            case "pescatore" -> "PESCATI";
            case "minatore" -> "SCAVATI";
            case "boscaiolo" -> "TAGLIATI";
            case "cacciatore" -> "CACCIATI";
            case "allevatore" -> "ALLEVATI";
            default -> "LAVORI";
        };
    }

    public int goalProgress(UUID id) {
        return goalDone.getOrDefault(id, 0);
    }
    /** Per giocatore: inizio finestra oraria e guadagno nella finestra. */
    private final Map<UUID, long[]> window = new HashMap<>();
    private final Map<UUID, Long> milked = new HashMap<>();
    private long hourlyCap;
    private BukkitTask payer;

    private final it.adryh.scirocca.core.vip.VipModule vips;

    public WorkModule(City city, JobService jobs, it.adryh.scirocca.core.vip.VipModule vips) {
        this.vips = vips;
        this.city = city;
        this.jobs = jobs;
        this.coins = new Coins(city.plugin());
    }

    @Override
    public String id() {
        return "mestieri-manuali";
    }

    @Override
    public Set<String> dependsOn() {
        return Set.of("lavori");
    }

    @Override
    public void enable() {
        var config = CitySettings.load(city.plugin(), "paghe.yml").raw();
        hourlyCap = Math.round(config.getDouble("limite-orario", 400) * 100);
        long period = Math.max(10, config.getInt("intervallo-secondi", 60)) * 20L;
        rates.clear();
        blockKeys.clear();
        ConfigurationSection section = config.getConfigurationSection("lavori");
        if (section != null) {
            for (String job : section.getKeys(false)) {
                ConfigurationSection actions = section.getConfigurationSection(job);
                if (actions == null) {
                    continue;
                }
                Map<String, Long> table = new HashMap<>();
                for (String key : actions.getKeys(false)) {
                    table.put(key, Math.round(actions.getDouble(key) * 100));
                    if (key.startsWith("blocco:")) {
                        blockKeys.add(key);
                    }
                }
                rates.put(job, table);
            }
        }
        Bukkit.getPluginManager().registerEvents(this, city.plugin());
        payer = Bukkit.getScheduler().runTaskTimer(city.plugin(), this::payAll, period, period);
    }

    @Override
    public void disable() {
        if (payer != null) {
            payer.cancel();
            payer = null;
        }
        HandlerList.unregisterAll(this);
        for (Player player : Bukkit.getOnlinePlayers()) {
            pay(player);
        }
        unpaid.clear();
        window.clear();
        placed.clear();
        milked.clear();
    }

    // ---- guadagni ----

    /** Registra il guadagno di un'azione, se il lavoro di chi la compie la paga. */
    private void earn(Player player, String key, int times) {
        Job job = jobs.of(player.getUniqueId());
        Map<String, Long> table = rates.get(job.id());
        Long cents = table == null ? null : table.get(key);
        if (cents == null || cents <= 0 || times <= 0) {
            return;
        }
        long amount = cents * times;
        long now = System.currentTimeMillis();
        long[] slot = window.computeIfAbsent(player.getUniqueId(), uuid -> new long[] {now, 0});
        if (now - slot[0] > 3_600_000L) {
            slot[0] = now;
            slot[1] = 0;
        }
        if (slot[1] + amount > hourlyCap) {
            player.sendActionBar(city.messages().get("work-cap"));
            return;
        }
        slot[1] += amount;
        int size = goalSize();
        if (size > 0) {
            int done = goalDone.merge(player.getUniqueId(), times, Integer::sum);
            if (done >= size) {
                goalDone.put(player.getUniqueId(), done % size);
                int bonus = Math.max(0, city.settings().raw().getInt("hud.obiettivo-bonus"));
                if (bonus > 0) {
                    Coins.give(player, coins.coin(bonus));
                }
                player.playSound(player.getLocation(), org.bukkit.Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.4f);
                city.send(player, "role-info", Placeholder.unparsed("msg", "Obiettivo del mestiere raggiunto!"
                        + (bonus > 0 ? " Ricevi " + bonus + " monete di bonus." : "")));
            }
        }
        amount = vips.boost(player, amount);
        unpaid.merge(player.getUniqueId(), amount, Long::sum);
        player.sendActionBar(city.messages().get("work-earn",
                Placeholder.unparsed("amount", String.format(java.util.Locale.ITALY, "%.2f", amount / 100.0)),
                Placeholder.unparsed("job", job.name())));
    }

    private void payAll() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            pay(player);
        }
    }

    /** Consegna le monete d'oro guadagnate (a pezzi interi); i centesimi restano da parte. */
    private void pay(Player player) {
        Long hundredths = unpaid.get(player.getUniqueId());
        if (hundredths == null || hundredths < 100) {
            return;
        }
        int whole = (int) (hundredths / 100);
        unpaid.put(player.getUniqueId(), hundredths % 100);
        Coins.give(player, coins.coin(whole));
        city.send(player, "work-paid", Placeholder.unparsed("amount", Integer.toString(whole)));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        goalDone.remove(event.getPlayer().getUniqueId());
        pay(event.getPlayer());
        unpaid.remove(event.getPlayer().getUniqueId());
        window.remove(event.getPlayer().getUniqueId());
    }

    // ---- azioni ----

    private static String blockKey(Material type) {
        return Tag.LOGS.isTagged(type) ? "blocco:LOG" : "blocco:" + type.name();
    }

    private static String where(Block block) {
        return block.getWorld().getUID() + ":" + block.getX() + "," + block.getY() + "," + block.getZ();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Block block = event.getBlockPlaced();
        if (blockKeys.contains(blockKey(block.getType())) || blockKeys.contains("blocco:" + block.getType().name())) {
            if (placed.size() > 100_000) {
                placed.clear();
            }
            placed.add(where(block));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        Block block = event.getBlock();
        if (block.getBlockData() instanceof Ageable crop) {
            if (crop.getAge() == crop.getMaximumAge()) {
                earn(player, "raccolto:" + block.getType().name(), 1);
            }
            return;
        }
        if (placed.remove(where(block))) {
            return;
        }
        earn(player, "blocco:" + block.getType().name(), 1);
        if (Tag.LOGS.isTagged(block.getType())) {
            earn(player, "blocco:LOG", 1);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMilk(PlayerInteractEntityEvent event) {
        Entity entity = event.getRightClicked();
        ItemStack hand = event.getPlayer().getInventory().getItem(event.getHand());
        if (!(entity instanceof Cow cow) || hand == null || hand.getType() != Material.BUCKET || !cow.isAdult()) {
            return;
        }
        long now = System.currentTimeMillis();
        if (milked.getOrDefault(cow.getUniqueId(), 0L) + 120_000L > now) {
            return;
        }
        if (milked.size() > 5000) {
            milked.clear();
        }
        milked.put(cow.getUniqueId(), now);
        earn(event.getPlayer(), "mungi", 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onShear(PlayerShearEntityEvent event) {
        if (event.getEntity() instanceof Sheep) {
            earn(event.getPlayer(), "tosa", 1);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreed(EntityBreedEvent event) {
        if (event.getBreeder() instanceof Player breeder) {
            earn(breeder, "alleva:" + event.getEntityType().name(), 1);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFish(PlayerFishEvent event) {
        if (event.getState() != PlayerFishEvent.State.CAUGHT_FISH) {
            return;
        }
        if (event.getCaught() instanceof Item caught) {
            earn(event.getPlayer(), "pesca:" + caught.getItemStack().getType().name(), 1);
        }
        earn(event.getPlayer(), "pesca", 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onKill(EntityDeathEvent event) {
        Player killer = event.getEntity().getKiller();
        if (killer == null || !(event.getEntity() instanceof Animals animal) || !animal.isAdult()
                || (animal instanceof Tameable pet && pet.isTamed())) {
            return;
        }
        earn(killer, "caccia:" + animal.getType().name(), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCraft(CraftItemEvent event) {
        if (!(event.getWhoClicked() instanceof Player player) || event.getRecipe() == null) {
            return;
        }
        ItemStack result = event.getRecipe().getResult();
        int crafts = 1;
        if (event.isShiftClick()) {
            crafts = Integer.MAX_VALUE;
            for (ItemStack ingredient : event.getInventory().getMatrix()) {
                if (ingredient != null && !ingredient.getType().isAir()) {
                    crafts = Math.min(crafts, ingredient.getAmount());
                }
            }
            if (crafts == Integer.MAX_VALUE) {
                crafts = 1;
            }
        }
        earn(player, "crea:" + result.getType().name(), crafts * Math.max(1, result.getAmount()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSmelt(FurnaceExtractEvent event) {
        earn(event.getPlayer(), "forgia:" + event.getItemType().name(), event.getItemAmount());
    }
}
