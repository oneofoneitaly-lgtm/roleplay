package it.adryh.scirocca.api.bank;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * Banca asincrona. I futures si completano su un thread del database:
 * usare {@code whenCompleteAsync(..., api.mainThread())} prima di toccare il gioco.
 */
public interface BankService {

    /** Crea il conto (con il saldo iniziale) se non esiste, altrimenti aggiorna il nome. */
    CompletableFuture<Account> openAccount(AccountId id, String name);

    CompletableFuture<Optional<Account>> find(AccountId id);

    /** Ricerca per nome, senza distinzione tra maiuscole e minuscole. */
    CompletableFuture<Optional<Account>> findByName(String name);

    CompletableFuture<TransferResult> transfer(TransferRequest request);

    /** Movimenti in entrata e uscita, dal più recente. */
    CompletableFuture<List<Transaction>> history(AccountId id, int limit);
}
