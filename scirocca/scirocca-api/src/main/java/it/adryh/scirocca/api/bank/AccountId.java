package it.adryh.scirocca.api.bank;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** Identificatore di un conto: giocatori, sistema e in futuro aziende o fazioni. */
public record AccountId(String value) {

    private static final String PLAYER_PREFIX = "player:";

    /** Tesoreria cittadina: è l'unico conto che può andare in negativo (emette moneta). */
    public static final AccountId TREASURY = new AccountId("system:treasury");

    public AccountId {
        Objects.requireNonNull(value, "value");
        if (value.isBlank() || value.length() > 64) {
            throw new IllegalArgumentException("AccountId non valido: " + value);
        }
    }

    public static AccountId player(UUID uuid) {
        return new AccountId(PLAYER_PREFIX + uuid);
    }

    public Optional<UUID> playerUuid() {
        if (!value.startsWith(PLAYER_PREFIX)) {
            return Optional.empty();
        }
        return Optional.of(UUID.fromString(value.substring(PLAYER_PREFIX.length())));
    }
}
