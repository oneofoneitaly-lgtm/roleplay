package it.adryh.scirocca.core.bank;

import it.adryh.scirocca.api.bank.Account;
import it.adryh.scirocca.api.bank.AccountId;
import it.adryh.scirocca.api.bank.Transaction;
import it.adryh.scirocca.api.bank.TransactionType;
import it.adryh.scirocca.api.bank.TransferRequest;
import it.adryh.scirocca.api.bank.TransferResult;
import it.adryh.scirocca.core.db.Dialect;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * SQL della banca. I metodi sono sincroni e ricevono la connessione: il chiamante
 * decide thread e transazione. {@link #transfer} richiede una transazione aperta.
 */
public final class JdbcBankRepository {

    private final Dialect dialect;

    public JdbcBankRepository(Dialect dialect) {
        this.dialect = dialect;
    }

    public void createSchema(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS sc_account (
                        id VARCHAR(64) NOT NULL PRIMARY KEY,
                        name VARCHAR(32) NOT NULL,
                        name_lower VARCHAR(32) NOT NULL,
                        balance BIGINT NOT NULL,
                        is_system INTEGER NOT NULL,
                        updated_at BIGINT NOT NULL
                    )""");
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS sc_transaction (
                        id VARCHAR(36) NOT NULL PRIMARY KEY,
                        from_id VARCHAR(64) NOT NULL,
                        to_id VARCHAR(64) NOT NULL,
                        amount BIGINT NOT NULL,
                        type VARCHAR(24) NOT NULL,
                        reason VARCHAR(128) NOT NULL,
                        created_at BIGINT NOT NULL
                    )""");
            statement.execute("CREATE INDEX IF NOT EXISTS sc_account_name ON sc_account (name_lower)");
            statement.execute("CREATE INDEX IF NOT EXISTS sc_tx_from ON sc_transaction (from_id, created_at)");
            statement.execute("CREATE INDEX IF NOT EXISTS sc_tx_to ON sc_transaction (to_id, created_at)");
        }
        insertAccountIfAbsent(connection, AccountId.TREASURY, "Tesoreria", true);
    }

    /** Idempotente: l'accredito iniziale avviene solo quando il conto viene creato. */
    public Account openAccount(Connection connection, AccountId id, String name, long startingBalanceCents)
            throws SQLException {
        boolean created = insertAccountIfAbsent(connection, id, name, false);
        if (!created) {
            try (PreparedStatement update = connection.prepareStatement(
                    "UPDATE sc_account SET name = ?, name_lower = ?, updated_at = ? WHERE id = ?")) {
                update.setString(1, name);
                update.setString(2, name.toLowerCase(Locale.ROOT));
                update.setLong(3, System.currentTimeMillis());
                update.setString(4, id.value());
                update.executeUpdate();
            }
        } else if (startingBalanceCents > 0) {
            UUID openingId = UUID.nameUUIDFromBytes(
                    ("opening:" + id.value()).getBytes(StandardCharsets.UTF_8));
            transfer(connection, new TransferRequest(openingId, AccountId.TREASURY, id,
                    startingBalanceCents, TransactionType.OPENING, "Apertura conto"));
        }
        return find(connection, id).orElseThrow(
                () -> new SQLException("Conto non trovato dopo la creazione: " + id.value()));
    }

    private boolean insertAccountIfAbsent(Connection connection, AccountId id, String name, boolean system)
            throws SQLException {
        try (PreparedStatement insert = connection.prepareStatement(dialect.insertIgnore()
                + " sc_account (id, name, name_lower, balance, is_system, updated_at)"
                + " VALUES (?, ?, ?, 0, ?, ?)")) {
            insert.setString(1, id.value());
            insert.setString(2, name);
            insert.setString(3, name.toLowerCase(Locale.ROOT));
            insert.setInt(4, system ? 1 : 0);
            insert.setLong(5, System.currentTimeMillis());
            return insert.executeUpdate() == 1;
        }
    }

    public Optional<Account> find(Connection connection, AccountId id) throws SQLException {
        try (PreparedStatement select = connection.prepareStatement(
                "SELECT id, name, balance FROM sc_account WHERE id = ?")) {
            select.setString(1, id.value());
            return readAccount(select);
        }
    }

    public Optional<Account> findByName(Connection connection, String name) throws SQLException {
        try (PreparedStatement select = connection.prepareStatement(
                "SELECT id, name, balance FROM sc_account WHERE name_lower = ? AND is_system = 0"
                        + " ORDER BY updated_at DESC LIMIT 1")) {
            select.setString(1, name.toLowerCase(Locale.ROOT));
            return readAccount(select);
        }
    }

    private Optional<Account> readAccount(PreparedStatement select) throws SQLException {
        try (ResultSet rows = select.executeQuery()) {
            if (!rows.next()) {
                return Optional.empty();
            }
            return Optional.of(new Account(new AccountId(rows.getString("id")),
                    rows.getString("name"), rows.getLong("balance")));
        }
    }

    /**
     * Trasferimento atomico. Se l'esito non è SUCCESS la transazione viene annullata qui,
     * così non resta alcuna scrittura parziale.
     */
    public TransferResult transfer(Connection connection, TransferRequest request) throws SQLException {
        // La riga del registro è inserita per prima: la chiave primaria blocca i duplicati concorrenti.
        try {
            insertLedger(connection, request);
        } catch (SQLException e) {
            connection.rollback();
            if (exists(connection, "SELECT 1 FROM sc_transaction WHERE id = ?", request.id().toString())) {
                return new TransferResult(TransferResult.Status.DUPLICATE, 0);
            }
            throw e;
        }

        // I conti si aggiornano sempre nello stesso ordine per ridurre i deadlock su MariaDB.
        boolean debitFirst = request.from().value().compareTo(request.to().value()) < 0;
        TransferResult.Status status = debitFirst ? debit(connection, request) : credit(connection, request);
        if (status == TransferResult.Status.SUCCESS) {
            status = debitFirst ? credit(connection, request) : debit(connection, request);
        }
        if (status != TransferResult.Status.SUCCESS) {
            connection.rollback();
            return new TransferResult(status, 0);
        }
        long senderBalance = find(connection, request.from())
                .map(Account::balanceCents)
                .orElseThrow(() -> new SQLException("Mittente scomparso durante la transazione"));
        return new TransferResult(TransferResult.Status.SUCCESS, senderBalance);
    }

    private void insertLedger(Connection connection, TransferRequest request) throws SQLException {
        try (PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO sc_transaction (id, from_id, to_id, amount, type, reason, created_at)"
                        + " VALUES (?, ?, ?, ?, ?, ?, ?)")) {
            insert.setString(1, request.id().toString());
            insert.setString(2, request.from().value());
            insert.setString(3, request.to().value());
            insert.setLong(4, request.amountCents());
            insert.setString(5, request.type().name());
            insert.setString(6, request.reason());
            insert.setLong(7, System.currentTimeMillis());
            insert.executeUpdate();
        }
    }

    private TransferResult.Status debit(Connection connection, TransferRequest request) throws SQLException {
        // Controllo del saldo e addebito nella stessa istruzione: niente finestra per spendere due volte.
        try (PreparedStatement update = connection.prepareStatement(
                "UPDATE sc_account SET balance = balance - ? WHERE id = ? AND (balance >= ? OR is_system = 1)")) {
            update.setLong(1, request.amountCents());
            update.setString(2, request.from().value());
            update.setLong(3, request.amountCents());
            if (update.executeUpdate() == 1) {
                return TransferResult.Status.SUCCESS;
            }
        }
        return exists(connection, "SELECT 1 FROM sc_account WHERE id = ?", request.from().value())
                ? TransferResult.Status.INSUFFICIENT_FUNDS
                : TransferResult.Status.UNKNOWN_ACCOUNT;
    }

    private TransferResult.Status credit(Connection connection, TransferRequest request) throws SQLException {
        try (PreparedStatement update = connection.prepareStatement(
                "UPDATE sc_account SET balance = balance + ? WHERE id = ?")) {
            update.setLong(1, request.amountCents());
            update.setString(2, request.to().value());
            return update.executeUpdate() == 1
                    ? TransferResult.Status.SUCCESS
                    : TransferResult.Status.UNKNOWN_ACCOUNT;
        }
    }

    private boolean exists(Connection connection, String sql, String parameter) throws SQLException {
        try (PreparedStatement select = connection.prepareStatement(sql)) {
            select.setString(1, parameter);
            try (ResultSet rows = select.executeQuery()) {
                return rows.next();
            }
        }
    }

    public List<Transaction> history(Connection connection, AccountId id, int limit) throws SQLException {
        try (PreparedStatement select = connection.prepareStatement(
                "SELECT id, from_id, to_id, amount, type, reason, created_at FROM sc_transaction"
                        + " WHERE from_id = ? OR to_id = ? ORDER BY created_at DESC LIMIT ?")) {
            select.setString(1, id.value());
            select.setString(2, id.value());
            select.setInt(3, Math.max(1, Math.min(100, limit)));
            try (ResultSet rows = select.executeQuery()) {
                List<Transaction> result = new ArrayList<>();
                while (rows.next()) {
                    result.add(new Transaction(
                            UUID.fromString(rows.getString("id")),
                            new AccountId(rows.getString("from_id")),
                            new AccountId(rows.getString("to_id")),
                            rows.getLong("amount"),
                            TransactionType.valueOf(rows.getString("type")),
                            rows.getString("reason"),
                            Instant.ofEpochMilli(rows.getLong("created_at"))));
                }
                return result;
            }
        }
    }
}
