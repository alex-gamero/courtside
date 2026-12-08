package ca.algonquin.courtside;

import ca.algonquin.courtside.dao.*;
import ca.algonquin.courtside.model.*;
import ca.algonquin.courtside.ui.Navigator;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.FlowPane;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;

public class RosterPositionsTest {
    @Test public void savesMultiplePositionsAndPreservesUnchangedPlayers() {
        try (var db = TestDb.fresh()) {
            var sport = new SportDao(db.connection()).createWithPositions("Hockey", List.of("Center", "Right wing"));
            var league = new LeagueDao(db.connection()).create(new League(0, "Winter", sport, "Winter", null));
            var team = new TeamDao(db.connection()).create(new Team(0, league.id(), "A"));
            var players = new PlayerDao(db.connection());
            var positions = new PositionDao(db.connection()).findBySport(sport.id());
            var original = players.create(new Player(0, team.id(), "Original", "123456789", null, 1));
            players.assignPosition(original.id(), positions.getFirst().id());
            var added = new Player(0, team.id(), "New", "234567890", null, 2);
            var unassigned = new Player(0, team.id(), "Unassigned", "345678901", null, 3);
            players.saveRoster(team.id(), List.of(), List.of(added, unassigned),
                    Map.of(added, positions.stream().map(Position::id).toList()));
            var saved = players.findByTeam(team.id());
            assertEquals(3, saved.size());
            assertEquals(positions, players.findPositions(saved.stream().filter(p -> p.name().equals("New")).findFirst().orElseThrow().id()));
            assertEquals(List.of(positions.getFirst()), players.findPositions(original.id()));
            assertTrue(players.findPositions(saved.stream().filter(p -> p.name().equals("Unassigned")).findFirst().orElseThrow().id()).isEmpty());
        }
    }

    @Test public void invalidPositionRollsBackAdditionsAndRemovals() {
        try (var db = TestDb.fresh()) {
            var sports = new SportDao(db.connection());
            var hockey = sports.createWithPositions("Hockey", List.of("Center"));
            var soccer = sports.createWithPositions("Soccer", List.of("Keeper"));
            var positions = new PositionDao(db.connection());
            var center = positions.findBySport(hockey.id()).getFirst();
            var keeper = positions.findBySport(soccer.id()).getFirst();
            var league = new LeagueDao(db.connection()).create(new League(0, "Winter", hockey, "Winter", null));
            var team = new TeamDao(db.connection()).create(new Team(0, league.id(), "A"));
            var players = new PlayerDao(db.connection());
            var original = players.create(new Player(0, team.id(), "Original", "123456789", null, 1));
            players.assignPosition(original.id(), center.id());
            var added = new Player(0, team.id(), "New", "234567890", null, 2);
            assertThrows(DataException.class, () -> players.saveRoster(team.id(), List.of(original.id()), List.of(added),
                    Map.of(added, List.of(center.id(), keeper.id()))));
            assertEquals(List.of(original), players.findByTeam(team.id()));
            assertEquals(List.of(center), players.findPositions(original.id()));
        }
    }

