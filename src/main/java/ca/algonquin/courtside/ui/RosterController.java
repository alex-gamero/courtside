package ca.algonquin.courtside.ui;

import ca.algonquin.courtside.dao.DataException;
import ca.algonquin.courtside.model.League;
import ca.algonquin.courtside.model.Player;
import ca.algonquin.courtside.model.Position;
import ca.algonquin.courtside.model.Team;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.HPos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Button;
import javafx.scene.layout.VBox;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Region;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/** M2b Team roster. All changes stay in the dialog until Save roster. */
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
    @FXML private TextField jerseyField;
    @FXML private Label errorLabel;
    @FXML private FlowPane positionChoices;
    @FXML private Label formTitle;
    @FXML private Button applyPlayerButton;
    @FXML private Button cancelEditButton;

    private final List<Player> draft = new ArrayList<>();
    private final Map<Player, List<Position>> draftPositions = new LinkedHashMap<>();
    private final Map<Position, CheckBox> positionChecks = new LinkedHashMap<>();
    private final Set<Integer> removedIds = new LinkedHashSet<>();
    private final Set<Integer> updatedIds = new LinkedHashSet<>();
    private Player editing;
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
            dialog.setMinHeight(560);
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
        for (Player player : draft) {
            draftPositions.put(player, Navigator.players.findPositions(player.id()));
        }
        for (Position position : Navigator.positions.findBySport(league.sport().id())) {
            CheckBox check = new CheckBox(position.name());
            check.setAccessibleText("Player position: " + position.name());
            positionChecks.put(position, check);
            positionChoices.getChildren().add(check);
        }
        if (positionChecks.isEmpty()) {
            positionChoices.getChildren().add(cell("No positions defined for this sport.", "muted"));
        }
        for (double width : new double[]{25, 19, 32, 11, 13}) {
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
        int jerseyNumber;
        String jerseyText = jerseyField.getText().trim();
        if (!jerseyText.matches("[0-9]+")) {
            return invalid(jerseyField, "Enter a jersey number using digits only.");
        }
        try {
            jerseyNumber = Integer.parseInt(jerseyText);
        } catch (NumberFormatException e) {
            return invalid(jerseyField, "That jersey number is too large.");
        }
        if (draft.stream().anyMatch(player -> player != editing && Integer.valueOf(jerseyNumber).equals(player.jerseyNumber()))) {
            return invalid(jerseyField, "Jersey #" + jerseyNumber + " is already taken on this team.");
        }
        try {
            String otherTeam = draft.stream().anyMatch(player -> player != editing && studentNumber.equals(player.studentNumber()))
                    ? team.name() : Navigator.players.findOtherTeamForStudent(team.id(), studentNumber);
            if (otherTeam != null) {
                return invalid(studentField, "This student is already on " + otherTeam
                        + ". A player can only be on one team per league.");
            }
        } catch (DataException e) {
            showError(e.getMessage());
            return false;
        }

        Player player = new Player(editing == null ? 0 : editing.id(), team.id(), name, studentNumber, email.isEmpty() ? null : email, jerseyNumber);
        if (editing != null) {
            draft.remove(editing);
            draftPositions.remove(editing);
            if (editing.id() != 0) updatedIds.add(editing.id());
        }
        draft.add(player);
        draftPositions.put(player, positionChecks.entrySet().stream()
                .filter(entry -> entry.getValue().isSelected()).map(Map.Entry::getKey).toList());
        resetForm();
        refreshRows();
        nameField.requestFocus();
        return true;
    }

    private void edit(Player player) {
        if (player == editing) return;
        if (hasInput() && !stagePlayer()) return;
        hideError();
        editing = player;
        nameField.setText(player.name());
        studentField.setText(player.studentNumber());
        emailField.setText(player.email() == null ? "" : player.email());
        jerseyField.setText(player.jerseyNumber() == null ? "" : player.jerseyNumber().toString());
        List<Position> selected = draftPositions.getOrDefault(player, List.of());
        positionChecks.forEach((position, check) -> check.setSelected(selected.contains(position)));
        formTitle.setText("Editing " + player.name());
        applyPlayerButton.setText("Update player");
        applyPlayerButton.setAccessibleText("Update player in draft roster");
        cancelEditButton.setVisible(true);
        cancelEditButton.setManaged(true);
        nameField.requestFocus();
    }

    @FXML
    private void onCancelEdit() {
        resetForm();
        hideError();
    }

    private void resetForm() {
        editing = null;
        positionChecks.values().forEach(check -> check.setSelected(false));
        nameField.clear();
        studentField.clear();
        emailField.clear();
        jerseyField.clear();
        formTitle.setText("Add player");
        applyPlayerButton.setText("Add player");
        applyPlayerButton.setAccessibleText("Add player to draft roster");
        cancelEditButton.setVisible(false);
        cancelEditButton.setManaged(false);
    }

    private boolean hasInput() {
        return editing != null || !nameField.getText().isBlank() || !studentField.getText().isBlank()
                || !emailField.getText().isBlank() || !jerseyField.getText().isBlank()
                || positionChecks.values().stream().anyMatch(CheckBox::isSelected);
    }

    @FXML
    private void onSave() {
        hideError();
        if (hasInput() && !stagePlayer()) return;

        List<Player> additions = draft.stream().filter(player -> player.id() == 0).toList();
        List<Player> updates = draft.stream().filter(player -> updatedIds.contains(player.id())).toList();
        try {
            if (!removedIds.isEmpty() || !additions.isEmpty() || !updates.isEmpty()) {
                Map<Player, List<Integer>> positionIds = new LinkedHashMap<>();
                for (Player player : draft) {
                    positionIds.put(player, draftPositions.get(player).stream().map(Position::id).toList());
                }
                Navigator.players.saveRoster(team.id(), removedIds, additions, updates, positionIds);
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
                cell("Email", "field-label"), cell("Jersey #", "field-label"));
        if (draft.isEmpty()) {
            rosterRows.add(cell("No players yet.", "muted"), 0, 1, 5, 1);
        }
        for (int index = 0; index < draft.size(); index++) {
            Player player = draft.get(index);
            Hyperlink edit = new Hyperlink("Edit");
            edit.setAccessibleText("Edit " + player.name());
            edit.setOnAction(event -> edit(player));
            Hyperlink remove = new Hyperlink("Remove");
            remove.getStyleClass().add("danger-link");
            remove.setAccessibleText("Remove " + player.name() + " from the roster");
            remove.setOnAction(event -> {
                if (player.id() != 0) removedIds.add(player.id());
                updatedIds.remove(player.id());
                if (player == editing) resetForm();
                draft.remove(player);
                draftPositions.remove(player);
                hideError();
                refreshRows();
                nameField.requestFocus();
            });
            VBox actions = new VBox(2, edit, remove);
            actions.setAlignment(Pos.CENTER_RIGHT);
            GridPane.setHalignment(actions, HPos.RIGHT);
            int row = index * 3 + 1;
            Region divider = new Region();
            divider.getStyleClass().add("roster-divider");
            rosterRows.add(divider, 0, row, 5, 1);
            rosterRows.addRow(row + 1, cell(player.name(), "roster-name"),
                    cell(player.studentNumber(), "roster-student"), cell(player.email(), "muted"),
                    cell(player.jerseyNumber() == null ? "—" : player.jerseyNumber().toString(), "roster-student"), actions);
            String positions = draftPositions.getOrDefault(player, List.of()).stream()
                    .map(Position::name).collect(Collectors.joining(", "));
            rosterRows.add(cell("Positions: " + (positions.isEmpty() ? "Not assigned" : positions), "muted"),
                    0, row + 2, 5, 1);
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
