package ca.algonquin.courtside;

import ca.algonquin.courtside.dao.*;
import ca.algonquin.courtside.db.Database;
import ca.algonquin.courtside.model.*;
import org.junit.jupiter.api.Test;

import java.sql.*;
import java.time.LocalDate;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;

class DatabaseSchemaTest {
    private int scalar(Connection connection, String sql) throws SQLException {
        try (Statement st = connection.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            assertTrue(rs.next());
            return rs.getInt(1);
        }
    }

    private Database populatedDatabase() throws SQLException {
        Database db = TestDb.fresh();
        try (Statement st = db.connection().createStatement()) {
            st.executeUpdate("""
                    INSERT INTO Sport VALUES (1, 'Volleyball');
                    INSERT INTO League VALUES (10, 1, 'Fall League', 'Fall 2026', 'Gym B');
                    INSERT INTO Team VALUES (20, 10, 'Spikers'), (21, 10, 'Ninjas');
                    INSERT INTO Game VALUES (40, 10, 20, 21), (41, 10, 21, 20);
                    INSERT INTO GameSchedule VALUES
                        (40, '2026-11-19T19:00', 'Gym A'), (41, '2026-11-22T12:00', 'Gym B');
                    INSERT INTO GameResult(game_id, home_score, away_score) VALUES (40, 3, 0);
                    """);
            return db;
        } catch (SQLException e) {
            db.close();
            throw e;
        }
    }

    @Test void resourceCreatesAllTablesAndTriggers() throws Exception {
        try (Database db = TestDb.fresh()) {
            Connection c = db.connection();
            assertEquals(10, scalar(c, "SELECT count(*) FROM sqlite_master WHERE type='table'"));
            assertEquals(6, scalar(c, "SELECT count(*) FROM sqlite_master WHERE type='trigger'"));
            assertEquals(1, scalar(c, "PRAGMA foreign_keys"));
            try (Statement st = c.createStatement()) {
                st.executeUpdate("""
                        INSERT INTO Sport VALUES (1, 'Soccer'), (2, 'Volleyball');
                        INSERT INTO Position(id, sport_id, name) VALUES (1, 1, 'Goalkeeper'), (2, 2, 'Setter');
                        INSERT INTO League(id, sport_id, name, season) VALUES (1, 1, 'Soccer', 'Fall');
                        INSERT INTO Team VALUES (1, 1, 'A');
                        INSERT INTO Player(id, team_id, name, jersey_number) VALUES (1, 1, 'Maya', 7);
                        INSERT INTO PlayerPosition VALUES (1, 1);
                        """);
                assertThrows(SQLException.class, () -> st.executeUpdate("INSERT INTO PlayerPosition VALUES (1, 2)"));
                assertThrows(SQLException.class, () -> st.executeUpdate("UPDATE PlayerPosition SET position_id=2"));
                assertThrows(SQLException.class, () -> st.executeUpdate("UPDATE League SET sport_id=2 WHERE id=1"));
                assertThrows(SQLException.class, () -> st.executeUpdate("INSERT INTO Player(id,team_id,name,jersey_number) VALUES(2,1,'Other',7)"));
            }
        }
    }

    @Test void schedulesAndResultsCascadeAndResultsCanBeCorrected() throws Exception {
        try (Database db = populatedDatabase()) {
            GameDao games = new GameDao(db.connection());
            games.saveResult(40, 0, 2, LocalDate.of(2026, 11, 25));
            assertEquals(2, games.findById(40).orElseThrow().awayScore());
            assertEquals(1, scalar(db.connection(), "SELECT count(*) FROM GameResult"));
            games.delete(40);
            assertEquals(0, scalar(db.connection(), "SELECT count(*) FROM GameResult"));
            assertEquals(1, scalar(db.connection(), "SELECT count(*) FROM GameSchedule"));
        }
    }

    @Test void scheduleFailureRollsBackMatchupAndPreservesCallerTransaction() throws Exception {
        try (Database db = populatedDatabase()) {
            Connection c = db.connection();
            try (Statement st = c.createStatement()) {
                st.executeUpdate("""
                        CREATE TRIGGER reject_schedule BEFORE INSERT ON GameSchedule
                        BEGIN SELECT RAISE(ABORT, 'Test schedule failure'); END;
                        """);
            }
            c.setAutoCommit(false);
            new TeamDao(c).create(new Team(0, 10, "Caller work"));
            GameDao games = new GameDao(c);
            Game game = new Game(0, 10, 20, 21, LocalDate.of(2026, 11, 19), LocalTime.NOON, "Gym", null, null);
            assertThrows(DataException.class, () -> games.create(game));
            assertEquals(2, scalar(c, "SELECT count(*) FROM Game"));
            assertEquals(3, scalar(c, "SELECT count(*) FROM Team"));
            assertFalse(c.getAutoCommit());
            c.rollback();
            c.setAutoCommit(true);
            assertThrows(DataException.class, () -> games.create(game));
            assertEquals(2, scalar(c, "SELECT count(*) FROM Game"));
            assertTrue(c.getAutoCommit());
        }
    }

    @Test void sportsAreSharedAndFailedLeagueWritesDoNotLeaveUnusedSports() throws Exception {
        try (Database db = TestDb.fresh()) {
            LeagueDao leagues = new LeagueDao(db.connection());
            leagues.create(new League(0, "A", "Soccer", "Fall", "Gym"));
            leagues.create(new League(0, "B", "soccer", "Fall", null));
            assertEquals(1, scalar(db.connection(), "SELECT count(*) FROM Sport"));
            assertThrows(DataException.class, () -> leagues.create(new League(0, "A", "Basketball", "Fall", null)));
            assertEquals(1, scalar(db.connection(), "SELECT count(*) FROM Sport"));
        }
    }

    @Test void unscheduledGamesCanBeReadButCannotHaveResultsEntered() throws Exception {
        try (Database db = populatedDatabase(); Statement st = db.connection().createStatement()) {
            st.executeUpdate("DELETE FROM GameSchedule WHERE game_id=41");
            GameDao games = new GameDao(db.connection());
            assertNull(games.findById(41).orElseThrow().date());
            assertThrows(DataException.class, () -> games.saveResult(41, 1, 0, LocalDate.now()));
        }
    }
}
