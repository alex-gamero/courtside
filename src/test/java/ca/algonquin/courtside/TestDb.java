package ca.algonquin.courtside;

import ca.algonquin.courtside.db.Database;

import java.sql.SQLException;

/** Each test gets a fresh in-memory database, so tests never touch courtside.db or each other. */
final class TestDb {
    private TestDb() {
    }

    static Database fresh() {
        try {
            Database db = new Database("jdbc:sqlite::memory:");
            // DAO tests create their own sports and positions with known IDs.
            try (var statement = db.connection().createStatement()) {
                statement.executeUpdate("DELETE FROM Sport");
            }
            return db;
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }
}
