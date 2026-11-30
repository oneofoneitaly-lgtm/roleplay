package it.adryh.scirocca.api.bank;

import java.time.Instant;
import java.util.UUID;

/** Riga immutabile del registro: non si modifica e non si cancella mai. */
public record Transaction(
        UUID id,
        AccountId from,
        AccountId to,
        long amountCents,
        TransactionType type,
        String reason,
        Instant createdAt) {
}
