package ca.algonquin.courtside;

import ca.algonquin.courtside.dao.*;
import ca.algonquin.courtside.db.Database;
import ca.algonquin.courtside.model.*;
import ca.algonquin.courtside.ui.Navigator;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;

import java.sql.Statement;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** Captain plus alternate captains: DAO rules, roster saving and the roster dialog. */
class TeamCaptainTest {

    private record Fixture(Database db, TeamDao teams, PlayerDao players, Team team, Player a, Player b, Player c) {}

    private static Fixture fixture() {
        Database db = TestDb.fresh();
        var sport = new SportDao(db.connection()).createWithPositions("Hockey", List.of("Center"));
        var league = new LeagueDao(db.connection()).create(new League(0, "Winter", sport, "Winter", null));
        var teams = new TeamDao(db.connection());
        var team = teams.create(new Team(0, league.id(), "Otters"));
        var players = new PlayerDao(db.connection());
        return new Fixture(db, teams, players, team,
                players.create(new Player(0, team.id(), "Ava", "100000001", null, 1)),
                players.create(new Player(0, team.id(), "Ben", "100000002", null, 2)),
                players.create(new Player(0, team.id(), "Cal", "100000003", null, 3)));
    }

    private static List<CaptainRole> roles(Fixture f, Player... order) {
        var leadership = f.teams().findLeadership(f.team().id());
        return java.util.Arrays.stream(order).map(p -> leadership.stream()
                .filter(l -> l.playerId() == p.id()).map(TeamCaptain::role).findFirst().orElse(null)).toList();
    }

    @Test void teamHasOneCaptainAndAnyNumberOfAlternates() {
        var f = fixture();
        try (var db = f.db()) {
            f.teams().appointCaptain(f.team().id(), f.a().id());
            f.teams().appointAlternate(f.team().id(), f.b().id());
            f.teams().appointAlternate(f.team().id(), f.c().id());
            var leadership = f.teams().findLeadership(f.team().id());
            assertEquals(3, leadership.size());
            assertEquals(CaptainRole.CAPTAIN, leadership.getFirst().role(), "captain is listed first");
            assertEquals(f.a().id(), f.teams().findCaptain(f.team().id()).orElseThrow().playerId());

            // Promoting an alternate replaces the captain, who keeps their roster spot.
            f.teams().appointCaptain(f.team().id(), f.b().id());
            assertEquals(java.util.Arrays.asList(null, CaptainRole.CAPTAIN, CaptainRole.ALTERNATE), roles(f, f.a(), f.b(), f.c()));
            assertEquals(3, f.players().findByTeam(f.team().id()).size());

            f.teams().removeAppointment(f.team().id(), f.c().id());
            f.teams().removeCaptain(f.team().id());
            assertTrue(f.teams().findLeadership(f.team().id()).isEmpty());
        }
    }

    @Test void databaseRejectsASecondCaptainAndUnknownRoles() throws Exception {
        var f = fixture();
        try (var db = f.db(); Statement st = db.connection().createStatement()) {
            int team = f.team().id();
            st.executeUpdate("INSERT INTO TeamCaptain(team_id, player_id, role) VALUES (" + team + ", " + f.a().id() + ", 'CAPTAIN')");
            assertThrows(java.sql.SQLException.class, () -> st.executeUpdate(
                    "INSERT INTO TeamCaptain(team_id, player_id, role) VALUES (" + team + ", " + f.b().id() + ", 'CAPTAIN')"));
            assertThrows(java.sql.SQLException.class, () -> st.executeUpdate(
                    "INSERT INTO TeamCaptain(team_id, player_id, role) VALUES (" + team + ", " + f.b().id() + ", 'COACH')"));
            assertThrows(java.sql.SQLException.class, () -> st.executeUpdate(
                    "INSERT INTO TeamCaptain(team_id, player_id, role) VALUES (" + team + ", " + f.a().id() + ", 'ALTERNATE')"),
                    "a player holds one role per team");
        }
    }

    @Test void setLeadershipSwapsRolesAtomicallyAndKeepsUnchangedAppointments() {
        var f = fixture();
        try (var db = f.db()) {
            int team = f.team().id();
            f.teams().appointCaptain(team, f.a().id());
            var alternate = f.teams().appointAlternate(team, f.b().id());
            f.teams().setLeadership(team, Map.of(f.a().id(), CaptainRole.ALTERNATE, f.b().id(), CaptainRole.ALTERNATE,
                    f.c().id(), CaptainRole.CAPTAIN));
            assertEquals(List.of(CaptainRole.ALTERNATE, CaptainRole.ALTERNATE, CaptainRole.CAPTAIN), roles(f, f.a(), f.b(), f.c()));
            assertTrue(f.teams().findLeadership(team).contains(alternate), "unchanged appointment keeps its timestamp");

            assertThrows(DataException.class, () -> f.teams().setLeadership(team,
                    Map.of(f.a().id(), CaptainRole.CAPTAIN, f.b().id(), CaptainRole.CAPTAIN)));
            assertThrows(DataException.class, () -> f.teams().setLeadership(team,
                    Map.of(f.a().id(), CaptainRole.CAPTAIN, 999, CaptainRole.ALTERNATE)));
            assertEquals(List.of(CaptainRole.ALTERNATE, CaptainRole.ALTERNATE, CaptainRole.CAPTAIN), roles(f, f.a(), f.b(), f.c()),
                    "failed changes leave the leadership as it was");
        }
    }

