package ca.algonquin.courtside.ui;

import ca.algonquin.courtside.dao.DataException;
import ca.algonquin.courtside.model.Game;
import ca.algonquin.courtside.model.League;
import ca.algonquin.courtside.model.Team;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Control;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;
import javafx.util.StringConverter;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/** M3b Game form: schedule a new game (UC-3) or edit and cancel an existing one (UC-4). */
public class GameFormController {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.US);
    private static final DateTimeFormatter MONTH_DAY = DateTimeFormatter.ofPattern("MMM d", Locale.US);
    private static final DateTimeFormatter FULL_DATE = DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.US);

    @FXML private Label leagueLabel;
    @FXML private Label titleLabel;
    @FXML private ComboBox<Team> homeBox;
    @FXML private ComboBox<Team> awayBox;
    @FXML private DatePicker datePicker;
    @FXML private ComboBox<LocalTime> timeBox;
    @FXML private TextField locationField;
    @FXML private Label errorLabel;
    @FXML private Hyperlink cancelGameLink;

    private League league;
    /** null when scheduling a new game. */
    private Game game;
    /** The week to show after the dialog closes; stays null when nothing changed. */
    private LocalDate changedDate;

    /**
     * Opens the form as a dialog and waits until it closes.
     * Pass game = null to schedule a new one. Returns the date to show if a game was saved or cancelled.
     */
    static Optional<LocalDate> open(Window owner, League league, List<Team> teams, Game game, LocalDate suggestedDate) {
        try {
            FXMLLoader loader = new FXMLLoader(GameFormController.class.getResource("game-form.fxml"));
            Parent root = loader.load();
            GameFormController controller = loader.getController();
            controller.fill(league, teams, game, suggestedDate);

            Stage dialog = new Stage();
            dialog.initOwner(owner);
            dialog.initModality(Modality.WINDOW_MODAL);
            dialog.setTitle(game == null ? "Schedule a game" : "Edit game");
            dialog.setResizable(false);
            Scene scene = new Scene(root);
            scene.getStylesheets().add(GameFormController.class.getResource("courtside.css").toExternalForm());
            dialog.setScene(scene);
            dialog.showAndWait();
            return Optional.ofNullable(controller.changedDate);
        } catch (IOException e) {
            throw new IllegalStateException("Couldn't open the game form", e);
        }
    }

    void fill(League l, List<Team> teams, Game g, LocalDate suggestedDate) {
        league = l;
        game = g;
        leagueLabel.setText(l.name().toUpperCase());

        StringConverter<Team> teamName = new StringConverter<>() {
            @Override public String toString(Team t) { return t == null ? "" : t.name(); }
            @Override public Team fromString(String s) { return null; }
        };
        for (ComboBox<Team> box : List.of(homeBox, awayBox)) {
            box.getItems().setAll(teams);
            box.setConverter(teamName);
        }
        for (LocalTime t = LocalTime.of(8, 0); !t.isAfter(LocalTime.of(22, 0)); t = t.plusMinutes(30)) {
            timeBox.getItems().add(t);
        }
        datePicker.setConverter(new StringConverter<>() {
            @Override public String toString(LocalDate d) { return d == null ? "" : FULL_DATE.format(d); }
            @Override public LocalDate fromString(String s) { return datePicker.getValue(); }
        });
        timeBox.setConverter(new StringConverter<>() {
            @Override public String toString(LocalTime t) { return t == null ? "" : TIME.format(t); }
            @Override public LocalTime fromString(String s) { return null; }
        });

        if (g == null) {
            titleLabel.setText("SCHEDULE A GAME");
            datePicker.setValue(suggestedDate);
            timeBox.setValue(LocalTime.of(19, 0));
            locationField.setText(l.location() == null ? "" : l.location());
            cancelGameLink.setVisible(false);
            cancelGameLink.setManaged(false);
        } else {
            titleLabel.setText("EDIT GAME");
            homeBox.setValue(team(teams, g.homeTeamId()));
            awayBox.setValue(team(teams, g.awayTeamId()));
            datePicker.setValue(g.date());
            if (!timeBox.getItems().contains(g.time())) {
                timeBox.getItems().add(g.time());
                timeBox.getItems().sort(null);
            }
            timeBox.setValue(g.time());
            locationField.setText(g.location());
        }
    }

    @FXML
    private void onSave() {
        hideError();
        Team home = homeBox.getValue();
        Team away = awayBox.getValue();
        LocalDate date = datePicker.getValue();
        LocalTime time = timeBox.getValue();
        String location = locationField.getText() == null ? "" : locationField.getText().trim();

        if (home == null) { showError("Pick the home team.", homeBox); return; }
        if (away == null) { showError("Pick the away team.", awayBox); return; }
        if (home.id() == away.id()) { showError("A team can't play itself. Pick two different teams.", awayBox); return; }
        if (date == null) { showError("Pick a date.", datePicker); return; }
        if (time == null) { showError("Pick a time.", timeBox); return; }
        if (location.isEmpty()) { showError("Location is required.", locationField); return; }

        if (!confirmDoubleBooking(home, away, date)) return;
        if (game != null && game.isPlayed() && !confirm("This game already has a result",
                "Changing it will change the standings. Save anyway?", "Save anyway")) return;

        Game edited = new Game(game == null ? 0 : game.id(), league.id(), home.id(), away.id(),
                date, time, location, null, null);
        try {
            if (game == null) {
                Navigator.games.create(edited);
            } else {
                Navigator.games.update(edited);
            }
            close(date);
        } catch (DataException e) {
            showError(e.getMessage(), null);
        }
    }

    @FXML
    private void onCancelGame() {
        String matchup = homeBox.getConverter().toString(team(homeBox.getItems(), game.homeTeamId()))
                + " vs " + awayBox.getConverter().toString(team(awayBox.getItems(), game.awayTeamId()));
        String detail = game.isPlayed()
                ? "Its result is removed too, so the standings will change. This can't be undone."
                : "This can't be undone.";
        if (!confirm("Cancel " + matchup + "?", detail, "Cancel game")) return;
        try {
            Navigator.games.delete(game.id());
            close(game.date());
        } catch (DataException e) {
            showError(e.getMessage(), null);
        }
    }

    @FXML
    private void onClose() {
        ((Stage) titleLabel.getScene().getWindow()).close();
    }

    /** UC-3: warns when either team already has a game that day, and lets the user continue. */
    private boolean confirmDoubleBooking(Team home, Team away, LocalDate date) {
        for (Game other : Navigator.games.findBetween(league.id(), date, date)) {
            if (game != null && other.id() == game.id()) continue;
            for (Team t : List.of(home, away)) {
                if (other.homeTeamId() == t.id() || other.awayTeamId() == t.id()) {
                    return confirm(t.name() + " already plays on " + MONTH_DAY.format(date),
                            "Schedule this game anyway? Choose Cancel to change the date.", "Schedule anyway");
                }
            }
        }
        return true;
    }

    private boolean confirm(String title, String detail, String yesText) {
        ButtonType yes = new ButtonType(yesText, ButtonBar.ButtonData.OK_DONE);
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, detail, yes, ButtonType.CANCEL);
        alert.initOwner(titleLabel.getScene().getWindow());
        alert.setTitle(title);
        alert.setHeaderText(title);
        return alert.showAndWait().filter(b -> b == yes).isPresent();
    }

    private void close(LocalDate date) {
        changedDate = date;
        onClose();
    }

    private void showError(String message, Control invalid) {
        errorLabel.setText("!  " + message);
        errorLabel.setVisible(true);
        errorLabel.setManaged(true);
        resizeWindow();
        if (invalid != null) invalid.requestFocus();
    }

    private void hideError() {
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);
        resizeWindow();
    }

    /** Grows or shrinks the dialog when the error message appears or goes away, so the buttons stay visible. */
    private void resizeWindow() {
        if (errorLabel.getScene() != null && errorLabel.getScene().getWindow() instanceof Stage stage) {
            stage.sizeToScene();
        }
    }

    private static Team team(List<Team> teams, int id) {
        return teams.stream().filter(t -> t.id() == id).findFirst().orElse(null);
    }
}
