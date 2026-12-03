package ca.algonquin.courtside.ui;

import ca.algonquin.courtside.dao.GameDao;
import ca.algonquin.courtside.dao.SportDao;
import ca.algonquin.courtside.dao.PositionDao;
import ca.algonquin.courtside.dao.LeagueDao;
import ca.algonquin.courtside.dao.PlayerDao;
import ca.algonquin.courtside.dao.TeamDao;
import ca.algonquin.courtside.model.League;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;
import java.sql.Connection;
import java.util.function.Consumer;

/**
 * Switches between screens and hands every controller the same DAOs.
 * Each screen is one FXML file plus its controller in this package.
 */
public final class Navigator {

    private static Stage stage;
    static LeagueDao leagues;
    static TeamDao teams;
    static PlayerDao players;
    static GameDao games;
    static SportDao sports;
    static PositionDao positions;

    private Navigator() {
    }

    public static void init(Stage s, Connection conn) {
        stage = s;
        leagues = new LeagueDao(conn);
        teams = new TeamDao(conn);
        players = new PlayerDao(conn);
        games = new GameDao(conn);
        sports = new SportDao(conn);
        positions = new PositionDao(conn);
    }

    /** Stops the background database thread. Called once when the app closes. */
    public static void shutdown() {
        Background.shutdown();
    }

    public static void showHome() {
        show("home.fxml", (HomeController c) -> c.load());
    }

    /** Opens League setup. Pass null to create a new league. */
    public static void showSetup(League league) {
        show("setup.fxml", (SetupController c) -> c.load(league));
    }

    /** Opens the Schedule calendar for a saved league, on the current week. */
    public static void showSchedule(League league) {
        show("schedule.fxml", (ScheduleController c) -> c.load(league));
    }

    public static void showStandings(League league) {
        show("standings.fxml", (StandingsController c) -> c.load(league));
    }

    private static <T> void show(String fxml, Consumer<T> setup) {
        try {
            FXMLLoader loader = new FXMLLoader(Navigator.class.getResource(fxml));
            Parent root = loader.load();
            setup.accept(loader.getController());
            if (stage.getScene() == null) {
                Scene scene = new Scene(root, 1280, 800);
                scene.getStylesheets().add(Navigator.class.getResource("courtside.css").toExternalForm());
                stage.setScene(scene);
            } else {
                stage.getScene().setRoot(root);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Couldn't open " + fxml, e);
        }
    }
}
