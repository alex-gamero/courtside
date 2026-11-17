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

class TeamAndPlayerDaoTest {

    private Database db;
    private TeamDao teams;
    private PlayerDao players;
    private GameDao games;
    private League league;

    @BeforeEach
    void setUp() {
        db = TestDb.fresh();
        teams = new TeamDao(db.connection());
        players = new PlayerDao(db.connection());
        games = new GameDao(db.connection());
        league = new LeagueDao(db.connection()).create(new League(0, "Fall Volleyball League", "Volleyball", "Fall 2026", null));
    }

    @AfterEach
    void tearDown() {
        db.close();
    }

    @Test
    void addRenameAndRejectDuplicateTeam() {
        Team spikers = teams.create(new Team(0, league.id(), "Spikers"));
        teams.rename(new Team(spikers.id(), league.id(), "Spikers FC"));
        assertEquals("Spikers FC", teams.findByLeague(league.id()).get(0).name());

        assertThrows(DataException.class, () -> teams.create(new Team(0, league.id(), "Spikers FC")));
        assertEquals(1, teams.findByLeague(league.id()).size());
    }

    @Test
    void sameTeamNameWorksInAnotherLeague() {
        League other = new LeagueDao(db.connection()).create(new League(0, "Indoor Soccer", "Soccer", "Fall 2026", null));
        teams.create(new Team(0, league.id(), "Spikers"));
        assertDoesNotThrow(() -> teams.create(new Team(0, other.id(), "Spikers")));
    }

    @Test
    void deletingATeamRemovesItsGamesAndPlayers() {
        Team a = teams.create(new Team(0, league.id(), "Spikers"));
        Team b = teams.create(new Team(0, league.id(), "Net Ninjas"));
        players.create(new Player(0, a.id(), "Maya Chen", "041298311", null));
        games.create(new Game(0, league.id(), a.id(), b.id(), LocalDate.of(2026, 11, 19), LocalTime.of(19, 0), "Gym B", null, null));
        assertEquals(1, teams.countGames(a.id()));

        teams.delete(a.id());

        assertTrue(games.findByLeague(league.id()).isEmpty());
        assertTrue(players.findByTeam(a.id()).isEmpty());
    }

    @Test
    void studentCanOnlyBeOnOneTeamPerLeague() {
        Team a = teams.create(new Team(0, league.id(), "Spikers"));
        Team b = teams.create(new Team(0, league.id(), "Net Ninjas"));
        players.create(new Player(0, b.id(), "Maya Chen", "041298311", null));

        DataException e = assertThrows(DataException.class,
                () -> players.create(new Player(0, a.id(), "Maya Chen", "041298311", null)));
        assertTrue(e.getMessage().contains("Net Ninjas"));
    }

    @Test
    void studentNumberMustBeNineDigits() {
        Team a = teams.create(new Team(0, league.id(), "Spikers"));
        assertThrows(DataException.class, () -> players.create(new Player(0, a.id(), "Maya Chen", "1234", null)));
    }
}
