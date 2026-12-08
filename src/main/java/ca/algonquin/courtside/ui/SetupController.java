package ca.algonquin.courtside.ui;

import ca.algonquin.courtside.dao.DataException;
import ca.algonquin.courtside.model.League;
import ca.algonquin.courtside.model.Team;
import ca.algonquin.courtside.model.Sport;
import javafx.application.Platform;
import javafx.util.StringConverter;
import javafx.fxml.FXML;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Rectangle;

import java.util.List;
import java.util.Optional;

/** M2 League setup: create or edit a league and manage its teams. */
public class SetupController {

    @FXML private HBox topBar;
    @FXML private Button scheduleTab;
    @FXML private Button standingsTab;
    @FXML private Label leagueTitle;
    @FXML private Label leagueMeta;
    @FXML private TextField nameField;
    @FXML private ComboBox<Sport> sportBox;
    @FXML private ComboBox<String> seasonBox;
    @FXML private TextField locationField;
    @FXML private Label errorLabel;
    @FXML private Hyperlink deleteLink;
    @FXML private Label teamCount;
    @FXML private TextField newTeamField;
    @FXML private FlowPane teamTiles;
    @FXML private StackPane band;
    @FXML private HBox addTeamBox;
    @FXML private Label nameLabel;
    @FXML private Label sportLabel;
    @FXML private Label seasonLabel;
    @FXML private Label locationLabel;

    /** null while the league is new and not saved yet. */
    private League league;
    private static final Sport NEW_SPORT = new Sport(0, "New sport...");

    @FXML
    private void initialize() {
        Label word = new Label("Courtside");
        word.getStyleClass().add("logo-word");
        Label slash = new Label("/");
        slash.getStyleClass().add("band-meta");
        HBox brand = new HBox(12, new Logo(28, "#F4F1EA", "#15201A"), word, slash, leagueCrumb);
        brand.setAlignment(Pos.CENTER_LEFT);
        topBar.getChildren().add(0, brand);
        sportBox.setConverter(new StringConverter<>() {
            @Override public String toString(Sport sport) { return sport == null ? "" : sport.name(); }
            @Override public Sport fromString(String name) { throw new UnsupportedOperationException(); }
        });
        sportBox.valueProperty().addListener((observable, previous, selected) -> {
            if (selected == NEW_SPORT) {
                Platform.runLater(() -> {
                    sportBox.hide();
                    sportBox.setValue(previous);
                    Sport created = SportController.open(sportBox.getScene().getWindow());
                    if (created != null) refreshSports(created);
                });
            }
        });
        seasonBox.getItems().addAll("Fall 2026", "Winter 2027", "Summer 2027");

        // Screen readers read the label when a field gets focus.
        nameLabel.setLabelFor(nameField);
        sportLabel.setLabelFor(sportBox);
        seasonLabel.setLabelFor(seasonBox);
        locationLabel.setLabelFor(locationField);

        // The court drawing sits partly below the band; cut it off at the band's edge.
        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(band.widthProperty());
        clip.heightProperty().bind(band.heightProperty());
        band.setClip(clip);
    }

    private final Label leagueCrumb = new Label();

    void load(League l) {
        league = l;
        refreshSports(l == null ? null : l.sport());
        if (l == null) {
            leagueCrumb.setText("New league");
            leagueTitle.setText("New league");
            leagueMeta.setText("Fill in the details, save, then add teams.");
            deleteLink.setDisable(true);
            addTeamBox.setDisable(true);
            scheduleTab.setDisable(true);
            standingsTab.setDisable(true);
            nameField.requestFocus();
        } else {
            nameField.setText(l.name());
            seasonBox.setValue(l.season());
            locationField.setText(l.location());
            refreshHeader();
        }
        refreshTeams();
    }

    @FXML
    private void onSave() {
        hideError();
        Sport sport = sportBox.getValue();
        if (sport == null || sport == NEW_SPORT) {
            showError("Choose a sport or create a new one.");
            sportBox.requestFocus();
            return;
        }
        League edited = new League(league == null ? 0 : league.id(), nameField.getText(),
                sport, text(seasonBox), locationField.getText());
        try {
            if (league == null) {
                league = Navigator.leagues.create(edited);
                deleteLink.setDisable(false);
                addTeamBox.setDisable(false);
                scheduleTab.setDisable(false);
                standingsTab.setDisable(false);
                newTeamField.requestFocus();
            } else {
                league = Navigator.leagues.update(edited);
            }
            refreshHeader();
        } catch (DataException e) {
            showError(e.getMessage());
        }
    }

    @FXML
    private void onAddTeam() {
        if (league == null) {
            showError("Save the league first, then add teams.");
            return;
        }
        hideError();
        try {
            Navigator.teams.create(new Team(0, league.id(), newTeamField.getText()));
            newTeamField.clear();
            refreshTeams();
        } catch (DataException e) {
            showError(e.getMessage());
        }
    }