    @Test public void rosterCheckboxesSaveReloadAndResetForNextPlayer() throws Exception {
        FxTestSupport.run(() -> {
            Stage stage = new Stage();
            try (var db = TestDb.fresh()) {
                var sports = new SportDao(db.connection());
                var hockey = sports.createWithPositions("Hockey", List.of("Center", "Right wing"));
                sports.createWithPositions("Soccer", List.of("Keeper"));
                var league = new LeagueDao(db.connection()).create(new League(0, "Winter", hockey, "Winter", null));
                var team = new TeamDao(db.connection()).create(new Team(0, league.id(), "A"));
                Navigator.init(stage, db.connection());
                Parent root = roster(stage, league, team);
                var choices = (FlowPane) root.lookup("#positionChoices");
                var checks = choices.getChildren().stream().map(node -> (CheckBox) node).toList();
                assertEquals(List.of("Center", "Right wing"), checks.stream().map(CheckBox::getText).toList());
                checks.forEach(check -> check.setSelected(true));
                fill(root, "Alice", "123456789", "12");
                button(root, "Add player").fire();
                assertTrue(checks.stream().noneMatch(CheckBox::isSelected));
                assertTrue(new PlayerDao(db.connection()).findByTeam(team.id()).isEmpty());
                // Save includes the next player still in the form, with only their selection.
                fill(root, "Bob", "234567890", "13");
                checks.getFirst().setSelected(true);
                button(root, "Save roster").fire();
                var players = new PlayerDao(db.connection());
                var saved = players.findByTeam(team.id());
                assertEquals(2, saved.size());
                assertEquals(2, players.findPositions(saved.get(0).id()).size());
                assertEquals(1, players.findPositions(saved.get(1).id()).size());
                Parent reopened = roster(stage, league, team);
                assertTrue(reopened.lookupAll(".label").stream().map(node -> ((Label) node).getText())
                        .anyMatch("Positions: Center, Right wing"::equals));
                fill(reopened, "Cancelled", "345678901", "14");
                button(reopened, "Add player").fire();
                button(reopened, "Cancel").fire();
                assertEquals(2, players.findByTeam(team.id()).size());
            } finally {
                stage.close();
            }
            return null;
        });
    }

    @Test public void editsPreserveCaptainAndRollbackOnInvalidPositions() {
        try (var db = TestDb.fresh()) {
            var sport = new SportDao(db.connection()).createWithPositions("Hockey", List.of("Center", "Wing"));
            var league = new LeagueDao(db.connection()).create(new League(0, "Winter", sport, "Winter", null));
            var teams = new TeamDao(db.connection());
            var team = teams.create(new Team(0, league.id(), "A"));
            var players = new PlayerDao(db.connection());
            var positions = new PositionDao(db.connection()).findBySport(sport.id());
            var original = players.create(new Player(0, team.id(), "Alice", "123456789", null, 1));
            var other = players.create(new Player(0, team.id(), "Bob", "234567890", null, 2));
            var captain = teams.appointCaptain(team.id(), original.id());
            players.assignPosition(original.id(), positions.getFirst().id());
            var edited = new Player(original.id(), team.id(), "Alicia", "345678901", "a@example.com", 3);
            assertThrows(DataException.class, () -> players.saveRoster(team.id(), List.of(other.id()), List.of(),
                    List.of(edited), Map.of(edited, List.of(Integer.MAX_VALUE))));
            assertEquals(List.of(original, other), players.findByTeam(team.id()));
            assertEquals(List.of(positions.getFirst()), players.findPositions(original.id()));
            players.saveRoster(team.id(), List.of(), List.of(), List.of(edited),
                    Map.of(edited, positions.stream().map(Position::id).toList()));
            assertEquals(List.of(edited, other), players.findByTeam(team.id()));
            assertEquals(positions, players.findPositions(original.id()));
            assertEquals(captain, teams.findCaptain(team.id()).orElseThrow());
            var duplicate = new Player(edited.id(), team.id(), "Alicia", other.studentNumber(), null, 4);
            assertThrows(DataException.class, () -> players.saveRoster(team.id(), List.of(), List.of(), List.of(duplicate), Map.of()));
            var duplicateJersey = new Player(edited.id(), team.id(), "Alicia", edited.studentNumber(), null, other.jerseyNumber());
            assertThrows(DataException.class, () -> players.saveRoster(team.id(), List.of(), List.of(), List.of(duplicateJersey), Map.of()));
            assertEquals(List.of(edited, other), players.findByTeam(team.id()));
        }
    }

