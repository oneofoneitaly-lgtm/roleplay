package it.adryh.scirocca.api.bank;

/** {@code senderBalanceCents} è significativo solo con {@link Status#SUCCESS}. */
public record TransferResult(Status status, long senderBalanceCents) {

    public enum Status {
        SUCCESS,
        INSUFFICIENT_FUNDS,
        UNKNOWN_ACCOUNT,
        DUPLICATE
    }

    public boolean successful() {
        return status == Status.SUCCESS;
    }
}
