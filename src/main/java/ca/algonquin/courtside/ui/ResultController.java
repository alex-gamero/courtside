package ca.algonquin.courtside.ui;

import ca.algonquin.courtside.dao.DataException;
import ca.algonquin.courtside.model.Game;
import ca.algonquin.courtside.model.League;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.OptionalInt;

/** M4 Enter result (UC-5): type or step each team's final score; the winner shows before saving. */
public class ResultController {

    private static final DateTimeFormatter KICKER_DATE = DateTimeFormatter.ofPattern("EEE MMM d", Locale.US);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.US);
    private static final int MAX_SCORE = 999;

    @FXML private Label kickerLabel;
    @FXML private Label titleLabel;
    @FXML private Label homeName;
    @FXML private Label awayName;
    @FXML private Label homeWin;
    @FXML private Label awayWin;
    @FXML private TextField homeScore;
    @FXML private TextField awayScore;
    @FXML private Button homeMinus;
    @FXML private Button homePlus;
    @FXML private Button awayMinus;
    @FXML private Button awayPlus;
    @FXML private HBox summaryBox;
    @FXML private Label summaryLabel;
    @FXML private Label errorLabel;

    private Game game;
    private String home;
    private String away;
    private boolean saved;

    /** Opens the dialog and waits. Returns true if a result was saved. */
    static boolean open(Window owner, League league, Game game, String homeTeam, String awayTeam) {
        try {
            FXMLLoader loader = new FXMLLoader(ResultController.class.getResource("enter-result.fxml"));
            Parent root = loader.load();
            ResultController controller = loader.getController();
            controller.fill(league, game, homeTeam, awayTeam);

            Stage dialog = new Stage();
            dialog.initOwner(owner);
            dialog.initModality(Modality.WINDOW_MODAL);
            dialog.setTitle(game.isPlayed() ? "Edit result" : "Enter result");
            dialog.setResizable(false);
            Scene scene = new Scene(root);
            scene.getStylesheets().add(ResultController.class.getResource("courtside.css").toExternalForm());
            dialog.setScene(scene);
            dialog.showAndWait();
            return controller.saved;
        } catch (IOException e) {
            throw new IllegalStateException("Couldn't open the result form", e);
        }
    }

    void fill(League league, Game g, String homeTeam, String awayTeam) {
        game = g;
        home = homeTeam;
        away = awayTeam;
        kickerLabel.setText(String.join("  ·  ", league.name(), KICKER_DATE.format(g.date()),
                TIME.format(g.time()), g.location()).toUpperCase());
        titleLabel.setText(g.isPlayed() ? "EDIT RESULT" : "ENTER RESULT");
        homeName.setText(homeTeam);
        awayName.setText(awayTeam);

        setUpScore(homeScore, homeTeam, g.isPlayed() ? g.homeScore() : 0);
        setUpScore(awayScore, awayTeam, g.isPlayed() ? g.awayScore() : 0);
        homeMinus.setAccessibleText("Remove a point from " + homeTeam);
        homePlus.setAccessibleText("Add a point to " + homeTeam);
        awayMinus.setAccessibleText("Remove a point from " + awayTeam);
        awayPlus.setAccessibleText("Add a point to " + awayTeam);
        preview();
    }

    /** Digits only (up to 3), arrow keys step the score, and every change updates the preview. */
    private void setUpScore(TextField field, String team, int start) {
        field.setTextFormatter(new TextFormatter<String>(c -> c.getControlNewText().matches("\\d{0,3}") ? c : null));
        field.setText(String.valueOf(start));
        field.setAccessibleText(team + " score");
        field.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.UP) { step(field, 1); e.consume(); }
            if (e.getCode() == KeyCode.DOWN) { step(field, -1); e.consume(); }
        });
        field.textProperty().addListener((obs, oldText, newText) -> preview());
    }

    @FXML private void onHomeMinus() { step(homeScore, -1); }
    @FXML private void onHomePlus() { step(homeScore, 1); }
    @FXML private void onAwayMinus() { step(awayScore, -1); }
    @FXML private void onAwayPlus() { step(awayScore, 1); }

    private void step(TextField field, int change) {
        int value = parse(field).orElse(0) + change;
        field.setText(String.valueOf(Math.max(0, Math.min(MAX_SCORE, value))));
    }

    /** Shows who wins (or why the result can't be saved yet) before anything is saved. */
    private void preview() {
        hideError();
        OptionalInt h = parse(homeScore);
        OptionalInt a = parse(awayScore);
        boolean complete = h.isPresent() && a.isPresent();
        boolean homeWins = complete && h.getAsInt() > a.getAsInt();
        boolean awayWins = complete && a.getAsInt() > h.getAsInt();

        homeWin.setVisible(homeWins);
        awayWin.setVisible(awayWins);
        setStyle(homeScore, "winner", homeWins);
        setStyle(awayScore, "winner", awayWins);
        setStyle(summaryBox, "warning", !homeWins && !awayWins);

        if (!complete) {
            summaryLabel.setText("Enter a score for both teams.");
        } else if (homeWins) {
            summaryLabel.setText(home + " win " + h.getAsInt() + " – " + a.getAsInt()
                    + ". The standings update as soon as you save.");
        } else if (awayWins) {
            summaryLabel.setText(away + " win " + a.getAsInt() + " – " + h.getAsInt()
                    + ". The standings update as soon as you save.");
        } else {
            summaryLabel.setText("It's a tie. Games need a winner, so change one of the scores.");
        }
    }

    @FXML
    private void onSave() {
        OptionalInt h = parse(homeScore);
        OptionalInt a = parse(awayScore);
        if (h.isEmpty()) { showError("Scores must be whole numbers, 0 or more.", homeScore); return; }
        if (a.isEmpty()) { showError("Scores must be whole numbers, 0 or more.", awayScore); return; }
        try {
            Navigator.games.saveResult(game.id(), h.getAsInt(), a.getAsInt(), LocalDate.now());
            saved = true;
            onClose();
        } catch (DataException e) {
            showError(e.getMessage(), null);
        }
    }

    @FXML
    private void onClose() {
        ((Stage) titleLabel.getScene().getWindow()).close();
    }

    private static OptionalInt parse(TextField field) {
        String text = field.getText();
        return text == null || text.isBlank() ? OptionalInt.empty() : OptionalInt.of(Integer.parseInt(text));
    }

    private static void setStyle(javafx.scene.Node node, String styleClass, boolean on) {
        node.getStyleClass().remove(styleClass);
        if (on) node.getStyleClass().add(styleClass);
    }

    private void showError(String message, TextField invalid) {
        errorLabel.setText("!  " + message);
        errorLabel.setVisible(true);
        errorLabel.setManaged(true);
        resizeWindow();
        if (invalid != null) invalid.requestFocus();
    }

    private void hideError() {
        if (!errorLabel.isVisible()) return;
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);
        resizeWindow();
    }

    private void resizeWindow() {
        if (errorLabel.getScene() != null && errorLabel.getScene().getWindow() instanceof Stage stage) {
            stage.sizeToScene();
        }
    }
}
