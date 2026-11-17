package ca.algonquin.courtside.db;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Opens the SQLite connection and creates the tables the first time the app runs.
 * The app uses one shared connection. Tests pass an in-memory URL so they never touch the real file.
 */
public final class Database {

    public static final String DEFAULT_URL = "jdbc:sqlite:courtside.db";

    private static final String[] SCHEMA = {
        """
        CREATE TABLE IF NOT EXISTS league (
            id       INTEGER PRIMARY KEY AUTOINCREMENT,
            name     TEXT NOT NULL,
            sport    TEXT NOT NULL,
            season   TEXT NOT NULL,
            location TEXT,
            UNIQUE (name, season)
        )""",
        """
        CREATE TABLE IF NOT EXISTS team (
            id        INTEGER PRIMARY KEY AUTOINCREMENT,
            league_id INTEGER NOT NULL REFERENCES league(id) ON DELETE CASCADE,
            name      TEXT NOT NULL,
            UNIQUE (league_id, name)
        )""",
        """
        CREATE TABLE IF NOT EXISTS player (
            id             INTEGER PRIMARY KEY AUTOINCREMENT,
            team_id        INTEGER NOT NULL REFERENCES team(id) ON DELETE CASCADE,
            name           TEXT NOT NULL,
            student_number TEXT NOT NULL,
            email          TEXT
        )""",
        """
        CREATE TABLE IF NOT EXISTS game (
            id           INTEGER PRIMARY KEY AUTOINCREMENT,
            league_id    INTEGER NOT NULL REFERENCES league(id) ON DELETE CASCADE,
            home_team_id INTEGER NOT NULL REFERENCES team(id) ON DELETE CASCADE,
            away_team_id INTEGER NOT NULL REFERENCES team(id) ON DELETE CASCADE,
            date         TEXT NOT NULL,
            time         TEXT NOT NULL,
            location     TEXT NOT NULL,
            home_score   INTEGER CHECK (home_score >= 0),
            away_score   INTEGER CHECK (away_score >= 0),
            CHECK (home_team_id <> away_team_id)
        )"""
    };

    private final Connection connection;

    public Database(String url) throws SQLException {
        connection = DriverManager.getConnection(url);
        try (Statement st = connection.createStatement()) {
            // SQLite has foreign keys off by default. We need them on for the cascades.
            st.execute("PRAGMA foreign_keys = ON");
            for (String sql : SCHEMA) {
                st.execute(sql);
            }
        }
    }

    public Connection connection() {
        return connection;
    }

    public void close() {
        try {
            connection.close();
        } catch (SQLException ignored) {
            // Nothing useful to do when the app is closing.
        }
    }
}
