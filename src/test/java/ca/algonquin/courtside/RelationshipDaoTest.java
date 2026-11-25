package ca.algonquin.courtside;

import ca.algonquin.courtside.dao.*;
import ca.algonquin.courtside.db.Database;
import ca.algonquin.courtside.model.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RelationshipDaoTest {
    private Database db;
    private SportDao sports;
    private PositionDao positions;
    private PlayerDao players;
    private TeamDao teams;
    private LeagueDao leagues;
    private Sport soccer;
    private Sport volleyball;
    private League league;
    private Team team;
    private Player player;
    private Position keeper;
    private Position defender;
    private Position setter;

    @BeforeEach void setUp() {
        db = TestDb.fresh();
        sports = new SportDao(db.connection());
        positions = new PositionDao(db.connection());
        players = new PlayerDao(db.connection());
        teams = new TeamDao(db.connection());
        leagues = new LeagueDao(db.connection());
        soccer = sports.create(new Sport(0, "Soccer"));
        volleyball = sports.create(new Sport(0, "Volleyball"));
        league = leagues.create(new League(0, "Fall league", soccer, "Fall", null));
        team = teams.create(new Team(0, league.id(), "A"));
        player = players.create(new Player(0, team.id(), "Maya", "123456789", null));
        keeper = positions.create(new Position(0, soccer.id(), "Keeper", "GK"));
        defender = positions.create(new Position(0, soccer.id(), "Defender", null));
        setter = positions.create(new Position(0, volleyball.id(), "Setter", "S"));
    }

    @AfterEach void close() { db.close(); }

    @Test void sportsCanBeCreatedReadRenamedAndDeleted() {
        Sport created = sports.create(new Sport(0, "  Badminton  "));
        assertEquals("Badminton", created.name());
        assertEquals(created, sports.findById(created.id()).orElseThrow());
        assertEquals(created, sports.findByName("badminton").orElseThrow());
        assertEquals(List.of(created, soccer, volleyball), sports.findAll());
        Sport renamed = sports.update(new Sport(created.id(), "  Basketball "));
        assertEquals("Basketball", renamed.name());
        assertEquals(renamed, sports.findById(created.id()).orElseThrow());
        sports.delete(created.id());
        assertTrue(sports.findById(created.id()).isEmpty());
        assertThrows(DataException.class, () -> sports.update(renamed));
    }

    @Test void sportNamesAreRequiredAndCaseInsensitiveAndLeaguesReuseThem() {
        assertThrows(DataException.class, () -> sports.create(new Sport(0, "  ")));
        assertThrows(DataException.class, () -> sports.create(new Sport(0, "soccer")));
        assertThrows(DataException.class, () -> sports.update(new Sport(volleyball.id(), "SOCCER")));
        assertEquals(soccer, sports.findOrCreate(" soccer "));
        League other = leagues.create(new League(0, "Other", "SOCCER", "Fall", null));
        assertEquals(soccer, other.sport());
        assertEquals(2, sports.findAll().size());
    }

    @Test void usedSportsAreProtectedAndUnusedSportPositionsCascade() {
        assertTrue(assertThrows(DataException.class, () -> sports.delete(soccer.id())).getMessage().contains("still used"));
        assertTrue(sports.findById(soccer.id()).isPresent());
        sports.delete(volleyball.id());
        assertTrue(positions.findById(setter.id()).isEmpty());
    }

    @Test void positionsCanBeEditedAndNamesAndAbbreviationsAreUniquePerSport() {
        Position created = positions.create(new Position(0, soccer.id(), "  Forward ", "  F "));
        assertEquals("Forward", created.name());
        assertEquals("F", created.abbreviation());
        assertEquals(created, positions.findById(created.id()).orElseThrow());
        Position updated = positions.update(new Position(created.id(), soccer.id(), "Striker", "  "));
        assertNull(updated.abbreviation());
        assertEquals(updated, positions.findById(created.id()).orElseThrow());
        assertEquals(List.of(defender, keeper, updated), positions.findBySport(soccer.id()));
        assertThrows(DataException.class, () -> positions.create(new Position(0, soccer.id(), "keeper", null)));
        assertThrows(DataException.class, () -> positions.create(new Position(0, soccer.id(), "Other", "gk")));
        assertDoesNotThrow(() -> positions.create(new Position(0, volleyball.id(), "Keeper", "GK")));
        assertThrows(DataException.class, () -> positions.create(new Position(0, soccer.id(), " ", null)));
        assertThrows(DataException.class, () -> positions.create(new Position(0, 999, "Missing sport", null)));
        positions.delete(created.id());
        assertTrue(positions.findById(created.id()).isEmpty());
        assertThrows(DataException.class, () -> positions.update(updated));
    }

    @Test void assignmentsAreIdempotentAndRejectWrongSportsAndMissingReferences() {
        assertEquals(new PlayerPosition(player.id(), keeper.id()), players.assignPosition(player.id(), keeper.id()));
        players.assignPosition(player.id(), keeper.id());
        assertEquals(List.of(keeper), players.findPositions(player.id()));
        assertTrue(assertThrows(DataException.class, () -> players.assignPosition(player.id(), setter.id()))
                .getMessage().contains("sport"));
        assertThrows(DataException.class, () -> players.assignPosition(player.id(), 999));
        assertThrows(DataException.class, () -> players.assignPosition(999, keeper.id()));
        players.removePosition(player.id(), keeper.id());
        players.removePosition(player.id(), keeper.id());
        assertTrue(players.findPositions(player.id()).isEmpty());
    }

    @Test void assignedPositionCannotBeDeletedOrMovedToAnIncompatibleSport() {
        players.assignPosition(player.id(), keeper.id());
        assertTrue(assertThrows(DataException.class, () -> positions.delete(keeper.id())).getMessage().contains("players"));
        assertTrue(assertThrows(DataException.class, () -> positions.update(
                new Position(keeper.id(), volleyball.id(), keeper.name(), keeper.abbreviation())))
                .getMessage().contains("another sport"));
        assertEquals(keeper, positions.findById(keeper.id()).orElseThrow());
        players.removePosition(player.id(), keeper.id());
        assertDoesNotThrow(() -> positions.update(new Position(keeper.id(), volleyball.id(), keeper.name(), null)));
        positions.delete(keeper.id());
    }

    @Test void replacingPositionsIsAtomicAndSupportsClearingAndDuplicates() {
        players.assignPosition(player.id(), keeper.id());
        assertThrows(DataException.class, () -> players.setPositions(player.id(), List.of(defender.id(), setter.id())));
        assertEquals(List.of(keeper), players.findPositions(player.id()));
        players.setPositions(player.id(), List.of(defender.id(), defender.id(), keeper.id()));
        assertEquals(List.of(defender, keeper), players.findPositions(player.id()));
        assertThrows(DataException.class, () -> players.setPositions(player.id(), Arrays.asList(keeper.id(), null)));
        assertThrows(DataException.class, () -> players.setPositions(player.id(), null));
        assertEquals(List.of(defender, keeper), players.findPositions(player.id()));
        players.setPositions(player.id(), List.of());
        assertTrue(players.findPositions(player.id()).isEmpty());
        assertThrows(DataException.class, () -> players.setPositions(999, List.of()));
    }

    @Test void replacingPositionsPreservesTheCallersTransaction() throws Exception {
        players.assignPosition(player.id(), keeper.id());
        db.connection().setAutoCommit(false);
        Team callerWork = teams.create(new Team(0, league.id(), "Caller work"));
        assertThrows(DataException.class, () -> players.setPositions(player.id(), List.of(defender.id(), setter.id())));
        assertEquals(List.of(keeper), players.findPositions(player.id()));
        assertTrue(teams.findByLeague(league.id()).contains(callerWork));
        players.setPositions(player.id(), List.of(defender.id()));
        assertFalse(db.connection().getAutoCommit());
        db.connection().rollback();
        db.connection().setAutoCommit(true);
        assertEquals(List.of(keeper), players.findPositions(player.id()));
        assertFalse(teams.findByLeague(league.id()).contains(callerWork));
    }

    @Test void captainsCanBeAppointedReplacedAndRemovedWithoutDeletingPlayers() {
        assertTrue(teams.findCaptain(team.id()).isEmpty());
        TeamCaptain first = teams.appointCaptain(team.id(), player.id());
        assertEquals(team.id(), first.teamId());
        assertEquals(player.id(), first.playerId());
        assertNotNull(first.appointedAt());
        assertEquals(first, teams.findCaptain(team.id()).orElseThrow());
        assertEquals(first, teams.appointCaptain(team.id(), player.id()));
        Player other = players.create(new Player(0, team.id(), "Alex", "111111111", null));
        assertEquals(other.id(), teams.appointCaptain(team.id(), other.id()).playerId());
        assertEquals(other.id(), teams.findCaptain(team.id()).orElseThrow().playerId());
        teams.removeCaptain(team.id());
        teams.removeCaptain(team.id());
        assertTrue(teams.findCaptain(team.id()).isEmpty());
        assertEquals(2, players.findByTeam(team.id()).size());
    }

    @Test void invalidCaptainReplacementPreservesCurrentAppointment() {
        TeamCaptain captain = teams.appointCaptain(team.id(), player.id());
        Team otherTeam = teams.create(new Team(0, league.id(), "B"));
        Player outsider = players.create(new Player(0, otherTeam.id(), "Alex", "111111111", null));
        assertTrue(assertThrows(DataException.class, () -> teams.appointCaptain(team.id(), outsider.id()))
                .getMessage().contains("belongs to this team"));
        assertThrows(DataException.class, () -> teams.appointCaptain(team.id(), 999));
        assertThrows(DataException.class, () -> teams.appointCaptain(999, player.id()));
        assertEquals(captain, teams.findCaptain(team.id()).orElseThrow());
    }

    @Test void deletingPlayersAndTeamsRemovesTheirAssignmentsAndCaptainAppointments() {
        players.assignPosition(player.id(), keeper.id());
        teams.appointCaptain(team.id(), player.id());
        players.delete(player.id());
        assertTrue(players.findPositions(player.id()).isEmpty());
        assertTrue(teams.findCaptain(team.id()).isEmpty());
        assertTrue(positions.findById(keeper.id()).isPresent());
        Player next = players.create(new Player(0, team.id(), "Alex", "111111111", null));
        players.assignPosition(next.id(), keeper.id());
        teams.appointCaptain(team.id(), next.id());
        teams.delete(team.id());
        assertTrue(players.findPositions(next.id()).isEmpty());
        assertTrue(teams.findCaptain(team.id()).isEmpty());
    }
}
