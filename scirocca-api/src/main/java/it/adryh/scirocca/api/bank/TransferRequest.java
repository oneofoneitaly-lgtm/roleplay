package it.adryh.scirocca.api.bank;

import java.util.Objects;
import java.util.UUID;

/**
 * Richiesta di trasferimento. L'{@code id} è una chiave di idempotenza: la stessa richiesta
 * inviata due volte (doppio click, lag) viene eseguita una volta sola.
 */
public record TransferRequest(
        UUID id,
        AccountId from,
        AccountId to,
        long amountCents,
        TransactionType type,
        String reason) {

    public static final int MAX_REASON_LENGTH = 128;

    public TransferRequest {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(type, "type");
        reason = reason == null ? "" : reason.strip();
        if (reason.length() > MAX_REASON_LENGTH) {
            reason = reason.substring(0, MAX_REASON_LENGTH);
        }
        if (amountCents <= 0) {
            throw new IllegalArgumentException("L'importo deve essere positivo");
        }
        if (from.equals(to)) {
            throw new IllegalArgumentException("Mittente e destinatario coincidono");
        }
    }

    public static TransferRequest of(AccountId from, AccountId to, long amountCents,
                                     TransactionType type, String reason) {
        return new TransferRequest(UUID.randomUUID(), from, to, amountCents, type, reason);
    }
}
