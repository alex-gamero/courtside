package ca.algonquin.courtside.ui;

import ca.algonquin.courtside.dao.DataException;
import ca.algonquin.courtside.model.Game;
import ca.algonquin.courtside.model.League;
import ca.algonquin.courtside.model.Team;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.AccessibleRole;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.Hyperlink;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseEvent;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/** M3 Schedule: one week of the league as a calendar. Click a game card to edit or cancel it (M3b). */
public class ScheduleController {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm a", Locale.US);
    private static final DateTimeFormatter DAY_NAME = DateTimeFormatter.ofPattern("EEE", Locale.US);
    private static final DateTimeFormatter MONTH_DAY = DateTimeFormatter.ofPattern("MMM d", Locale.US);
    private static final DateTimeFormatter SPOKEN_DATE = DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US);

    @FXML private HBox topBar;
    @FXML private Label weekTitle;
    @FXML private Label weekRange;
    @FXML private Button prevButton;
    @FXML private Button nextButton;
    @FXML private StackPane newGameHolder;
    @FXML private Button newGameButton;
    @FXML private Label hintLabel;
    @FXML private Label errorLabel;
    @FXML private HBox week;

    private final Label leagueCrumb = new Label();
    private final Tooltip needTeams = new Tooltip("Add at least 2 teams first");
    private League league;
    private LocalDate weekStart;
    private List<Game> scheduledGames = List.of();
    private Map<Integer, String> teamNames = Map.of();

    @FXML
    private void initialize() {
        Label word = new Label("Courtside");
        word.getStyleClass().add("logo-word");
        Label slash = new Label("/");
        slash.getStyleClass().add("band-meta");
        HBox brand = new HBox(12, new Logo(28, "#0F4D32", "#F4F1EA"), word, slash, leagueCrumb);
        brand.setAlignment(Pos.CENTER_LEFT);
        topBar.getChildren().add(0, brand);
    }

    void load(League l) {
        league = l;
        leagueCrumb.setText(l.name());
        showWeekOf(LocalDate.now());
    }

    /** Jumps to the week (Monday to Sunday) that contains this date. */
    void showWeekOf(LocalDate date) {
        weekStart = monday(date);
        refresh();
    }

    @FXML
    private void onSetup() {
        Navigator.showSetup(league);
    }

    @FXML
    private void onStandings() {
        Navigator.showStandings(league);
    }

    @FXML
    private void onPrevWeek() {
        previousGameWeek().ifPresent(this::showWeekOf);
    }

    @FXML
    private void onNextWeek() {
        nextGameWeek().ifPresent(this::showWeekOf);
    }

    @FXML
    private void onScheduleGame() {
        LocalDate today = LocalDate.now();
        boolean todayInWeek = !today.isBefore(weekStart) && !today.isAfter(weekStart.plusDays(6));
        openForm(null, todayInWeek ? today : weekStart);
    }

    private void openForm(Game game, LocalDate suggestedDate) {
        hideError();
        try {
            List<Team> teams = Navigator.teams.findByLeague(league.id());
            GameFormController.open(week.getScene().getWindow(), league, teams, game, suggestedDate)
                    .ifPresent(this::showWeekOf);
        } catch (DataException e) {
            showError(e.getMessage());
        }
    }

    private void refresh() {
        List<Team> teams = Navigator.teams.findByLeague(league.id());
        teamNames = teams.stream().collect(Collectors.toMap(Team::id, Team::name));
        scheduledGames = Navigator.games.findByLeague(league.id()).stream()
                .filter(Game::isScheduled)
                .sorted(Comparator.comparing(g -> g.schedule().scheduledAt()))
                .toList();
        LocalDate weekEnd = weekStart.plusDays(6);
        List<Game> thisWeek = Navigator.games.findBetween(league.id(), weekStart, weekEnd);

        weekTitle.setText(weekLabel());
        weekRange.setText(rangeLabel(weekStart, weekEnd));
        prevButton.setDisable(previousGameWeek().isEmpty());
        nextButton.setDisable(nextGameWeek().isEmpty());

        boolean enoughTeams = teams.size() >= 2;
        newGameButton.setDisable(!enoughTeams);
        hintLabel.setVisible(!enoughTeams);
        hintLabel.setManaged(!enoughTeams);
        if (enoughTeams) {
            Tooltip.uninstall(newGameHolder, needTeams);
        } else {
            Tooltip.install(newGameHolder, needTeams);
        }

        week.getChildren().clear();
        LocalDate today = LocalDate.now();
        for (int i = 0; i < 7; i++) {
            LocalDate day = weekStart.plusDays(i);
            VBox column = new VBox(10, dayHeader(day, day.equals(today)));
            column.getStyleClass().add("day-column");
            column.setPrefWidth(0);
            column.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(column, Priority.ALWAYS);
            List<Game> games = thisWeek.stream().filter(g -> g.date().equals(day)).toList();
            if (games.isEmpty()) {
                Label none = new Label("No games");
                none.getStyleClass().add("no-games");
                column.getChildren().add(none);
            }
            for (Game g : games) {
                column.getChildren().add(card(g));
            }
            week.getChildren().add(column);
        }
    }

    private HBox dayHeader(LocalDate day, boolean today) {
        Label name = new Label(DAY_NAME.format(day).toUpperCase());
        name.getStyleClass().add("day-name");
        Label number = new Label(String.valueOf(day.getDayOfMonth()));
        number.getStyleClass().add("day-number");
        HBox header = new HBox(8, name, number);
        header.getStyleClass().add("day-header");
        if (today) header.getStyleClass().add("day-today");
        return header;
    }

    private VBox card(Game g) {
        String home = teamNames.getOrDefault(g.homeTeamId(), "?");
        String away = teamNames.getOrDefault(g.awayTeamId(), "?");
        Label time = new Label(TIME.format(g.time()));
        time.getStyleClass().add("game-time");
        Label homeLabel = new Label(home);
        homeLabel.getStyleClass().add("game-home");
        Label awayLabel = new Label("vs " + away);
        awayLabel.getStyleClass().add("muted");
        VBox card = new VBox(2, time, homeLabel, awayLabel);
        card.getStyleClass().add("game-card");

        String spoken = home + " versus " + away + ", " + SPOKEN_DATE.format(g.date())
                + " at " + TIME.format(g.time()) + ", " + g.location();
        if (g.isPlayed()) {
            Label score = new Label("Final  " + g.homeScore() + " – " + g.awayScore());
            score.getStyleClass().add("game-final");
            card.getChildren().add(score);
            Hyperlink edit = new Hyperlink("Edit result");
            edit.getStyleClass().add("tile-link-main");
            edit.setAccessibleText("Edit result of " + home + " versus " + away);
            keepInside(edit, () -> openResult(g));
            card.getChildren().add(edit);
            card.getStyleClass().add("played");
            spoken += ", final score " + g.homeScore() + " to " + g.awayScore();
        } else {
            Button enter = new Button("Enter result");
            enter.getStyleClass().add("btn-card");
            enter.setMaxWidth(Double.MAX_VALUE);
            enter.setAccessibleText("Enter result of " + home + " versus " + away);
            keepInside(enter, () -> openResult(g));
            VBox.setMargin(enter, new Insets(6, 0, 0, 0));
            card.getChildren().add(enter);
        }

        card.setFocusTraversable(true);
        card.setAccessibleRole(AccessibleRole.BUTTON);
        card.setAccessibleText(spoken + ". Press Enter to edit or cancel.");
        Tooltip.install(card, new Tooltip("Click to edit or cancel this game"));
        card.setOnMouseClicked(e -> openForm(g, g.date()));
        card.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER || e.getCode() == KeyCode.SPACE) openForm(g, g.date());
        });
        return card;
    }

    /** M4: opens Enter result for one game, then refreshes the week so the card shows the score. */
    private void openResult(Game g) {
        hideError();
        try {
            String home = teamNames.getOrDefault(g.homeTeamId(), "?");
            String away = teamNames.getOrDefault(g.awayTeamId(), "?");
            if (ResultController.open(week.getScene().getWindow(), league, g, home, away)) {
                showWeekOf(g.date());
            }
        } catch (DataException e) {
            showError(e.getMessage());
        }
    }

    /** A button inside a game card runs its own action without also opening the card's edit form. */
    private static void keepInside(ButtonBase control, Runnable action) {
        control.setOnAction(e -> action.run());
        control.addEventHandler(MouseEvent.MOUSE_CLICKED, MouseEvent::consume);
        control.addEventHandler(KeyEvent.KEY_PRESSED, e -> {
            if (e.getCode() == KeyCode.ENTER) {
                control.fire();
                e.consume();
            } else if (e.getCode() == KeyCode.SPACE) {
                e.consume();
            }
        });
    }

    private String weekLabel() {
        if (scheduledGames.isEmpty()) return "NO GAMES YET";
        LocalDate firstWeek = monday(scheduledGames.get(0).date());
        long number = ChronoUnit.WEEKS.between(firstWeek, weekStart) + 1;
        return number >= 1 ? "WEEK " + number : "BEFORE WEEK 1";
    }

    private static String rangeLabel(LocalDate start, LocalDate end) {
        String to = start.getMonth() == end.getMonth()
                ? String.valueOf(end.getDayOfMonth())
                : MONTH_DAY.format(end);
        return MONTH_DAY.format(start) + " – " + to;
    }

    private Optional<LocalDate> nextGameWeek() {
        LocalDate weekEnd = weekStart.plusDays(6);
        return scheduledGames.stream().map(Game::date)
                .filter(d -> d.isAfter(weekEnd))
                .min(Comparator.naturalOrder());
    }

    private Optional<LocalDate> previousGameWeek() {
        return scheduledGames.stream().map(Game::date)
                .filter(d -> d.isBefore(weekStart))
                .max(Comparator.naturalOrder());
    }

    private static LocalDate monday(LocalDate date) {
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    private void showError(String message) {
        errorLabel.setText(message);
        errorLabel.setVisible(true);
        errorLabel.setManaged(true);
    }

    private void hideError() {
        errorLabel.setVisible(false);
        errorLabel.setManaged(false);
    }
}