    @Test void saveRosterAppointsNewPlayersAndRollsBackEverythingOnFailure() {
        var f = fixture();
        try (var db = f.db()) {
            int team = f.team().id();
            var rookie = new Player(0, team, "Dee", "100000004", null, 4);
            f.players().saveRoster(team, List.of(), List.of(rookie), List.of(), Map.of(),
                    Map.of(rookie, CaptainRole.CAPTAIN, f.a(), CaptainRole.ALTERNATE));
            int rookieId = f.players().findByTeam(team).stream().filter(p -> p.name().equals("Dee")).findFirst().orElseThrow().id();
            assertEquals(rookieId, f.teams().findCaptain(team).orElseThrow().playerId());

            // Captaincy for a player being removed fails the whole save.
            var another = new Player(0, team, "Eve", "100000005", null, 5);
            assertThrows(DataException.class, () -> f.players().saveRoster(team, List.of(f.b().id()), List.of(another),
                    List.of(), Map.of(), Map.of(f.b(), CaptainRole.CAPTAIN)));
            assertEquals(4, f.players().findByTeam(team).size());
            assertEquals(rookieId, f.teams().findCaptain(team).orElseThrow().playerId());

            // The older overloads leave appointments alone.
            f.players().saveRoster(team, List.of(), List.of(another), Map.of());
            assertEquals(2, f.teams().findLeadership(team).size());
        }
    }

    @Test void rosterDialogAssignsCaptainsShowsBadgesAndWarnsBeforeReplacing() throws Exception {
        FxTestSupport.run(() -> {
            Stage stage = new Stage();
            var f = fixture();
            try (var db = f.db()) {
                Navigator.init(stage, f.db().connection());
                League league = new LeagueDao(f.db().connection()).findAll().getFirst();
                Parent root = roster(stage, league, f.team());

                link(root, "Edit Ava").fire();
                radio(root, "rolePlayer").getToggleGroup().selectToggle(radio(root, "roleCaptain"));
                button(root, "Update player").fire();
                assertEquals("Captain (C), replaces Ava", radio(root, "roleCaptain").getText());
                assertTrue(f.teams().findLeadership(f.team().id()).isEmpty(), "nothing is saved before Save roster");

                // A brand-new player can be an alternate before they have an ID.
                ((TextField) root.lookup("#nameField")).setText("Dee");
                ((TextField) root.lookup("#studentField")).setText("100000004");
                ((TextField) root.lookup("#jerseyField")).setText("4");
                radio(root, "roleAlternate").setSelected(true);
                button(root, "Save roster").fire();

                assertEquals(f.a().id(), f.teams().findCaptain(f.team().id()).orElseThrow().playerId());
                assertEquals(2, f.teams().findLeadership(f.team().id()).size());

                root = roster(stage, league, f.team());
                assertEquals(List.of("Captain", "Alternate captain"), root.lookupAll(".captain-badge").stream()
                        .map(node -> ((Label) node).getAccessibleText()).sorted().toList().reversed());
                link(root, "Edit Ava").fire();
                assertTrue(radio(root, "roleCaptain").isSelected());
                assertEquals("Captain (C)", radio(root, "roleCaptain").getText(), "no warning when editing the captain");
                button(root, "Cancel edit").fire();

                // Making Ben captain returns Ava to the ranks.
                link(root, "Edit Ben").fire();
                radio(root, "roleCaptain").setSelected(true);
                button(root, "Save roster").fire();
                assertEquals(f.b().id(), f.teams().findCaptain(f.team().id()).orElseThrow().playerId());
                assertEquals(java.util.Arrays.asList(null, CaptainRole.CAPTAIN), roles(f, f.a(), f.b()));
            } finally {
                stage.close();
            }
            return null;
        });
    }

    private static Parent roster(Stage stage, League league, Team team) throws Exception {
        var loader = new FXMLLoader(App.class.getResource("ui/team-roster.fxml"));
        Parent root = loader.load();
        Object controller = loader.getController();
        var load = controller.getClass().getDeclaredMethod("load", League.class, Team.class);
        load.setAccessible(true);
        load.invoke(controller, league, team);
        stage.setScene(new Scene(root));
        root.applyCss();
        root.layout();
        return root;
    }

    private static RadioButton radio(Parent root, String id) {
        return (RadioButton) root.lookup("#" + id);
    }

    private static Hyperlink link(Parent root, String accessibleText) {
        return root.lookupAll(".hyperlink").stream().map(node -> (Hyperlink) node)
                .filter(link -> accessibleText.equals(link.getAccessibleText())).findFirst().orElseThrow();
    }

    private static Button button(Parent root, String text) {
        return root.lookupAll(".button").stream().map(node -> (Button) node)
                .filter(button -> text.equals(button.getText())).findFirst().orElseThrow();
    }
}