    @FXML
    private void onDelete() {
        if (league == null) return;
        hideError();
        try {
            int teamTotal = Navigator.teams.findByLeague(league.id()).size();
            int gameTotal = Navigator.games.findByLeague(league.id()).size();
            if (confirm("Delete " + league.name() + "?",
                    "This also deletes its " + teamTotal + " teams and " + gameTotal + " games. This can't be undone.")) {
                Navigator.leagues.delete(league.id());
                Navigator.showHome();
            }
        } catch (DataException e) {
            showError(e.getMessage());
        }
    }

    @FXML
    private void onSchedule() {
        if (league != null) Navigator.showSchedule(league);
    }

    @FXML
    private void onStandings() {
        if (league != null) Navigator.showStandings(league);
    }

    @FXML
    private void onBack() {
        Navigator.showHome();
    }

    private void refreshHeader() {
        int teams = Navigator.teams.findByLeague(league.id()).size();
        leagueCrumb.setText(league.name());
        leagueTitle.setText(league.name());
        leagueMeta.setText(league.sportName() + "  ·  " + league.season() + "  ·  " + teams + " teams");
    }

    private void refreshSports(Sport selected) {
        try {
            sportBox.getItems().setAll(Navigator.sports.findAll());
            sportBox.getItems().add(NEW_SPORT);
            sportBox.setValue(selected);
        } catch (DataException e) {
            showError(e.getMessage());
        }
    }

    private void refreshTeams() {
        teamTiles.getChildren().clear();
        List<Team> teams = league == null ? List.of() : Navigator.teams.findByLeague(league.id());
        teamCount.setText(String.valueOf(teams.size()));
        for (int i = 0; i < teams.size(); i++) {
            teamTiles.getChildren().add(tile(i + 1, teams.get(i)));
        }
        if (teams.isEmpty()) {
            Label empty = new Label(league == null
                    ? "Save the league first, then add its teams here."
                    : "No teams yet. Type a name above and press Add team.");
            empty.getStyleClass().add("muted");
            teamTiles.getChildren().add(empty);
        }
        if (league != null) refreshHeader();
    }

    private VBox tile(int number, Team team) {
        Label num = new Label(String.format("%02d", number));
        num.getStyleClass().add("tile-number");
        Label name = new Label(team.name());
        name.getStyleClass().add("tile-name");
        Label players = new Label(playerCount(team));
        players.getStyleClass().add("muted");

        Button roster = new Button("Players");
        roster.getStyleClass().add("btn-ink");
        roster.setAccessibleText("Players on " + team.name());
        roster.setOnAction(e -> openRoster(team, players));
        Button rename = new Button("Rename");
        rename.setAccessibleText("Rename " + team.name());
        rename.setOnAction(e -> rename(team));
        Button remove = new Button("Remove");
        remove.setAccessibleText("Remove " + team.name());
        remove.setOnAction(e -> remove(team));
        for (Button button : new Button[]{rename, remove}) button.getStyleClass().add("btn-outline");
        for (Button button : new Button[]{roster, rename, remove}) {
            button.getStyleClass().add("team-action");
            button.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        }
        HBox links = new HBox(8, roster, rename, remove);
        VBox.setMargin(links, new Insets(10, 0, 0, 0));

        VBox tile = new VBox(2, num, name, players, links);
        tile.getStyleClass().add("team-tile");
        // Keep actions readable; FlowPane wraps whole cards as the viewport narrows.
        tile.setMinWidth(280);
        tile.setPrefWidth(280);
        tile.setMaxWidth(280);
        return tile;
    }

    private String playerCount(Team team) {
        int count = Navigator.players.findByTeam(team.id()).size();
        return count + (count == 1 ? " player" : " players");
    }

    private void openRoster(Team team, Label countLabel) {
        hideError();
        try {
            if (RosterController.open(teamTiles.getScene().getWindow(), league, team)) {
                countLabel.setText(playerCount(team));
            }
        } catch (DataException e) {
            showError(e.getMessage());
        }
    }

    private void rename(Team team) {
        TextInputDialog dialog = new TextInputDialog(team.name());
        dialog.setTitle("Rename team");
        dialog.setHeaderText(null);
        dialog.setContentText("New name:");
        Optional<String> result = dialog.showAndWait();
        result.ifPresent(newName -> {
            try {
                Navigator.teams.rename(new Team(team.id(), team.leagueId(), newName));
                hideError();
                refreshTeams();
            } catch (DataException e) {
                showError(e.getMessage());
            }
        });
    }

    private void remove(Team team) {
        hideError();
        try {
            int games = Navigator.teams.countGames(team.id());
            String detail = games == 0 ? "This can't be undone."
                    : team.name() + " has " + games + " games. Removing the team also removes these games.";
            if (confirm("Remove " + team.name() + "?", detail)) {
                Navigator.teams.delete(team.id());
                refreshTeams();
            }
        } catch (DataException e) {
            showError(e.getMessage());
        }
    }

    private boolean confirm(String title, String detail) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, detail, ButtonType.YES, ButtonType.CANCEL);
        alert.setTitle(title);
        alert.setHeaderText(title);
        return alert.showAndWait().filter(b -> b == ButtonType.YES).isPresent();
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

    private static String text(ComboBox<String> box) {
        String typed = box.getEditor().getText();
        return typed != null && !typed.isBlank() ? typed : box.getValue();
    }
}
