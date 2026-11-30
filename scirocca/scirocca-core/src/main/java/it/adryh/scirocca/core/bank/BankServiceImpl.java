package it.adryh.scirocca.core.bank;

import it.adryh.scirocca.api.bank.Account;
import it.adryh.scirocca.api.bank.AccountId;
import it.adryh.scirocca.api.bank.BankService;
import it.adryh.scirocca.api.bank.BankTransferEvent;
import it.adryh.scirocca.api.bank.Money;
import it.adryh.scirocca.api.bank.Transaction;
import it.adryh.scirocca.api.bank.TransferRequest;
import it.adryh.scirocca.api.bank.TransferResult;
import it.adryh.scirocca.core.db.Database;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

public final class BankServiceImpl implements BankService {

    private final JavaPlugin plugin;
    private final Database database;
    private final JdbcBankRepository repository;
    private final Executor mainThread;

    public BankServiceImpl(JavaPlugin plugin, Database database, JdbcBankRepository repository,
                           Executor mainThread) {
        this.plugin = plugin;
        this.database = database;
        this.repository = repository;
        this.mainThread = mainThread;
    }

    /** Crea tabelle e tesoreria. Chiamato da {@link Database#start}. */
    public Void initialize(Connection connection) throws SQLException {
        repository.createSchema(connection);
        return null;
    }

    @Override
    public CompletableFuture<Account> openAccount(AccountId id, String name) {
        // Il bonus di apertura spetta solo alle persone, non alle casse (gang, enti).
        long startingBalance = id.playerUuid().isEmpty() ? 0
                : Money.parse(plugin.getConfig().getString("bank.starting-balance", "250.00")).orElse(0);
        return database.transaction(
                connection -> repository.openAccount(connection, id, name, startingBalance));
    }

    @Override
    public CompletableFuture<Optional<Account>> find(AccountId id) {
        return database.query(connection -> repository.find(connection, id));
    }

    @Override
    public CompletableFuture<Optional<Account>> findByName(String name) {
        return database.query(connection -> repository.findByName(connection, name));
    }

    @Override
    public CompletableFuture<TransferResult> transfer(TransferRequest request) {
        return database.transaction(connection -> repository.transfer(connection, request))
                .thenApply(result -> {
                    if (result.successful()) {
                        mainThread.execute(() ->
                                Bukkit.getPluginManager().callEvent(new BankTransferEvent(request)));
                    }
                    return result;
                });
    }

    @Override
    public CompletableFuture<List<Transaction>> history(AccountId id, int limit) {
        return database.query(connection -> repository.history(connection, id, limit));
    }
}
