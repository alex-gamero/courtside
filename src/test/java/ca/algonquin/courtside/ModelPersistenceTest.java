package ca.algonquin.courtside;

import ca.algonquin.courtside.dao.*;
import ca.algonquin.courtside.db.Database;
import ca.algonquin.courtside.model.*;
import org.junit.jupiter.api.Test;

import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class ModelPersistenceTest {
    @Test void leaguesResolveAndRetainSportIdentity() throws Exception {
        try (Database db = TestDb.fresh()) {
            LeagueDao leagues = new LeagueDao(db.connection());
            League first = leagues.create(new League(0, "A", "Soccer", "Fall", "Gym"));
            assertTrue(first.sportId() > 0);
            League second = leagues.create(new League(0, "B", first.sport(), "Fall", null));
            assertEquals(first.sport(), second.sport());
            assertEquals(first, leagues.findById(first.id()).orElseThrow());
            League updated = leagues.update(new League(first.id(), "A", "Volleyball", "Fall", "Gym"));
            assertNotEquals(first.sportId(), updated.sportId());
            assertEquals("Volleyball", updated.sport().name());
            assertEquals(second.sport(), leagues.findById(second.id()).orElseThrow().sport());
            assertThrows(DataException.class, () -> leagues.create(
                    new League(0, "C", new Sport(999, "Missing"), "Fall", null)));
        }
    }

    @Test void jerseyNumbersRoundTripIncludingZeroAndNull() throws Exception {
        try (Database db = TestDb.fresh()) {
            League league = new LeagueDao(db.connection()).create(new League(0, "A", "Soccer", "Fall", null));
            Team team = new TeamDao(db.connection()).create(new Team(0, league.id(), "A"));
            PlayerDao players = new PlayerDao(db.connection());
            Player zero = players.create(new Player(0, team.id(), "Alex", "123456789", "alex@example.com", 0));
            Player unassigned = players.create(new Player(0, team.id(), "Maya", "987654321", null));
            assertEquals(zero, players.findByTeam(team.id()).getFirst());
            assertEquals(unassigned, players.findByTeam(team.id()).getLast());
            assertThrows(DataException.class, () -> players.create(
                    new Player(0, team.id(), "Duplicate", "111111111", null, 0)));
            assertThrows(DataException.class, () -> players.create(
                    new Player(0, team.id(), "Negative", "222222222", null, -1)));
        }
    }

    @Test void optionalScheduleAndResultRoundTripWithTheirGameIdentity() throws Exception {
        try (Database db = TestDb.fresh()) {
            League league = new LeagueDao(db.connection()).create(new League(0, "A", "Soccer", "Fall", null));
            TeamDao teams = new TeamDao(db.connection());
            Team home = teams.create(new Team(0, league.id(), "Home"));
            Team away = teams.create(new Team(0, league.id(), "Away"));
            GameDao games = new GameDao(db.connection());
            Game game = games.create(new Game(0, league.id(), home.id(), away.id()));
            assertNull(game.schedule());
            assertNull(game.result());
            assertFalse(game.isScheduled());
            LocalDateTime dateTime = LocalDateTime.of(2026, 11, 19, 19, 30);
            games.update(game.withSchedule(new GameSchedule(game.id(), dateTime, "Gym")));
            games.saveResult(game.id(), 3, 0, LocalDate.of(2026, 11, 20));
            try (Statement st = db.connection().createStatement()) {
                st.executeUpdate("UPDATE GameResult SET recorded_at = '2026-11-20 01:02:03'");
            }
            Game loaded = games.findById(game.id()).orElseThrow();
            assertEquals(new GameSchedule(game.id(), dateTime, "Gym"), loaded.schedule());
            assertEquals(new GameResult(game.id(), 3, 0, LocalDateTime.of(2026, 11, 20, 1, 2, 3)), loaded.result());
            assertEquals(dateTime.toLocalDate(), loaded.date());
            assertEquals(0, loaded.awayScore());
            games.update(loaded.withSchedule(null));
            Game unscheduled = games.findById(game.id()).orElseThrow();
            assertNull(unscheduled.schedule());
            assertEquals(loaded.result(), unscheduled.result());
            assertTrue(games.findBetween(league.id(), dateTime.toLocalDate(), dateTime.toLocalDate()).isEmpty());
        }
    }

    @Test void creatingScheduledGameAssignsTheRelatedScheduleId() throws Exception {
        try (Database db = TestDb.fresh()) {
            League league = new LeagueDao(db.connection()).create(new League(0, "A", "Soccer", "Fall", null));
            TeamDao teams = new TeamDao(db.connection());
            Team home = teams.create(new Team(0, league.id(), "Home"));
            Team away = teams.create(new Team(0, league.id(), "Away"));
            GameDao games = new GameDao(db.connection());
            Game draft = new Game(0, league.id(), home.id(), away.id(),
                    new GameSchedule(0, LocalDateTime.of(2026, 11, 19, 19, 0), "Gym"), null);
            Game saved = games.create(draft);
            assertTrue(saved.id() > 0);
            assertEquals(saved.id(), saved.schedule().gameId());
            assertEquals(saved, games.findById(saved.id()).orElseThrow());
            assertThrows(IllegalArgumentException.class, () -> saved.withSchedule(draft.schedule()));
            assertThrows(DataException.class, () -> games.create(draft.withScore(1, 0)));
            assertEquals(1, games.findByLeague(league.id()).size());
        }
    }
}
