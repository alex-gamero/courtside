package ca.algonquin.courtside.db;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.*;

/** Opens SQLite and initializes the schema from packaged SQL resources. */
public final class Database implements AutoCloseable {
    public static final String DEFAULT_URL = "jdbc:sqlite:courtside.db";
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
                executeScript("/db_schema.sql");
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
