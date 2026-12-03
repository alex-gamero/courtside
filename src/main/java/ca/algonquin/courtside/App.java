package ca.algonquin.courtside;

import ca.algonquin.courtside.db.Database;
import ca.algonquin.courtside.ui.Navigator;
import javafx.application.Application;
import javafx.scene.image.Image;
import javafx.scene.text.Font;
import javafx.stage.Stage;

/** Starts Courtside: opens the database, loads the brand fonts and shows Home. */
public class App extends Application {

    private Database database;

    @Override
    public void start(Stage stage) throws Exception {
        for (String f : new String[]{"BigShouldersDisplay-Black", "Archivo-Regular", "Archivo-SemiBold", "Archivo-Bold"}) {
            Font.loadFont(App.class.getResourceAsStream("ui/fonts/" + f + ".ttf"), 12);
        }
        database = new Database(Database.defaultUrl());
        Navigator.init(stage, database.connection());
        stage.setTitle("Courtside");
        for (String size : new String[]{"32", "256"}) {
            stage.getIcons().add(new Image(App.class.getResourceAsStream("ui/icons/icon-" + size + ".png")));
        }
        stage.setMinWidth(1100);
        stage.setMinHeight(720);
        Navigator.showHome();
        stage.show();
    }

    @Override
    public void stop() {
        Navigator.shutdown();
        if (database != null) database.close();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
