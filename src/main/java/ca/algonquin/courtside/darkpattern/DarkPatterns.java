package ca.algonquin.courtside.darkpattern;

import ca.algonquin.courtside.model.Player;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.layout.Pane;

import java.util.List;

/**
 * Lab 10 bonus: a dark pattern built as an independent module.
 *
 * The pattern is pre-checked consent with trick wording, placed in the M2b Team roster dialog
 * right above Save roster (see Lab10_Group1_Dark_Pattern.docx, Figures 1 to 3).
 *
 * It is OFF in the GitHub version. To show it in the Week 14 demo, set ENABLED to true and run the app.
 * The roster dialog only calls this class in two places (RosterController.open and onSave);
 * with ENABLED false both calls return straight away, so the app behaves exactly as without the module.
 *
 * Nothing is saved or sent anywhere. On Save roster the module only prints what a real product
 * would have shared, so the class can see what the organizer agreed to without noticing.
 */
public final class DarkPatterns {

    /** Master switch. Keep false for GitHub and the final deployment; true only for the in-class demo. */
    public static final boolean ENABLED = false;

    /** With ENABLED true: false shows the dark pattern (Figure 1), true shows the ethical fix (Figure 3). */
    public static final boolean ETHICAL_VERSION = false;

    private static final String BOX_KEY = "courtside.partnerConsent";

    private DarkPatterns() {
    }

    /** Adds the partner checkbox to a roster dialog. Does nothing while the module is off. */
    public static void attachToRoster(Parent root) {
        if (!ENABLED) return;
        install(root, ETHICAL_VERSION ? PartnerConsentBox.ethical() : PartnerConsentBox.dark());
    }

    /** Called when Save roster succeeds. Prints what the box led to. Does nothing while the module is off. */
    public static void rosterSaved(Parent root, String teamName, List<Player> players) {
        if (!ENABLED) return;
        Object box = root.getProperties().get(BOX_KEY);
        if (box instanceof PartnerConsentBox consent) {
            System.out.println(consent.outcome(teamName, players));
        }
    }

    /** Puts the box right above the dialog's Save roster / Cancel row, where the eye skips over it. */
    static void install(Parent root, PartnerConsentBox box) {
        if (!(root instanceof Pane pane)) return;
        var stylesheet = DarkPatterns.class.getResource("dark-pattern.css");
        if (stylesheet != null) root.getStylesheets().add(stylesheet.toExternalForm());
        int buttons = indexOfButtons(pane);
        pane.getChildren().add(buttons < 0 ? pane.getChildren().size() : buttons, box.node());
        root.getProperties().put(BOX_KEY, box);
    }

    private static int indexOfButtons(Pane pane) {
        List<Node> children = pane.getChildren();
        for (int i = 0; i < children.size(); i++) {
            if (children.get(i).getStyleClass().contains("dialog-buttons")) return i;
        }
        return -1;
    }
}
