package it.adryh.scirocca.core;

import it.adryh.scirocca.api.SciroccaApi;
import it.adryh.scirocca.api.bank.BankService;
import it.adryh.scirocca.api.interaction.InteractionService;
import it.adryh.scirocca.api.module.ModuleRegistry;
import it.adryh.scirocca.api.text.Theme;
import it.adryh.scirocca.core.bank.BankModule;
import it.adryh.scirocca.core.bank.BankServiceImpl;
import it.adryh.scirocca.core.bank.JdbcBankRepository;
import it.adryh.scirocca.core.db.Database;
import it.adryh.scirocca.core.db.DatabaseSettings;
import it.adryh.scirocca.core.interaction.InteractionModule;
import it.adryh.scirocca.core.interaction.InteractionServiceImpl;
import it.adryh.scirocca.core.module.ModuleManager;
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
        theme = new Theme(getConfig().getBoolean("branding.resource-pack-icons", false));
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

        // Pubblicata subito: i plugin dipendenti si registrano nel loro onEnable.
        getServer().getServicesManager().register(SciroccaApi.class, this, this, ServicePriority.Normal);

        long startedAt = System.nanoTime();
        database.start(bank::initialize).whenCompleteAsync((ignored, error) -> {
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
