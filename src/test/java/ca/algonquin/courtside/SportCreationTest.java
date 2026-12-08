package ca.algonquin.courtside;

import ca.algonquin.courtside.dao.DataException;
import ca.algonquin.courtside.dao.PositionDao;
import ca.algonquin.courtside.dao.SportDao;
import ca.algonquin.courtside.model.Position;
import ca.algonquin.courtside.ui.Navigator;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class SportCreationTest {
    @Test public void dialogValidatesDraftAndSavesPositionsIntoLeagueSportMenu() throws Exception {
        FxTestSupport.run(() -> {
            Stage owner = new Stage();
            Stage dialog = new Stage();
            try (var db = TestDb.fresh()) {
                Navigator.init(owner, db.connection());
                Parent root = FXMLLoader.load(App.class.getResource("ui/new-sport.fxml"));
                dialog.setScene(new Scene(root));
                root.applyCss();
                root.layout();
                TextField name = (TextField) root.lookup("#nameField");
                TextField position = (TextField) root.lookup("#positionField");
                Label error = (Label) root.lookup("#errorLabel");
                Label count = (Label) root.lookup("#countLabel");
                Button add = button(root, "Add");
                Button save = button(root, "Save sport");
                save.fire();
                assertTrue(error.isVisible());
                name.setText("Rugby");
                position.setText("Wing");
                add.fire();
                assertEquals("1 position", count.getText());
                position.setText("wing");
                add.fire();
                assertTrue(error.isVisible());
                assertEquals("1 position", count.getText());
                ((Hyperlink) root.lookupAll(".hyperlink").iterator().next()).fire();
                assertEquals("0 positions", count.getText());
                // Save also includes the position still typed in the input.
                position.setText("Fly-half");
                save.fire();
                var sport = new SportDao(db.connection()).findByName("Rugby").orElseThrow();
                assertEquals(List.of("Fly-half"), new PositionDao(db.connection()).findBySport(sport.id())
                        .stream().map(Position::name).toList());
                Navigator.showSetup(null);
                ComboBox<?> sports = (ComboBox<?>) owner.getScene().lookup("#sportBox");
                assertTrue(sports.getItems().contains(sport));
                assertEquals(2, sports.getItems().size()); // Saved sport plus New sport action.
                assertFalse(sports.isEditable());
                Parent cancelled = FXMLLoader.load(App.class.getResource("ui/new-sport.fxml"));
                dialog.setScene(new Scene(cancelled));
                ((TextField) cancelled.lookup("#nameField")).setText("Unsaved sport");
                button(cancelled, "Close").fire();
                assertEquals(1, new SportDao(db.connection()).findAll().size());
            } finally {
                dialog.close();
                owner.close();
            }
            return null;
        });
    }

    private static Button button(Parent root, String text) {
        return root.lookupAll(".button").stream().map(node -> (Button) node)
                .filter(button -> text.equals(button.getText())).findFirst().orElseThrow();
    }

    @Test public void savesSportAndPositions() {
        try (var db = TestDb.fresh()) {
            var sports = new SportDao(db.connection());
            var sport = sports.createWithPositions(" Rugby ", List.of(" Fly-half ", "Wing"));
            assertEquals("Rugby", sport.name());
            assertEquals(sport, sports.findByName("rugby").orElseThrow());
            assertEquals(List.of("Fly-half", "Wing"), new PositionDao(db.connection())
                    .findBySport(sport.id()).stream().map(Position::name).toList());
        }
    }

    @Test public void rollsBackSportAndEarlierPositionsWhenAPositionFails() throws Exception {
        try (var db = TestDb.fresh()) {
            var sports = new SportDao(db.connection());
            assertThrows(DataException.class, () -> sports.createWithPositions("Rugby", List.of("Wing", "wing")));
            assertTrue(sports.findAll().isEmpty());
            try (var statement = db.connection().createStatement();
                 var rows = statement.executeQuery("SELECT COUNT(*) FROM Position")) {
                assertTrue(rows.next());
                assertEquals(0, rows.getInt(1));
            }
            assertTrue(db.connection().getAutoCommit());
        }
    }

    @Test public void rejectsBlankNamesAndDuplicateSportsWithoutChangingExistingPositions() {
        try (var db = TestDb.fresh()) {
            var sports = new SportDao(db.connection());
            assertThrows(DataException.class, () -> sports.createWithPositions(" ", List.of()));
            assertThrows(DataException.class, () -> sports.createWithPositions("Rugby", List.of(" ")));
            assertTrue(sports.findAll().isEmpty());
            var sport = sports.createWithPositions("Rugby", List.of("Wing"));
            assertThrows(DataException.class, () -> sports.createWithPositions("rugby", List.of("Fly-half")));
            assertEquals(List.of("Wing"), new PositionDao(db.connection()).findBySport(sport.id())
                    .stream().map(Position::name).toList());
        }
    }

    @Test public void allowsSportsWithoutNamedPositions() {
        try (var db = TestDb.fresh()) {
            var sport = new SportDao(db.connection()).createWithPositions("Running", List.of());
            assertTrue(new PositionDao(db.connection()).findBySport(sport.id()).isEmpty());
        }
    }
}
