package ca.algonquin.courtside.ui;

import ca.algonquin.courtside.model.League;
import ca.algonquin.courtside.model.Standing;
import ca.algonquin.courtside.service.StandingsService;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.util.List;

/** M5 Standings. Each visit reads the latest saved results for the selected league. */
public class StandingsController {

    @FXML private HBox topBar;
    @FXML private HBox podium;
    @FXML private TableView<RankedTeam> table;
    @FXML private TableColumn<RankedTeam, String> rankColumn;
    @FXML private TableColumn<RankedTeam, String> teamColumn;
    @FXML private TableColumn<RankedTeam, String> playedColumn;
    @FXML private TableColumn<RankedTeam, String> winColumn;
    @FXML private TableColumn<RankedTeam, String> lossColumn;
    @FXML private TableColumn<RankedTeam, String> pointsColumn;
    @FXML private TableColumn<RankedTeam, String> formColumn;
    @FXML private Label rules;

    private League league;
    private record RankedTeam(int rank, Standing standing) {}

    @FXML
    private void initialize() {
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        rankColumn.setCellValueFactory(row -> value(String.format("%02d", row.getValue().rank())));
        teamColumn.setCellValueFactory(row -> value(row.getValue().standing().team().name()));
        playedColumn.setCellValueFactory(row -> value(row.getValue().standing().played()));
        winColumn.setCellValueFactory(row -> value(row.getValue().standing().wins()));
        lossColumn.setCellValueFactory(row -> value(row.getValue().standing().losses()));
        pointsColumn.setCellValueFactory(row -> value(row.getValue().standing().points()));
        formColumn.setCellValueFactory(row -> value(row.getValue().standing().lastFive()));
        formColumn.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(String form, boolean empty) {
                super.updateItem(form, empty);
                setText(null);
                setGraphic(null);
                setAccessibleText(null);
                if (empty || form == null) return;
                if (form.isEmpty()) {
                    setText("—");
                    setAccessibleText("No games played");
                    return;
                }
                HBox markers = new HBox(4);
                markers.setAlignment(Pos.CENTER_LEFT);
                for (char result : form.toCharArray()) {
                    Label marker = new Label(String.valueOf(result));
                    marker.getStyleClass().addAll("standings-marker", result == 'W' ? "win" : "loss");
                    markers.getChildren().add(marker);
                }
                setGraphic(markers);
                setAccessibleText("Recent results, oldest first: "
                        + String.join(", ", form.chars().mapToObj(result -> result == 'W' ? "win" : "loss").toList()));
            }
        });
        rules.setText("Win = " + StandingsService.POINTS_PER_WIN
                + " pts  ·  Loss = 0  ·  Ties use head-to-head wins, then team name.");
    }

    void load(League selectedLeague) {
        league = selectedLeague;
        Label word = new Label("Courtside");
        word.getStyleClass().add("logo-word");
        Label crumb = new Label("/   " + league.name());
        crumb.getStyleClass().add("band-meta");
        crumb.setWrapText(true);
        HBox brand = new HBox(12, new Logo(28, "#F4F1EA", "#0F4D32"), word, crumb);
        brand.setAlignment(Pos.CENTER_LEFT);
        topBar.getChildren().addFirst(brand);

        // Working out the table reads every game in the league, so it runs on the background thread.
        ProgressIndicator spinner = new ProgressIndicator();
        spinner.setMaxSize(40, 40);
        spinner.setAccessibleText("Loading standings");
        table.setPlaceholder(spinner);
        StandingsService service = new StandingsService(Navigator.teams, Navigator.games);
        Background.load(() -> service.forLeague(league.id()), this::show, error -> {
            Label message = new Label(error.getMessage());
            message.setWrapText(true);
            message.getStyleClass().add("error");
            table.setPlaceholder(message);
        });
    }

    private void show(List<Standing> rows) {
        table.setPlaceholder(new Label("No results yet. Enter a game result to see standings."));
        if (rows.stream().noneMatch(row -> row.played() > 0)) return;
        for (int i = 0; i < rows.size(); i++) {
            table.getItems().add(new RankedTeam(i + 1, rows.get(i)));
        }
        if (rows.size() >= 2) podium.getChildren().add(podiumPlace(2, rows.get(1), 74));
        podium.getChildren().add(podiumPlace(1, rows.get(0), 112));
        if (rows.size() >= 3) podium.getChildren().add(podiumPlace(3, rows.get(2), 54));
    }

    private VBox podiumPlace(int rank, Standing standing, double height) {
        Label name = new Label(standing.team().name());
        name.getStyleClass().add("podium-team");
        name.setWrapText(true);
        name.setAlignment(Pos.CENTER);
        Label record = new Label(standing.points() + " pts  ·  " + standing.wins() + "–" + standing.losses());
        record.getStyleClass().add("band-meta");
        record.setAccessibleText(standing.points() + " points, " + standing.wins() + " wins, "
                + standing.losses() + " losses");
        Label step = new Label(String.valueOf(rank));
        step.getStyleClass().add(rank == 1 ? "podium-first" : "podium-step");
        step.setAccessibleText("Rank " + rank);
        step.setMinHeight(height);
        step.setMaxWidth(Double.MAX_VALUE);
        VBox place = new VBox(5, name, record, step);
        place.setAlignment(Pos.BOTTOM_CENTER);
        place.setPrefWidth(124);
        return place;
    }

    private static ReadOnlyStringWrapper value(Object value) {
        return new ReadOnlyStringWrapper(String.valueOf(value));
    }

    @FXML private void onSetup() { Navigator.showSetup(league); }

    @FXML private void onSchedule() { Navigator.showSchedule(league); }
}
