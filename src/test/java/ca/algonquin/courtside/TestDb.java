package ca.algonquin.courtside;

import ca.algonquin.courtside.db.Database;

import java.sql.SQLException;

/** Each test gets a fresh in-memory database, so tests never touch courtside.db or each other. */
final class TestDb {
    private TestDb() {
    }

    static Database fresh() {
        try {
            return new Database("jdbc:sqlite::memory:");
        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }
}