    @Test public void editsDraftAndSavedPlayersAndCancelDiscardsChanges() throws Exception {
        FxTestSupport.run(() -> {
            Stage stage = new Stage();
            try (var db = TestDb.fresh()) {
                var sport = new SportDao(db.connection()).createWithPositions("Hockey", List.of("Center", "Wing"));
                var league = new LeagueDao(db.connection()).create(new League(0, "Winter", sport, "Winter", null));
                var team = new TeamDao(db.connection()).create(new Team(0, league.id(), "A"));
                var players = new PlayerDao(db.connection());
                Navigator.init(stage, db.connection());
                Parent root = roster(stage, league, team);
                fill(root, "Alice", "123456789", "12");
                checks(root).getFirst().setSelected(true);
                button(root, "Add player").fire();
                link(root, "Edit Alice").fire();
                assertEquals("Alice", ((TextField) root.lookup("#nameField")).getText());
                assertTrue(checks(root).getFirst().isSelected());
                fill(root, "Alicia", "234567890", "13");
                ((TextField) root.lookup("#emailField")).setText("alicia@example.com");
                checks(root).forEach(check -> check.setSelected(true));
                button(root, "Update player").fire();
                assertEquals("1 player", ((Label) root.lookup("#countLabel")).getText());
                assertTrue(players.findByTeam(team.id()).isEmpty());
                button(root, "Save roster").fire();
                Player saved = players.findByTeam(team.id()).getFirst();
                assertEquals("Alicia", saved.name());
                assertEquals("234567890", saved.studentNumber());
                assertEquals("alicia@example.com", saved.email());
                assertEquals(13, saved.jerseyNumber());
                assertEquals(2, players.findPositions(saved.id()).size());

                root = roster(stage, league, team);
                link(root, "Edit Alicia").fire();
                assertEquals("alicia@example.com", ((TextField) root.lookup("#emailField")).getText());
                assertTrue(checks(root).stream().allMatch(CheckBox::isSelected));
                fill(root, "Discarded", "345678901", "14");
                button(root, "Cancel edit").fire();
                assertEquals("", ((TextField) root.lookup("#nameField")).getText());
                link(root, "Edit Alicia").fire();
                assertEquals("Alicia", ((TextField) root.lookup("#nameField")).getText());
                fill(root, "Also discarded", "345678901", "14");
                button(root, "Update player").fire();
                button(root, "Cancel").fire();
                assertEquals(List.of(saved), players.findByTeam(team.id()));

                root = roster(stage, league, team);
                link(root, "Edit Alicia").fire();
                ((TextField) root.lookup("#nameField")).setText("Alice updated");
                ((TextField) root.lookup("#emailField")).clear();
                checks(root).forEach(check -> check.setSelected(false));
                // Save roster applies the active edit, retaining the same student and jersey.
                button(root, "Save roster").fire();
                Player updated = players.findByTeam(team.id()).getFirst();
                assertEquals(saved.id(), updated.id());
                assertEquals("Alice updated", updated.name());
                assertNull(updated.email());
                assertTrue(players.findPositions(saved.id()).isEmpty());
            } finally {
                stage.close();
            }
            return null;
        });
    }

    private static List<CheckBox> checks(Parent root) {
        return ((FlowPane) root.lookup("#positionChoices")).getChildren().stream().map(node -> (CheckBox) node).toList();
    }

    private static Hyperlink link(Parent root, String accessibleText) {
        return root.lookupAll(".hyperlink").stream().map(node -> (Hyperlink) node)
                .filter(link -> accessibleText.equals(link.getAccessibleText())).findFirst().orElseThrow();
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

    private static void fill(Parent root, String name, String student, String jersey) {
        ((TextField) root.lookup("#nameField")).setText(name);
        ((TextField) root.lookup("#studentField")).setText(student);
        ((TextField) root.lookup("#jerseyField")).setText(jersey);
    }

    private static Button button(Parent root, String text) {
        return root.lookupAll(".button").stream().map(node -> (Button) node)
                .filter(button -> text.equals(button.getText())).findFirst().orElseThrow();
    }
}
