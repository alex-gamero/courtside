package ca.algonquin.courtside.ui;

import ca.algonquin.courtside.model.League;
import ca.algonquin.courtside.service.LeagueSummary;
import javafx.concurrent.Task;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Hyperlink;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;

import java.util.List;
import java.util.Optional;

/** M1 Home: lists every league and opens one or starts a new one. */
public class HomeController {

    @FXML private StackPane panel;
    @FXML private Pane courtLines;
    @FXML private HBox logoRow;
    @FXML private Hyperlink scheduleLink;
    @FXML private Hyperlink standingsLink;
    @FXML private Label countLabel;
    @FXML private TextField searchField;
    @FXML private VBox leagueList;
    @FXML private ProgressIndicator loading;

    private List<LeagueSummary> all = List.of();

    @FXML
    private void initialize() {
        Label word = new Label("Courtside");
        word.getStyleClass().add("logo-word");
        logoRow.getChildren().addAll(new Logo(30, "#F4F1EA", "#0F4D32"), word);
        logoRow.setAlignment(Pos.CENTER_LEFT);
        drawCourtLines();
        searchField.textProperty().addListener((obs, old, text) -> render());
    }

    /** The half-court circles and centre line from the Figma, cut off at the panel's edge. */
    private void drawCourtLines() {
        Color line = Color.web("#F4F1EA", 0.16);
        Circle outer = new Circle(440, 680, 210, Color.TRANSPARENT);
        Circle inner = new Circle(440, 680, 80, Color.TRANSPARENT);
        for (Circle c : new Circle[]{outer, inner}) {
            c.setStroke(line);
            c.setStrokeWidth(1.5);
        }
        Line centre = new Line(439, 0, 439, 2000);
        centre.setStroke(line);
        centre.setStrokeWidth(2);
        courtLines.getChildren().addAll(outer, inner, centre);

        // Keep the circles inside the green panel, and move them down if the window is taller than the design.
        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(panel.widthProperty());
        clip.heightProperty().bind(panel.heightProperty());
        panel.setClip(clip);
        panel.heightProperty().addListener((obs, old, h) -> {
            double y = Math.max(680, h.doubleValue() - 120);
            outer.setCenterY(y);
            inner.setCenterY(y);
        });
    }

    /** Reads the leagues on a background thread, so a big list never freezes the window. */
    void load() {
        leagueList.getChildren().clear();
        countLabel.setText("Loading leagues...");
        Task<List<LeagueSummary>> task = Background.load(
                () -> LeagueSummary.forAll(Navigator.leagues, Navigator.teams, Navigator.games),
                rows -> {
                    all = rows;
                    render();
                },
                error -> {
                    countLabel.setText("");
                    Label message = new Label("Couldn't load your leagues: " + error.getMessage());
                    message.getStyleClass().add("error");
                    message.setWrapText(true);
                    leagueList.getChildren().setAll(message);
                });
        loading.visibleProperty().bind(task.runningProperty());
    }

    @FXML
    private void onNewLeague() {
        Navigator.showSetup(null);
    }

    @FXML
    private void onSchedule() {
        firstActive().ifPresent(Navigator::showSchedule);
    }

    @FXML
    private void onStandings() {
        firstActive().ifPresent(Navigator::showStandings);
    }

    /** Home has no league picked, so the nav links open the first active league (or the first league). */
    private Optional<League> firstActive() {
        return all.stream().filter(LeagueSummary::active).findFirst()
                .or(() -> all.stream().findFirst())
                .map(LeagueSummary::league);
    }

    private void render() {
        String q = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase();
        List<LeagueSummary> shown = all.stream()
                .filter(s -> s.league().name().toLowerCase().contains(q)).toList();
        long active = all.stream().filter(LeagueSummary::active).count();
        countLabel.setText(all.size() + (all.size() == 1 ? " league" : " leagues") + "  ·  " + active + " active");

        Optional<League> target = firstActive();
        scheduleLink.setDisable(target.isEmpty());
        standingsLink.setDisable(target.isEmpty());
        target.ifPresent(l -> {
            scheduleLink.setAccessibleText("Schedule for " + l.name());
            standingsLink.setAccessibleText("Standings for " + l.name());
        });

        leagueList.getChildren().clear();
        if (all.isEmpty()) {
            leagueList.getChildren().add(emptyState(
                    "No leagues yet", "Start one with the button on the left. It takes a minute."));
        } else if (shown.isEmpty()) {
            leagueList.getChildren().add(emptyState("Nothing matches \"" + q + "\"", "Try another name."));
        }
        for (int i = 0; i < shown.size(); i++) {
            leagueList.getChildren().add(row(i + 1, shown.get(i)));
        }
    }

    private VBox emptyState(String title, String detail) {
        Label big = new Label(title);
        big.getStyleClass().add("empty-title");
        Label small = new Label(detail);
        small.getStyleClass().add("muted");
        VBox box = new VBox(6, big, small);
        box.getStyleClass().add("empty-state");
        return box;
    }

    private HBox row(int number, LeagueSummary summary) {
        League league = summary.league();
        boolean active = summary.active();

        Label num = new Label(String.format("%02d", number));
        num.getStyleClass().addAll("row-number", active ? "active" : "finished");
        num.setMinWidth(98);

        Label name = new Label(league.name());
        name.getStyleClass().add("row-title");
        Label meta = new Label(league.sportName() + "  ·  " + league.season() + "  ·  " + summary.teams()
                + (summary.teams() == 1 ? " team" : " teams"));
        meta.getStyleClass().add("muted");
        VBox text = new VBox(2, name, meta);
        text.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(text, Priority.ALWAYS);

        Label progress = new Label(summary.playedGames() + " / " + summary.totalGames() + " games");
        progress.getStyleClass().add("row-meta");
        Label status = new Label(active ? "Active" : "Final");
        status.getStyleClass().addAll("pill", active ? "pill-lime" : "pill-grey");

        Button open = new Button("→");
        open.getStyleClass().add("btn-circle");
        open.setAccessibleText("Open " + league.name());
        open.setTooltip(new Tooltip("Open " + league.name()));
        open.setOnAction(e -> Navigator.showSetup(league));

        HBox row = new HBox(28, num, text, progress, status, open);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("league-row");
        row.setOnMouseClicked(e -> Navigator.showSetup(league));
        return row;
    }
}
