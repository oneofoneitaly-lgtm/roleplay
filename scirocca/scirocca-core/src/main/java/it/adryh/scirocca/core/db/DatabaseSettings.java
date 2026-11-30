package it.adryh.scirocca.core.db;

import java.io.File;
import java.util.Locale;
import org.bukkit.configuration.file.FileConfiguration;

public record DatabaseSettings(
        Dialect dialect, String jdbcUrl, String user, String password, int poolSize) {

    public static DatabaseSettings from(FileConfiguration config, File dataFolder) {
        String type = config.getString("database.type", "sqlite").toLowerCase(Locale.ROOT);
        return switch (type) {
            case "sqlite" -> new DatabaseSettings(
                    Dialect.SQLITE,
                    "jdbc:sqlite:" + new File(dataFolder, "scirocca.db").getAbsolutePath(),
                    "", "",
                    // SQLite ammette un solo scrittore: una connessione evita errori "database is locked".
                    1);
            case "mariadb" -> new DatabaseSettings(
                    Dialect.MARIADB,
                    "jdbc:mariadb://" + config.getString("database.host", "127.0.0.1")
                            + ":" + config.getInt("database.port", 3306)
                            + "/" + config.getString("database.name", "scirocca"),
                    config.getString("database.user", "scirocca"),
                    config.getString("database.password", ""),
                    Math.max(2, Math.min(32, config.getInt("database.pool-size", 8))));
            default -> throw new IllegalArgumentException(
                    "database.type deve essere 'sqlite' o 'mariadb', trovato: " + type);
        };
    }
}
