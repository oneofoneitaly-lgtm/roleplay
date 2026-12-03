package it.adryh.scirocca.core.city;

import it.adryh.scirocca.core.db.Dialect;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;

/**
 * SQL di carte, lavori, detenuti e gang. Come per la banca, i metodi sono sincroni:
 * il chiamante decide thread e transazione.
 */
public final class CityRepository {

    public record GangRow(String id, String name, String tag) {
    }

    public record MemberRow(UUID uuid, String gangId, int rank, String name) {
    }

    public record KitState(boolean claimed, boolean bossTaken, int memberKits) {
    }

    public enum KitClaim { BOSS, MEMBER, ALREADY, EMPTY }

    private final Dialect dialect;

    public CityRepository(Dialect dialect) {
        this.dialect = dialect;
    }

    public Void createSchema(Connection connection) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS sc_card (
                        id VARCHAR(36) NOT NULL PRIMARY KEY,
                        owner VARCHAR(36) NOT NULL,
                        active INTEGER NOT NULL,
                        issued_at BIGINT NOT NULL
                    )""");
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS sc_citizen (
                        uuid VARCHAR(36) NOT NULL PRIMARY KEY,
                        job VARCHAR(32) NOT NULL
                    )""");
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS sc_jail (
                        uuid VARCHAR(36) NOT NULL PRIMARY KEY,
                        release_at BIGINT NOT NULL
                    )""");
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS sc_gang (
                        id VARCHAR(36) NOT NULL PRIMARY KEY,
                        name VARCHAR(16) NOT NULL,
                        name_lower VARCHAR(16) NOT NULL UNIQUE,
                        tag VARCHAR(5) NOT NULL UNIQUE
                    )""");
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS sc_gang_member (
                        uuid VARCHAR(36) NOT NULL PRIMARY KEY,
                        gang_id VARCHAR(36) NOT NULL,
                        gang_rank INTEGER NOT NULL,
                        name VARCHAR(16) NOT NULL
                    )""");
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS sc_gang_info (
                        gang_id VARCHAR(36) NOT NULL PRIMARY KEY,
                        color VARCHAR(7) NOT NULL
                    )""");
            statement.execute("""
                    CREATE TABLE IF NOT EXISTS sc_gang_kit (
                        gang_id VARCHAR(36) NOT NULL,
                        uuid VARCHAR(36) NOT NULL,
                        boss INTEGER NOT NULL,
                        claimed_at BIGINT NOT NULL,
                        PRIMARY KEY (gang_id, uuid)
                    )""");
            statement.execute("CREATE INDEX IF NOT EXISTS sc_card_owner ON sc_card (owner)");
        }
        return null;
    }

    // ---- carte ----

    public int countCards(Connection connection, UUID owner) throws SQLException {
        try (PreparedStatement select = connection.prepareStatement(
                "SELECT COUNT(*) FROM sc_card WHERE owner = ?")) {
            select.setString(1, owner.toString());
            try (ResultSet rows = select.executeQuery()) {
                return rows.next() ? rows.getInt(1) : 0;
            }
        }
    }

    /** Emette una carta e invalida le precedenti. Va eseguito in transazione. */
    public Void issueCard(Connection connection, UUID cardId, UUID owner, long now) throws SQLException {
        blockCards(connection, owner);
        try (PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO sc_card (id, owner, active, issued_at) VALUES (?, ?, 1, ?)")) {
            insert.setString(1, cardId.toString());
            insert.setString(2, owner.toString());
            insert.setLong(3, now);
            insert.executeUpdate();
        }
        return null;
    }

    public int blockCards(Connection connection, UUID owner) throws SQLException {
        try (PreparedStatement update = connection.prepareStatement(
                "UPDATE sc_card SET active = 0 WHERE owner = ? AND active = 1")) {
            update.setString(1, owner.toString());
            return update.executeUpdate();
        }
    }

    public boolean isCardValid(Connection connection, UUID cardId, UUID owner) throws SQLException {
        try (PreparedStatement select = connection.prepareStatement(
                "SELECT 1 FROM sc_card WHERE id = ? AND owner = ? AND active = 1")) {
            select.setString(1, cardId.toString());
            select.setString(2, owner.toString());
            try (ResultSet rows = select.executeQuery()) {
                return rows.next();
            }
        }
    }

    // ---- lavori ----

    public Optional<String> findJob(Connection connection, UUID uuid) throws SQLException {
        try (PreparedStatement select = connection.prepareStatement(
                "SELECT job FROM sc_citizen WHERE uuid = ?")) {
            select.setString(1, uuid.toString());
            try (ResultSet rows = select.executeQuery()) {
                return rows.next() ? Optional.of(rows.getString(1)) : Optional.empty();
            }
        }
    }

    public Void saveJob(Connection connection, UUID uuid, String job) throws SQLException {
        try (PreparedStatement insert = connection.prepareStatement(
                dialect.insertIgnore() + " sc_citizen (uuid, job) VALUES (?, ?)")) {
            insert.setString(1, uuid.toString());
            insert.setString(2, job);
            insert.executeUpdate();
        }
        try (PreparedStatement update = connection.prepareStatement(
                "UPDATE sc_citizen SET job = ? WHERE uuid = ?")) {
            update.setString(1, job);
            update.setString(2, uuid.toString());
            update.executeUpdate();
        }
        return null;
    }

    // ---- detenuti ----

    public OptionalLong findSentence(Connection connection, UUID uuid) throws SQLException {
        try (PreparedStatement select = connection.prepareStatement(
                "SELECT release_at FROM sc_jail WHERE uuid = ?")) {
            select.setString(1, uuid.toString());
            try (ResultSet rows = select.executeQuery()) {
                return rows.next() ? OptionalLong.of(rows.getLong(1)) : OptionalLong.empty();
            }
        }
    }

    public Void saveSentence(Connection connection, UUID uuid, long releaseAt) throws SQLException {
        deleteSentence(connection, uuid);
        try (PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO sc_jail (uuid, release_at) VALUES (?, ?)")) {
            insert.setString(1, uuid.toString());
            insert.setLong(2, releaseAt);
            insert.executeUpdate();
        }
        return null;
    }

    public Void deleteSentence(Connection connection, UUID uuid) throws SQLException {
        try (PreparedStatement delete = connection.prepareStatement(
                "DELETE FROM sc_jail WHERE uuid = ?")) {
            delete.setString(1, uuid.toString());
            delete.executeUpdate();
        }
        return null;
    }

    // ---- gang ----

    public List<GangRow> loadGangs(Connection connection) throws SQLException {
        try (PreparedStatement select = connection.prepareStatement("SELECT id, name, tag FROM sc_gang");
             ResultSet rows = select.executeQuery()) {
            List<GangRow> gangs = new ArrayList<>();
            while (rows.next()) {
                gangs.add(new GangRow(rows.getString(1), rows.getString(2), rows.getString(3)));
            }
            return gangs;
        }
    }

    public List<MemberRow> loadMembers(Connection connection) throws SQLException {
        try (PreparedStatement select = connection.prepareStatement(
                "SELECT uuid, gang_id, gang_rank, name FROM sc_gang_member");
             ResultSet rows = select.executeQuery()) {
            List<MemberRow> members = new ArrayList<>();
            while (rows.next()) {
                members.add(new MemberRow(UUID.fromString(rows.getString(1)), rows.getString(2),
                        rows.getInt(3), rows.getString(4)));
            }
            return members;
        }
    }

    /** Colore di ogni gang; quelle senza riga usano il colore predefinito. */
    public Map<String, String> loadGangColors(Connection connection) throws SQLException {
        try (PreparedStatement select = connection.prepareStatement("SELECT gang_id, color FROM sc_gang_info");
             ResultSet rows = select.executeQuery()) {
            Map<String, String> colors = new HashMap<>();
            while (rows.next()) {
                colors.put(rows.getString(1), rows.getString(2));
            }
            return colors;
        }
    }

    public Void saveGangColor(Connection connection, String gangId, String color) throws SQLException {
        try (PreparedStatement delete = connection.prepareStatement(
                "DELETE FROM sc_gang_info WHERE gang_id = ?")) {
            delete.setString(1, gangId);
            delete.executeUpdate();
        }
        try (PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO sc_gang_info (gang_id, color) VALUES (?, ?)")) {
            insert.setString(1, gangId);
            insert.setString(2, color);
            insert.executeUpdate();
        }
        return null;
    }

    // ---- kit di partenza ----

    /** Chi ha già ritirato il kit in questa gang, quanti kit da membro sono usciti, quello del capo. */
    public KitState kitState(Connection connection, String gangId, UUID uuid) throws SQLException {
        try (PreparedStatement select = connection.prepareStatement(
                "SELECT uuid, boss FROM sc_gang_kit WHERE gang_id = ?")) {
            select.setString(1, gangId);
            try (ResultSet rows = select.executeQuery()) {
                boolean claimed = false;
                boolean bossTaken = false;
                int members = 0;
                while (rows.next()) {
                    claimed |= rows.getString(1).equals(uuid.toString());
                    if (rows.getInt(2) == 1) {
                        bossTaken = true;
                    } else {
                        members++;
                    }
                }
                return new KitState(claimed, bossTaken, members);
            }
        }
    }

    /**
     * Registra il ritiro. Il kit del capo esce una volta sola per gang; quelli da membro sono
     * al massimo {@code limit}; ogni persona ne ritira uno. Va eseguito in transazione.
     */
    public KitClaim claimKit(Connection connection, String gangId, UUID uuid, boolean leader,
                             int limit, long now) throws SQLException {
        KitState state = kitState(connection, gangId, uuid);
        if (state.claimed()) {
            return KitClaim.ALREADY;
        }
        boolean boss = leader && !state.bossTaken();
        if (!boss && state.memberKits() >= limit) {
            return KitClaim.EMPTY;
        }
        try (PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO sc_gang_kit (gang_id, uuid, boss, claimed_at) VALUES (?, ?, ?, ?)")) {
            insert.setString(1, gangId);
            insert.setString(2, uuid.toString());
            insert.setInt(3, boss ? 1 : 0);
            insert.setLong(4, now);
            insert.executeUpdate();
        }
        return boss ? KitClaim.BOSS : KitClaim.MEMBER;
    }

    /** Annulla un ritiro quando la consegna non è riuscita. */
    public Void releaseKit(Connection connection, String gangId, UUID uuid) throws SQLException {
        try (PreparedStatement delete = connection.prepareStatement(
                "DELETE FROM sc_gang_kit WHERE gang_id = ? AND uuid = ?")) {
            delete.setString(1, gangId);
            delete.setString(2, uuid.toString());
            delete.executeUpdate();
        }
        return null;
    }

    /** Crea la gang con il suo capo. Va eseguito in transazione. */
    public Void createGang(Connection connection, GangRow gang, MemberRow leader) throws SQLException {
        try (PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO sc_gang (id, name, name_lower, tag) VALUES (?, ?, ?, ?)")) {
            insert.setString(1, gang.id());
            insert.setString(2, gang.name());
            insert.setString(3, gang.name().toLowerCase(Locale.ROOT));
            insert.setString(4, gang.tag());
            insert.executeUpdate();
        }
        return saveMember(connection, leader);
    }

    public Void saveMember(Connection connection, MemberRow member) throws SQLException {
        deleteMember(connection, member.uuid());
        try (PreparedStatement insert = connection.prepareStatement(
                "INSERT INTO sc_gang_member (uuid, gang_id, gang_rank, name) VALUES (?, ?, ?, ?)")) {
            insert.setString(1, member.uuid().toString());
            insert.setString(2, member.gangId());
            insert.setInt(3, member.rank());
            insert.setString(4, member.name());
            insert.executeUpdate();
        }
        return null;
    }

    public Void deleteMember(Connection connection, UUID uuid) throws SQLException {
        try (PreparedStatement delete = connection.prepareStatement(
                "DELETE FROM sc_gang_member WHERE uuid = ?")) {
            delete.setString(1, uuid.toString());
            delete.executeUpdate();
        }
        return null;
    }

    public Void deleteGang(Connection connection, String gangId) throws SQLException {
        try (PreparedStatement delete = connection.prepareStatement(
                "DELETE FROM sc_gang_member WHERE gang_id = ?")) {
            delete.setString(1, gangId);
            delete.executeUpdate();
        }
        try (PreparedStatement delete = connection.prepareStatement(
                "DELETE FROM sc_gang_kit WHERE gang_id = ?")) {
            delete.setString(1, gangId);
            delete.executeUpdate();
        }
        try (PreparedStatement delete = connection.prepareStatement(
                "DELETE FROM sc_gang_info WHERE gang_id = ?")) {
            delete.setString(1, gangId);
            delete.executeUpdate();
        }
        try (PreparedStatement delete = connection.prepareStatement("DELETE FROM sc_gang WHERE id = ?")) {
            delete.setString(1, gangId);
            delete.executeUpdate();
        }
        return null;
    }
}
