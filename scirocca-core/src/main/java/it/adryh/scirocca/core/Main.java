package it.adryh.scirocca.core;

import it.adryh.scirocca.api.SciroccaApi;
import it.adryh.scirocca.api.bank.BankService;
import it.adryh.scirocca.api.interaction.InteractionService;
import it.adryh.scirocca.api.module.ModuleRegistry;
import it.adryh.scirocca.api.text.Theme;
import it.adryh.scirocca.core.bank.AtmModule;
import it.adryh.scirocca.core.bank.BankModule;
import it.adryh.scirocca.core.bank.BankServiceImpl;
import it.adryh.scirocca.core.bank.JdbcBankRepository;
import it.adryh.scirocca.core.city.City;
import it.adryh.scirocca.core.city.CityRepository;
import it.adryh.scirocca.core.city.CitySettings;
import it.adryh.scirocca.core.city.Items;
import it.adryh.scirocca.core.city.Places;
import it.adryh.scirocca.core.city.WeaponsSetup;
import it.adryh.scirocca.core.db.Database;
import it.adryh.scirocca.core.db.DatabaseSettings;
import it.adryh.scirocca.core.gang.GangModule;
import it.adryh.scirocca.core.gang.GangService;
import it.adryh.scirocca.core.hud.HudModule;
import it.adryh.scirocca.core.interaction.InteractionModule;
import it.adryh.scirocca.core.interaction.InteractionServiceImpl;
import it.adryh.scirocca.core.jobs.JobService;
import it.adryh.scirocca.core.jobs.JobsModule;
import it.adryh.scirocca.core.jobs.Restraints;
import it.adryh.scirocca.core.medic.MedicModule;
import it.adryh.scirocca.core.roles.CommerceModule;
import it.adryh.scirocca.core.roles.MestieriModule;
import it.adryh.scirocca.core.roles.FiliereModule;
import it.adryh.scirocca.core.roles.GuidaModule;
import it.adryh.scirocca.core.roles.PouchModule;
import it.adryh.scirocca.core.roles.RegrowModule;
import it.adryh.scirocca.core.roles.SetupModule;
import it.adryh.scirocca.core.roles.WorkModule;
import it.adryh.scirocca.core.roles.ZeccaModule;
import it.adryh.scirocca.core.world.IdentityModule;
import it.adryh.scirocca.core.world.NpcModule;
import it.adryh.scirocca.core.anticheat.AnticheatModule;
import it.adryh.scirocca.core.essentials.EssentialsModule;
import it.adryh.scirocca.core.world.HouseModule;
import it.adryh.scirocca.core.world.RegionModule;
import it.adryh.scirocca.core.world.StableModule;
import it.adryh.scirocca.core.vip.VipModule;
import it.adryh.scirocca.core.extras.ExtrasModule;
import it.adryh.scirocca.core.world.HologramModule;
import it.adryh.scirocca.core.module.ModuleManager;
import it.adryh.scirocca.core.pack.PackModule;
import it.adryh.scirocca.core.police.PoliceModule;
import it.adryh.scirocca.core.text.Messages;
import java.util.concurrent.Executor;
import java.util.logging.Level;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

/**
 * Avvio del Core: configurazione e API sul thread principale, database in background,
 * moduli attivati solo quando lo schema è pronto.
 */
public final class Main extends JavaPlugin implements SciroccaApi {

    private Theme theme;
    private Messages messages;
    private Database database;
    private ModuleManager modules;
    private BankServiceImpl bank;
    private InteractionServiceImpl interactions;
    private Executor mainThread;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        mainThread = task -> {
            if (!isEnabled()) {
                return;
            }
            if (Bukkit.isPrimaryThread()) {
                task.run();
            } else {
                Bukkit.getScheduler().runTask(this, task);
            }
        };
        CitySettings citySettings = CitySettings.load(this);
        // Con l'invio automatico della pack le icone si possono usare senza altre impostazioni.
        boolean automaticIcons = getConfig().getBoolean("modules.pack", true)
                && citySettings.flag("pack.invio-automatico") && citySettings.flag("pack.icone");
        theme = new Theme(automaticIcons || getConfig().getBoolean("branding.resource-pack-icons", false));
        messages = Messages.load(this, theme);

