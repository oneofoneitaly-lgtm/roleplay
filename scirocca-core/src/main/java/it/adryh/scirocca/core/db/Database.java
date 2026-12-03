package it.adryh.scirocca.core.db;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Pool HikariCP più un executor dedicato: nessuna query tocca il thread principale. */
public final class Database implements AutoCloseable {

    private static final int MAX_ATTEMPTS = 3;

    @FunctionalInterface
    public interface SqlFunction<T> {
        T apply(Connection connection) throws SQLException;
    }

    private final DatabaseSettings settings;
    private final Logger logger;
    private final ExecutorService executor;
    private volatile HikariDataSource dataSource;

    public Database(DatabaseSettings settings, Logger logger) {
        this.settings = settings;
        this.logger = logger;
        AtomicInteger threadNumber = new AtomicInteger();
        this.executor = Executors.newFixedThreadPool(settings.poolSize(), task -> {
            Thread thread = new Thread(task, "Scirocca-DB-" + threadNumber.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
    }

    /** Apre il pool ed esegue {@code schema} in una transazione, tutto fuori dal thread principale. */
    public CompletableFuture<Void> start(SqlFunction<Void> schema) {
        return CompletableFuture.runAsync(() -> {
            HikariConfig config = new HikariConfig();
            config.setPoolName("Scirocca");
            config.setJdbcUrl(settings.jdbcUrl());
            config.setDriverClassName(settings.dialect().driverClass());
            config.setMaximumPoolSize(settings.poolSize());
            config.setConnectionTimeout(10_000);
            if (settings.dialect() == Dialect.MARIADB) {
                config.setUsername(settings.user());
                config.setPassword(settings.password());
            }
            dataSource = new HikariDataSource(config);
        }, executor).thenCompose(ignored -> transaction(schema));
    }

    /** Lettura o singola istruzione in autocommit. */
    public <T> CompletableFuture<T> query(SqlFunction<T> work) {
        return CompletableFuture.supplyAsync(() -> {
            try (Connection connection = connection()) {
                return work.apply(connection);
            } catch (SQLException e) {
                throw new DatabaseException("Query fallita", e);
            }
        }, executor);
    }

    /**
     * Transazione con rollback automatico. In caso di deadlock o conflitto di serializzazione
     * (SQLState 40xxx) riprova, quindi {@code work} non deve avere effetti fuori dal database.
     */
    public <T> CompletableFuture<T> transaction(SqlFunction<T> work) {
        return CompletableFuture.supplyAsync(() -> {
            for (int attempt = 1; ; attempt++) {
                try {
                    return runTransaction(work);
                } catch (SQLException e) {
                    boolean retryable = e.getSQLState() != null && e.getSQLState().startsWith("40");
                    if (!retryable || attempt >= MAX_ATTEMPTS) {
                        throw new DatabaseException("Transazione fallita", e);
                    }
                    logger.warning("Conflitto sul database, tentativo " + (attempt + 1));
                }
            }
        }, executor);
    }

    private <T> T runTransaction(SqlFunction<T> work) throws SQLException {
        try (Connection connection = connection()) {
            connection.setAutoCommit(false);
            try {
                T result = work.apply(connection);
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(true);
            }
        }
    }

    private Connection connection() throws SQLException {
        HikariDataSource source = dataSource;
        if (source == null) {
            throw new SQLException("Database non ancora avviato");
        }
        return source.getConnection();
    }

    @Override
    public void close() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(15, TimeUnit.SECONDS)) {
                logger.warning("Operazioni sul database ancora in corso dopo 15 s: interrotte.");
                executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            executor.shutdownNow();
        }
        if (dataSource != null) {
            try {
                dataSource.close();
            } catch (RuntimeException e) {
                logger.log(Level.WARNING, "Errore nella chiusura del pool", e);
            }
        }
    }
}
