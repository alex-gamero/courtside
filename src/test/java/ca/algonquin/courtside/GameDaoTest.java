package ca.algonquin.courtside;

import ca.algonquin.courtside.dao.*;
import ca.algonquin.courtside.db.Database;
import ca.algonquin.courtside.model.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.junit.jupiter.api.Assertions.*;

class GameDaoTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 20);

    private Database db;
    private GameDao games;
    private League league;
    private Team a;
    private Team b;

    @BeforeEach
    void setUp() {
        db = TestDb.fresh();
        games = new GameDao(db.connection());
        TeamDao teams = new TeamDao(db.connection());
        league = new LeagueDao(db.connection()).create(new League(0, "Fall Volleyball League", "Volleyball", "Fall 2026", null));
        a = teams.create(new Team(0, league.id(), "Spikers"));
        b = teams.create(new Team(0, league.id(), "Net Ninjas"));
    }

    @AfterEach
    void tearDown() {
        db.close();
    }

    private Game game(LocalDate date) {
        return new Game(0, league.id(), a.id(), b.id(), date, LocalTime.of(19, 0), "Gym B", null, null);
    }

    @Test
    void createEditAndCancelGame() {
        Game g = games.create(game(LocalDate.of(2026, 11, 19)));
        games.update(new Game(g.id(), league.id(), a.id(), b.id(), LocalDate.of(2026, 11, 21), LocalTime.of(14, 0), "Gym A", null, null));

        Game loaded = games.findById(g.id()).orElseThrow();
        assertEquals(LocalDate.of(2026, 11, 21), loaded.date());
        assertEquals("Gym A", loaded.location());

        games.delete(g.id());
        assertTrue(games.findById(g.id()).isEmpty());
    }

    @Test
    void teamCannotPlayItself() {
        Game bad = new Game(0, league.id(), a.id(), a.id(), LocalDate.of(2026, 11, 19), LocalTime.of(19, 0), "Gym B", null, null);
        DataException e = assertThrows(DataException.class, () -> games.create(bad));
        assertTrue(e.getMessage().startsWith("A team can't play itself"));
        assertTrue(games.findByLeague(league.id()).isEmpty());
    }

    @Test
    void teamsMustBeInTheSameLeague() {
        League other = new LeagueDao(db.connection()).create(new League(0, "Indoor Soccer", "Soccer", "Fall 2026", null));
        Team c = new TeamDao(db.connection()).create(new Team(0, other.id(), "Kickers"));
        Game bad = new Game(0, league.id(), a.id(), c.id(), LocalDate.of(2026, 11, 19), LocalTime.of(19, 0), "Gym B", null, null);
        assertThrows(DataException.class, () -> games.create(bad));
    }

    @Test
    void saveResultIncludingZero() {
        Game g = games.create(game(LocalDate.of(2026, 11, 19)));
        games.saveResult(g.id(), 3, 0, TODAY);
        Game loaded = games.findById(g.id()).orElseThrow();
        assertTrue(loaded.isPlayed());
        assertEquals(0, loaded.awayScore().intValue());
    }

    @Test
    void negativeScoreIsRejected() {
        Game g = games.create(game(LocalDate.of(2026, 11, 19)));
        assertThrows(DataException.class, () -> games.saveResult(g.id(), -1, 2, TODAY));
        assertFalse(games.findById(g.id()).orElseThrow().isPlayed());
    }

    @Test
    void futureGameCannotHaveAResult() {
        Game g = games.create(game(LocalDate.of(2026, 12, 1)));
        DataException e = assertThrows(DataException.class, () -> games.saveResult(g.id(), 3, 1, TODAY));
        assertEquals("This game hasn't been played yet.", e.getMessage());
    }

    @Test
    void findBetweenReturnsOnlyThatWeek() {
        games.create(game(LocalDate.of(2026, 11, 16)));
        games.create(game(LocalDate.of(2026, 11, 22)));
        games.create(game(LocalDate.of(2026, 11, 23)));
        assertEquals(2, games.findBetween(league.id(), LocalDate.of(2026, 11, 16), LocalDate.of(2026, 11, 22)).size());
    }
    @Test
    void tiedFinalScoresAreRejectedWithoutRecordingAResult() {
        Game g = games.create(game(LocalDate.of(2026, 11, 19)));
        for (int score : new int[]{0, 3}) {
            DataException error = assertThrows(DataException.class,
                    () -> games.saveResult(g.id(), score, score, TODAY));
            assertTrue(error.getMessage().contains("winner"));
            assertFalse(games.findById(g.id()).orElseThrow().isPlayed());
        }
    }

    @Test
    void rejectedDrawDoesNotOverwriteAnExistingResult() {
        Game g = games.create(game(LocalDate.of(2026, 11, 19)));
        games.saveResult(g.id(), 3, 1, TODAY);
        Game before = games.findById(g.id()).orElseThrow();
        assertThrows(DataException.class, () -> games.saveResult(g.id(), 2, 2, TODAY));
        assertEquals(before, games.findById(g.id()).orElseThrow());
    }
}