        DatabaseSettings settings;
        try {
            settings = DatabaseSettings.from(getConfig(), getDataFolder());
        } catch (IllegalArgumentException e) {
            getLogger().severe("config.yml non valido: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        database = new Database(settings, getLogger());
        bank = new BankServiceImpl(this, database, new JdbcBankRepository(settings.dialect()), mainThread);
        interactions = new InteractionServiceImpl(this, theme);
        modules = new ModuleManager(getLogger(),
                id -> getConfig().getBoolean("modules." + id, true));
        modules.register(new InteractionModule(this, interactions, messages));
        modules.register(new BankModule(this, bank, interactions, messages, mainThread));

        CityRepository cityRepository = new CityRepository(settings.dialect());
        City city = new City(this, citySettings, database, cityRepository, bank, interactions,
                messages, theme, new Items(this, messages), mainThread);
        registerCityModules(city);

        // Pubblicata subito: i plugin dipendenti si registrano nel loro onEnable.
        getServer().getServicesManager().register(SciroccaApi.class, this, this, ServicePriority.Normal);

        long startedAt = System.nanoTime();
        database.start(connection -> {
            bank.initialize(connection);
            return cityRepository.createSchema(connection);
        }).whenCompleteAsync((ignored, error) -> {
            if (error != null) {
                getLogger().log(Level.SEVERE, "Database non disponibile, il Core si disattiva.", error);
                getServer().getPluginManager().disablePlugin(this);
                return;
            }
            getLogger().info("Database pronto in " + (System.nanoTime() - startedAt) / 1_000_000 + " ms.");
            modules.markReady();
        }, task -> {
            // Sempre al tick successivo: così tutti i plugin hanno completato onEnable.
            if (isEnabled()) {
                Bukkit.getScheduler().runTask(this, task);
            }
        });
    }

    private void registerCityModules(City city) {
        JobService jobs = new JobService(CitySettings.load(this, "lavori.yml"));
        Restraints restraints = new Restraints(city);
        GangService gangs = new GangService();
        Places places = new Places(this);
        AtmModule atm = new AtmModule(city);
        modules.register(atm);
        VipModule vips = new VipModule(city);
        modules.register(vips);
        modules.register(new JobsModule(city, jobs, restraints, atm, () -> modules.isEnabled("atm"), places, vips));
        PoliceModule police = new PoliceModule(city, jobs, restraints, places);
        modules.register(police);
        modules.register(new MedicModule(city, jobs, restraints));
        modules.register(new MestieriModule(city, jobs));
        modules.register(new CommerceModule(city, jobs));
        WorkModule work = new WorkModule(city, jobs, vips);
        modules.register(work);
        ZeccaModule zecca = new ZeccaModule(city, jobs);
        modules.register(zecca);
        modules.register(new GuidaModule(city, jobs));
        modules.register(new PouchModule(city, jobs));
        modules.register(new RegrowModule(city));
        modules.register(new SetupModule(city));
        HologramModule holograms = new HologramModule(city);
        modules.register(holograms);
        HouseModule houses = new HouseModule(city, holograms, vips);
        modules.register(houses);
        modules.register(new ExtrasModule(city, vips));
        modules.register(new it.adryh.scirocca.core.extras.AmbientModule(city));
        it.adryh.scirocca.core.rig.RigModule rigs = new it.adryh.scirocca.core.rig.RigModule(city);
        modules.register(rigs);
        StableModule stables = new StableModule(city, vips, rigs);
        modules.register(stables);
        // Cosmetici 3D messi da parte finche' non hanno le texture: modules.register(new CosmeticsModule(city, rigs)).
        NpcModule npcs = new NpcModule(city, stables, vips, null);
        modules.register(npcs);
        zecca.setNpcSmith(npcs::isNear_fabbro);
        modules.register(new IdentityModule(city));
        modules.register(new FiliereModule(city, jobs));
        modules.register(new GangModule(city, gangs, places));
        RegionModule regions = new RegionModule(city);
        modules.register(regions);
        HudModule hud = new HudModule(city, jobs, gangs, regions);
        modules.register(hud);
        hud.setJailSource(police::jailLeftMillis);
        hud.setRentSource(houses::rentLeftMillis);
        hud.setRideSource(id -> {
            var ride = stables.rideOf(id);
            return ride == null ? null : new HudModule.Ride(ride.name(), ride.endsAt());
        });
        hud.setGoalSource(id -> {
            int size = work.goalSize();
            org.bukkit.entity.Player online = org.bukkit.Bukkit.getPlayer(id);
            String verb = online == null || size <= 0 ? null : work.goalVerb(jobs.of(id).id());
            return verb == null ? null : new HudModule.Goal(verb, work.goalProgress(id), size);
        });
        modules.register(new it.adryh.scirocca.core.barter.BarterModule(city));
        modules.register(new it.adryh.scirocca.core.tutorial.TutorialModule(city, jobs, hud, npcs, places));
        modules.register(new EssentialsModule(city, vips));
        modules.register(new AnticheatModule(city));
        modules.register(new PackModule(city));
        modules.register(new WeaponsSetup(city));
    }

    @Override
    public void onDisable() {
        if (modules != null) {
            modules.disableAll();
        }
        getServer().getServicesManager().unregisterAll(this);
        if (database != null) {
            // Attende le transazioni in corso prima di chiudere il pool.
            database.close();
        }
    }

    /** Riceve i comandi non ancora presi in carico da un modulo, oltre a /scirocca. */
    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, String @NotNull [] args) {
        if (!command.getName().equalsIgnoreCase("scirocca")) {
            messages.send(sender, "module-unavailable");
            return true;
        }
        messages.send(sender, "info-header",
                Placeholder.unparsed("version", getPluginMeta().getVersion()));
        modules.states().forEach((id, state) -> messages.send(sender, "info-module",
                Placeholder.unparsed("module", id),
                Placeholder.unparsed("state", state)));
        return true;
    }

    @Override
    public ModuleRegistry modules() {
        return modules;
    }

    @Override
    public BankService bank() {
        return bank;
    }

    @Override
    public InteractionService interactions() {
        return interactions;
    }

    @Override
    public Theme theme() {
        return theme;
    }

    @Override
    public Executor mainThread() {
        return mainThread;
    }
}
