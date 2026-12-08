package ca.algonquin.courtside;

import ca.algonquin.courtside.db.Database;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.*;

/** A database saved before captain roles existed still opens, and keeps its captain. */
class DatabaseUpgradeTest {

    @Test
    void oldTeamCaptainTableGetsTheRoleColumn(@TempDir Path dir) throws Exception {
        String url = "jdbc:sqlite:" + dir.resolve("old.db");

        // Build a database, then turn TeamCaptain back into the old shape (no role column).
        try (Database db = new Database(url); Statement st = db.connection().createStatement()) {
            st.execute("INSERT INTO League (id, sport_id, name, season) "
                    + "VALUES (1, (SELECT id FROM Sport WHERE name = 'Volleyball'), 'Fall League', 'Fall 2026')");
            st.execute("INSERT INTO Team (id, league_id, name) VALUES (1, 1, 'Spikers')");
            st.execute("INSERT INTO Player (id, team_id, name) VALUES (7, 1, 'Maria Lopez')");
            st.execute("DROP TABLE TeamCaptain");
            st.execute("CREATE TABLE TeamCaptain (team_id INTEGER PRIMARY KEY, player_id INTEGER NOT NULL, "
                    + "appointed_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP, "
                    + "FOREIGN KEY (team_id) REFERENCES Team(id) ON DELETE CASCADE, "
                    + "FOREIGN KEY (player_id) REFERENCES Player(id) ON DELETE CASCADE)");
            st.execute("INSERT INTO TeamCaptain (team_id, player_id) VALUES (1, 7)");
        }

        // Opening it again must upgrade the table instead of failing with "no such column: role".
        try (Database db = new Database(url); Statement st = db.connection().createStatement();
             ResultSet rs = st.executeQuery("SELECT team_id, player_id, role FROM TeamCaptain")) {
            assertTrue(rs.next());
            assertEquals(1, rs.getInt("team_id"));
            assertEquals(7, rs.getInt("player_id"));
            assertEquals("CAPTAIN", rs.getString("role"));
            assertFalse(rs.next());
        }
    }
}
