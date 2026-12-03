package ca.algonquin.courtside;

import ca.algonquin.courtside.dao.GameDao;
import ca.algonquin.courtside.dao.LeagueDao;
import ca.algonquin.courtside.dao.TeamDao;
import ca.algonquin.courtside.db.Database;
import ca.algonquin.courtside.model.Game;
import ca.algonquin.courtside.model.League;
import ca.algonquin.courtside.model.Team;
import ca.algonquin.courtside.service.LeagueSummary;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The numbers on each Home row: teams, games played out of total, and Active or Final. */
class LeagueSummaryTest {

    private Database db;
    private LeagueDao leagues;
    private TeamDao teams;
    private GameDao games;

    @BeforeEach
    void setUp() {
        db = TestDb.fresh();
        leagues = new LeagueDao(db.connection());
        teams = new TeamDao(db.connection());
        games = new GameDao(db.connection());
    }

    @AfterEach
    void tearDown() {
        db.close();
    }

    @Test
    void newLeagueWithNoGamesIsActive() {
        leagues.create(new League(0, "Indoor Soccer", "Soccer", "Fall 2026", null));

        LeagueSummary row = LeagueSummary.forAll(leagues, teams, games).get(0);
        assertEquals(0, row.teams());
        assertEquals(0, row.totalGames());
        assertTrue(row.active());
    }

    @Test
    void countsTeamsAndPlayedGamesAndGoesFinalWhenEveryGameHasAResult() {
        League league = leagues.create(new League(0, "Dodgeball Cup", "Dodgeball", "Summer 2026", null));
        Team a = teams.create(new Team(0, league.id(), "Team Rocket"));
        Team b = teams.create(new Team(0, league.id(), "Dodge This"));
        Game first = games.create(new Game(0, league.id(), a.id(), b.id(),
                LocalDate.of(2026, 7, 1), LocalTime.of(18, 0), "Gym A", null, null));
        Game second = games.create(new Game(0, league.id(), b.id(), a.id(),
                LocalDate.of(2026, 7, 8), LocalTime.of(18, 0), "Gym A", null, null));

        games.saveResult(first.id(), 3, 1, LocalDate.of(2026, 7, 1));
        LeagueSummary halfway = LeagueSummary.forAll(leagues, teams, games).get(0);
        assertEquals(2, halfway.teams());
        assertEquals(1, halfway.playedGames());
        assertEquals(2, halfway.totalGames());
        assertTrue(halfway.active());

        games.saveResult(second.id(), 2, 3, LocalDate.of(2026, 7, 8));
        assertFalse(LeagueSummary.forAll(leagues, teams, games).get(0).active());
    }

    @Test
    void oneRowPerLeague() {
        leagues.create(new League(0, "Fall Volleyball League", "Volleyball", "Fall 2026", null));
        leagues.create(new League(0, "3v3 Basketball", "Basketball", "Fall 2026", null));
        List<LeagueSummary> rows = LeagueSummary.forAll(leagues, teams, games);
        assertEquals(2, rows.size());
    }
}
