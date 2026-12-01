package ca.algonquin.courtside.ui;

import ca.algonquin.courtside.dao.DataException;
import ca.algonquin.courtside.model.League;
import ca.algonquin.courtside.model.Player;
import ca.algonquin.courtside.model.Team;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.HPos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Region;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** M2b Team roster. Additions and removals stay in the dialog until Save roster. */
public class RosterController {

    @FXML private Label leagueLabel;
    @FXML private Label teamLabel;
    @FXML private Label countLabel;
    @FXML private GridPane rosterRows;
    @FXML private Label nameLabel;
    @FXML private Label studentLabel;
    @FXML private Label emailLabel;
    @FXML private TextField nameField;
    @FXML private TextField studentField;
    @FXML private TextField emailField;
    @FXML private Label errorLabel;

    private final List<Player> draft = new ArrayList<>();
    private final Set<Integer> removedIds = new LinkedHashSet<>();
    private Team team;
    private boolean saved;

    @FXML
    private void initialize() {
        nameLabel.setLabelFor(nameField);
        studentLabel.setLabelFor(studentField);
        emailLabel.setLabelFor(emailField);
    }

    static boolean open(Window owner, League league, Team team) {
        try {
            FXMLLoader loader = new FXMLLoader(RosterController.class.getResource("team-roster.fxml"));
            Parent root = loader.load();
            RosterController controller = loader.getController();
            controller.load(league, team);

            Stage dialog = new Stage();
            dialog.initOwner(owner);
            dialog.initModality(Modality.WINDOW_MODAL);
            dialog.setTitle(team.name() + " roster");
            dialog.setMinWidth(610);
            dialog.setMinHeight(460);
            Scene scene = new Scene(root);
            scene.getStylesheets().add(RosterController.class.getResource("courtside.css").toExternalForm());
            scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
                if (event.getCode() == KeyCode.ESCAPE) {
                    event.consume();
                    dialog.close();
                }
            });
            dialog.setScene(scene);
            dialog.setOnShown(event -> controller.nameField.requestFocus());
            dialog.showAndWait();
            return controller.saved;
        } catch (IOException e) {
            throw new IllegalStateException("Couldn't open the team roster", e);
        }
    }

    private void load(League league, Team selectedTeam) {
        team = selectedTeam;
        leagueLabel.setText(league.name().toUpperCase(Locale.ROOT) + "  ·  ROSTER");
        teamLabel.setText(team.name().toUpperCase(Locale.ROOT));
        draft.addAll(Navigator.players.findByTeam(team.id()));
        for (double width : new double[]{28, 21, 37, 14}) {
            ColumnConstraints column = new ColumnConstraints();
            column.setPercentWidth(width);
            rosterRows.getColumnConstraints().add(column);
        }
        refreshRows();
    }

    @FXML
    private void onAdd() {
        stagePlayer();
    }

    private boolean stagePlayer() {
        hideError();
        String name = nameField.getText().trim();
        String studentNumber = studentField.getText().trim();
        String email = emailField.getText().trim();
        if (name.isEmpty()) return invalid(nameField, "Player name is required.");
        if (!studentNumber.matches("[0-9]{9}")) {
            return invalid(studentField, "Student number must be 9 digits.");
        }
        if (!email.isEmpty() && !email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) {
            return invalid(emailField, "Enter a valid email address or leave the field blank.");
        }
        try {
            String otherTeam = draft.stream().anyMatch(player -> studentNumber.equals(player.studentNumber()))
                    ? team.name() : Navigator.players.findOtherTeamForStudent(team.id(), studentNumber);
            if (otherTeam != null) {
                return invalid(studentField, "This student is already on " + otherTeam
                        + ". A player can only be on one team per league.");
            }
        } catch (DataException e) {
            showError(e.getMessage());
            return false;
        }

        draft.add(new Player(0, team.id(), name, studentNumber, email.isEmpty() ? null : email));
        nameField.clear();
        studentField.clear();
        emailField.clear();
        refreshRows();
        nameField.requestFocus();
        return true;
    }

    @FXML
    private void onSave() {
        hideError();
        boolean hasInput = !nameField.getText().isBlank() || !studentField.getText().isBlank()
                || !emailField.getText().isBlank();
        if (hasInput && !stagePlayer()) return;

        List<Player> additions = draft.stream().filter(player -> player.id() == 0).toList();
        try {
            if (!removedIds.isEmpty() || !additions.isEmpty()) {
                Navigator.players.saveRoster(team.id(), removedIds, additions);
                saved = true;
            }
            onClose();
        } catch (DataException e) {
            showError(e.getMessage());
        }
    }

    @FXML
    private void onClose() {
        ((Stage) nameField.getScene().getWindow()).close();
    }

    private void refreshRows() {
        draft.sort(Comparator.comparing(Player::name, String.CASE_INSENSITIVE_ORDER));
        countLabel.setText(draft.size() + (draft.size() == 1 ? " player" : " players"));
        rosterRows.getChildren().clear();
        rosterRows.addRow(0, cell("Name", "field-label"), cell("Student #", "field-label"),
                cell("Email", "field-label"));
        if (draft.isEmpty()) {
            rosterRows.add(cell("No players yet.", "muted"), 0, 1, 4, 1);
        }
        for (int index = 0; index < draft.size(); index++) {
            Player player = draft.get(index);
            Hyperlink remove = new Hyperlink("Remove");
            remove.getStyleClass().add("danger-link");
            remove.setAccessibleText("Remove " + player.name() + " from the roster");
            remove.setOnAction(event -> {
                if (player.id() != 0) removedIds.add(player.id());
                draft.remove(player);
                hideError();
                refreshRows();
                nameField.requestFocus();
            });
            GridPane.setHalignment(remove, HPos.RIGHT);
            int row = index * 2 + 1;
            Region divider = new Region();
            divider.getStyleClass().add("roster-divider");
            rosterRows.add(divider, 0, row, 4, 1);
            rosterRows.addRow(row + 1, cell(player.name(), "roster-name"),
                    cell(player.studentNumber(), "roster-student"), cell(player.email(), "muted"), remove);
        }
    }

    private Label cell(String text, String style) {
        Label label = new Label(text == null ? "" : text);
        label.setWrapText(true);
        label.getStyleClass().add(style);
        return label;
    }

    private boolean invalid(TextField field, String message) {
        showError(message);
        field.requestFocus();
        return false;
    }

    private void showError(String message) {
        errorLabel.setText(message);
        errorLabel.setManaged(true);
        errorLabel.setVisible(true);
    }

    private void hideError() {
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);
    }
}
