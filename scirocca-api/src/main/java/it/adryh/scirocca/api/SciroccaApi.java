package it.adryh.scirocca.api;

import it.adryh.scirocca.api.bank.BankService;
import it.adryh.scirocca.api.interaction.InteractionService;
import it.adryh.scirocca.api.module.ModuleRegistry;
import it.adryh.scirocca.api.text.Theme;
import java.util.concurrent.Executor;

/**
 * Punto di ingresso per i moduli esterni. Si ottiene dal ServicesManager di Bukkit:
 * {@code getServer().getServicesManager().load(SciroccaApi.class)}.
 */
public interface SciroccaApi {

    ModuleRegistry modules();

    BankService bank();

    InteractionService interactions();

    Theme theme();

    /**
     * Esegue codice sul thread principale del server. Va usato per toccare mondo,
     * entità e inventari nelle callback dei futures del database.
     * Durante lo spegnimento i task vengono scartati.
     */
    Executor mainThread();
}
