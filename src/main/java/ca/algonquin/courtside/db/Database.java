package ca.algonquin.courtside.db;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;

/** Opens SQLite and initializes the schema from packaged SQL resources. */
public final class Database implements AutoCloseable {
    /**
     * Where the installed app keeps its data: a .courtside folder in the user's home.
     * The app can't write next to itself once it's installed, so the database lives here instead.
     */
    public static final Path DATA_FOLDER = Path.of(System.getProperty("user.home"), ".courtside");

    /** Connection URL for the real database file, creating its folder the first time. */
    public static String defaultUrl() throws SQLException {
        try {
            Files.createDirectories(DATA_FOLDER);
        } catch (IOException e) {
            throw new SQLException("Couldn't create the data folder " + DATA_FOLDER, e);
        }
        return "jdbc:sqlite:" + DATA_FOLDER.resolve("courtside.db");
    }
    private final Connection connection;

    public Database(String url) throws SQLException {
        connection = DriverManager.getConnection(url);
        try {
            initialize();
        } catch (SQLException | RuntimeException e) {
            try { connection.close(); } catch (SQLException closeError) { e.addSuppressed(closeError); }
            throw e;
        }
    }

    private void initialize() throws SQLException {
        try (Statement st = connection.createStatement()) {
            st.execute("PRAGMA foreign_keys = ON");
            connection.setAutoCommit(false);
            try {
                upgradeTeamCaptain(st);
                executeScript("/db_schema.sql");
                int version;
                try (ResultSet rs = st.executeQuery("PRAGMA user_version")) {
                    rs.next();
                    version = rs.getInt(1);
                }
                if (version < 1) executeScript("/default_positions.sql");
                try (ResultSet rs = st.executeQuery("PRAGMA foreign_key_check")) {
                    if (rs.next()) throw new SQLException("Database contains invalid references in " + rs.getString(1));
                }
                connection.commit();
            } catch (SQLException | RuntimeException e) {
                try { connection.rollback(); } catch (SQLException rollbackError) { e.addSuppressed(rollbackError); }
                throw e;
            }
            connection.setAutoCommit(true);
        }
    }

    /**
     * Databases made before captain roles were added have a TeamCaptain table with no
     * role column, and the schema script can't index it. Move the old table aside so the
     * script makes the new one, then copy the captains back. Runs once, then does nothing.
     */
    private void upgradeTeamCaptain(Statement st) throws SQLException {
        boolean exists = false, hasRole = false;
        try (ResultSet rs = st.executeQuery("PRAGMA table_info(TeamCaptain)")) {
            while (rs.next()) {
                exists = true;
                if ("role".equalsIgnoreCase(rs.getString("name"))) hasRole = true;
            }
        }
        if (!exists || hasRole) return;
        st.execute("ALTER TABLE TeamCaptain RENAME TO TeamCaptain_old");
        executeScript("/db_schema.sql");
        st.execute("INSERT INTO TeamCaptain (team_id, player_id, role, appointed_at) "
                + "SELECT team_id, player_id, 'CAPTAIN', appointed_at FROM TeamCaptain_old");
        st.execute("DROP TABLE TeamCaptain_old");
    }

    private void executeScript(String resource) throws SQLException {
        try (InputStream input = Database.class.getResourceAsStream(resource)) {
            if (input == null) throw new SQLException("Missing database resource: " + resource);
            String sql = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            try (Statement st = connection.createStatement()) {
                // Xerial executeUpdate uses sqlite3_exec, handling full scripts and trigger bodies.
                // Do not replace this with execute() or split the script on semicolons.
                st.executeUpdate(sql);
            }
        } catch (IOException e) {
            throw new SQLException("Couldn't read database resource: " + resource, e);
        }
    }

    public Connection connection() { return connection; }

    @Override
    public void close() {
        try { connection.close(); } catch (SQLException ignored) {
            // Nothing useful to do when the app is closing.
        }
    }
}
