package ca.algonquin.courtside.ui;

import ca.algonquin.courtside.model.Game;
import ca.algonquin.courtside.model.League;
import javafx.fxml.FXML;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.List;

/** M1 Home: lists every league and opens one or starts a new one. */
public class HomeController {

    @FXML private HBox logoRow;
    @FXML private Label countLabel;
    @FXML private TextField searchField;
    @FXML private VBox leagueList;

    private List<League> all = List.of();

    @FXML
    private void initialize() {
        Label word = new Label("Courtside");
        word.getStyleClass().add("logo-word");
        logoRow.getChildren().addAll(new Logo(30, "#F4F1EA", "#0F4D32"), word);
        logoRow.setAlignment(Pos.CENTER_LEFT);
        searchField.textProperty().addListener((obs, old, text) -> render());
    }

    void load() {
        all = Navigator.leagues.findAll();
        render();
    }

    @FXML
    private void onNewLeague() {
        Navigator.showSetup(null);
    }

    private void render() {
        String q = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase();
        List<League> shown = all.stream().filter(l -> l.name().toLowerCase().contains(q)).toList();
        long active = all.stream().filter(this::isActive).count();
        countLabel.setText(all.size() + (all.size() == 1 ? " league" : " leagues") + "  ·  " + active + " active");

        leagueList.getChildren().clear();
        if (all.isEmpty()) {
            Label empty = new Label("No leagues yet. Start one with the button on the left.");
            empty.getStyleClass().add("muted");
            leagueList.getChildren().add(empty);
        }
        for (int i = 0; i < shown.size(); i++) {
            leagueList.getChildren().add(row(i + 1, shown.get(i)));
        }
    }

    private HBox row(int number, League league) {
        boolean active = isActive(league);
        int teamCount = Navigator.teams.findByLeague(league.id()).size();
        List<Game> games = Navigator.games.findByLeague(league.id());
        long played = games.stream().filter(Game::isPlayed).count();

        Label num = new Label(String.format("%02d", number));
        num.getStyleClass().addAll("row-number", active ? "active" : "finished");
        num.setMinWidth(70);

        Label name = new Label(league.name());
        name.getStyleClass().add("row-title");
        Label meta = new Label(league.sportName() + "  ·  " + league.season() + "  ·  " + teamCount + " teams");
        meta.getStyleClass().add("muted");
        VBox text = new VBox(4, name, meta);
        HBox.setHgrow(text, Priority.ALWAYS);

        Label progress = new Label(played + " / " + games.size() + " games");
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
        return row;
    }

    /** A league is active until every scheduled game has a result. */
    private boolean isActive(League league) {
        List<Game> games = Navigator.games.findByLeague(league.id());
        return games.isEmpty() || games.stream().anyMatch(g -> !g.isPlayed());
    }
}
