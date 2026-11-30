package it.adryh.scirocca.core.db;

/** Le poche differenze SQL tra i database supportati. */
public enum Dialect {
    SQLITE("org.sqlite.JDBC", "INSERT OR IGNORE INTO"),
    MARIADB("org.mariadb.jdbc.Driver", "INSERT IGNORE INTO");

    private final String driverClass;
    private final String insertIgnore;

    Dialect(String driverClass, String insertIgnore) {
        this.driverClass = driverClass;
        this.insertIgnore = insertIgnore;
    }

    public String driverClass() {
        return driverClass;
    }

    public String insertIgnore() {
        return insertIgnore;
    }
}
