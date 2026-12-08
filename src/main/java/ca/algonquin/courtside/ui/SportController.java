package ca.algonquin.courtside.ui;

import ca.algonquin.courtside.dao.DataException;
import ca.algonquin.courtside.model.Sport;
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
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Region;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** New sport dialog. Positions remain a draft until Save sport. */
public class SportController {
    @FXML private TextField nameField;
    @FXML private TextField positionField;
    @FXML private Label nameLabel;
    @FXML private Label positionLabel;
    @FXML private Label countLabel;
    @FXML private Label errorLabel;
    @FXML private GridPane positionRows;

    private final List<String> draft = new ArrayList<>();
    private Sport savedSport;

    @FXML
    private void initialize() {
        nameLabel.setLabelFor(nameField);
        positionLabel.setLabelFor(positionField);
        refreshRows();
    }

    static Sport open(Window owner) {
        try {
            FXMLLoader loader = new FXMLLoader(SportController.class.getResource("new-sport.fxml"));
            Parent root = loader.load();
            SportController controller = loader.getController();
            Stage dialog = new Stage();
            dialog.initOwner(owner);
            dialog.initModality(Modality.WINDOW_MODAL);
            dialog.setTitle("New sport");
            dialog.setMinWidth(510);
            dialog.setMinHeight(520);
            Scene scene = new Scene(root);
            scene.getStylesheets().add(SportController.class.getResource("courtside.css").toExternalForm());
            scene.addEventFilter(KeyEvent.KEY_PRESSED, event -> {
                if (event.getCode() == KeyCode.ESCAPE) {
                    event.consume();
                    dialog.close();
                }
            });
            dialog.setScene(scene);
            dialog.setOnShown(event -> controller.nameField.requestFocus());
            dialog.showAndWait();
            return controller.savedSport;
        } catch (IOException e) {
            throw new IllegalStateException("Couldn't open the new sport dialog", e);
        }
    }

    @FXML
    private void onAdd() {
        stagePosition();
    }

    private boolean stagePosition() {
        hideError();
        String name = positionField.getText().trim();
        if (name.isEmpty()) return invalid(positionField, "Position name is required.");
        if (draft.stream().anyMatch(position -> position.equalsIgnoreCase(name))) {
            return invalid(positionField, "That position is already in the list.");
        }
        draft.add(name);
        positionField.clear();
        refreshRows();
        positionField.requestFocus();
        return true;
    }

    @FXML
    private void onSave() {
        hideError();
        if (nameField.getText().isBlank()) {
            invalid(nameField, "Sport name is required.");
            return;
        }
        if (!positionField.getText().isBlank() && !stagePosition()) return;
        try {
            savedSport = Navigator.sports.createWithPositions(nameField.getText(), List.copyOf(draft));
            onClose();
        } catch (DataException e) {
            invalid(nameField, e.getMessage());
        }
    }

    @FXML
    private void onClose() {
        ((Stage) nameField.getScene().getWindow()).close();
    }

    private void refreshRows() {
        countLabel.setText(draft.size() + (draft.size() == 1 ? " position" : " positions"));
        positionRows.getChildren().clear();
        if (draft.isEmpty()) {
            Label empty = new Label("No positions yet. Add the positions this sport uses below.");
            empty.setWrapText(true);
            empty.getStyleClass().add("muted");
            positionRows.add(empty, 0, 0, 2, 1);
        }
        for (int i = 0; i < draft.size(); i++) {
            String position = draft.get(i);
            Label label = new Label(position);
            label.setWrapText(true);
            label.getStyleClass().add("roster-name");
            Hyperlink remove = new Hyperlink("Remove");
            remove.getStyleClass().add("danger-link");
            remove.setAccessibleText("Remove position " + position);
            remove.setOnAction(event -> {
                draft.remove(position);
                hideError();
                refreshRows();
                positionField.requestFocus();
            });
            GridPane.setHalignment(remove, HPos.RIGHT);
            Region divider = new Region();
            divider.getStyleClass().add("roster-divider");
            positionRows.add(divider, 0, i * 2, 2, 1);
            positionRows.addRow(i * 2 + 1, label, remove);
        }
    }

    private boolean invalid(TextField field, String message) {
        errorLabel.setText(message);
        errorLabel.setVisible(true);
        errorLabel.setManaged(true);
        field.requestFocus();
        return false;
    }

    private void hideError() {
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);
    }
}
