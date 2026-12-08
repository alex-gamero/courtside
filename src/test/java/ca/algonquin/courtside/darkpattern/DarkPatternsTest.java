package ca.algonquin.courtside.darkpattern;

import ca.algonquin.courtside.model.Player;
import javafx.application.Platform;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

public class DarkPatternsTest {

    @BeforeAll
    static void startFx() {
        try {
            Platform.startup(() -> Platform.setImplicitExit(false));
        } catch (IllegalStateException alreadyRunning) {
            Platform.setImplicitExit(false);
        }
    }

    private static void onFx(Runnable work) throws Exception {
        FutureTask<Void> task = new FutureTask<>(work, null);
        Platform.runLater(task);
        task.get(20, TimeUnit.SECONDS);
    }

    /** A stand-in for the roster dialog: some content, then the Cancel / Save roster row. */
    private static VBox roster() {
        HBox buttons = new HBox(new Button("Cancel"), new Button("Save roster"));
        buttons.getStyleClass().add("dialog-buttons");
        return new VBox(new Label("Roster"), new Label("Add player"), buttons);
    }

    private static final List<Player> PLAYERS = List.of(
            new Player(1, 1, "Alex Gamero", "041234567", "game0022@algonquinlive.com"),
            new Player(2, 1, "Maya Chen", "041298311", null));

    @Test
    public void moduleIsOffInTheGitHubVersion() {
        assertFalse(DarkPatterns.ENABLED, "Keep DarkPatterns.ENABLED false outside the Week 14 demo");
    }

    @Test
    public void attachDoesNothingWhileOff() throws Exception {
        onFx(() -> {
            VBox root = roster();
            DarkPatterns.attachToRoster(root);
            if (!DarkPatterns.ENABLED) {
                assertEquals(3, root.getChildren().size());
                assertTrue(root.getStylesheets().isEmpty());
            }
        });
    }

    @Test
    public void darkVersionIsPreTickedWithTrickWording() throws Exception {
        onFx(() -> {
            PartnerConsentBox box = PartnerConsentBox.dark();
            assertTrue(box.isDark());
            assertTrue(box.isChecked(), "Trick 1: already ticked");
            assertTrue(box.checkBox().getText().startsWith("Don't stop"), "Trick 2: double negative");
            assertTrue(box.node().getStyleClass().contains("dp-fineprint"), "Trick 3: tiny grey text");
        });
    }

    @Test
    public void ethicalVersionStartsUnticked() throws Exception {
        onFx(() -> {
            PartnerConsentBox box = PartnerConsentBox.ethical();
            assertFalse(box.isDark());
            assertFalse(box.isChecked());
            assertEquals(PartnerConsentBox.ETHICAL_TEXT, box.checkBox().getText());
        });
    }

    @Test
    public void installPutsTheBoxRightAboveSaveRoster() throws Exception {
        onFx(() -> {
            VBox root = roster();
            PartnerConsentBox box = PartnerConsentBox.dark();
            DarkPatterns.install(root, box);
            assertEquals(4, root.getChildren().size());
            assertSame(box.node(), root.getChildren().get(2), "Trick 4: just before the big button");
            assertTrue(root.getChildren().get(3).getStyleClass().contains("dialog-buttons"));
            assertFalse(root.getStylesheets().isEmpty());
        });
    }

    @Test
    public void outcomeOnlyDescribesWhatWouldHappen() throws Exception {
        onFx(() -> {
            PartnerConsentBox dark = PartnerConsentBox.dark();
            String shared = dark.outcome("Spikers", PLAYERS);
            assertTrue(shared.contains("nothing was saved or sent"));
            assertTrue(shared.contains("2 players"));
            assertTrue(shared.contains("1 with emails"));

            dark.checkBox().setSelected(false);
            assertTrue(dark.outcome("Spikers", PLAYERS).contains("no player data would be shared"));

            PartnerConsentBox ethical = PartnerConsentBox.ethical();
            ethical.checkBox().setSelected(true);
            assertTrue(ethical.outcome("Spikers", PLAYERS).contains("Nothing is shared unless they say yes"));
        });
    }
}
