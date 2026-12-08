package ca.algonquin.courtside.darkpattern;

import ca.algonquin.courtside.model.Player;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;

import java.util.List;

/**
 * The partner-offers checkbox, in two versions.
 *
 * dark():    already ticked, double negative wording, 11px low-contrast text (about 2.2:1),
 *            and it lets the organizer agree for players who never see this screen.
 * ethical(): unticked, plain wording at normal size, and it only asks the players themselves.
 */
public final class PartnerConsentBox {

    static final String DARK_TEXT = "Don't stop Courtside partners from contacting my players about offers.";
    static final String ETHICAL_TEXT = "Ask my players if they want offers from Courtside partners";
    static final String ETHICAL_HELP = "Off by default. Each player gets an email and decides for themselves. "
            + "Nothing is shared unless they say yes.";

    private final boolean dark;
    private final CheckBox check;
    private final VBox node;

    private PartnerConsentBox(boolean dark, CheckBox check, VBox node) {
        this.dark = dark;
        this.check = check;
        this.node = node;
    }

    /** Trick 1 to 4 from the Lab 10 table: pre-ticked, double negative, tiny grey text, right above Save. */
    public static PartnerConsentBox dark() {
        CheckBox check = new CheckBox(DARK_TEXT);
        check.setSelected(true);
        check.setFocusTraversable(false);
        VBox node = new VBox(check);
        node.getStyleClass().add("dp-fineprint");
        return new PartnerConsentBox(true, check, node);
    }

    /** The fix from Figure 3: off by default, clear wording, readable size, and players decide. */
    public static PartnerConsentBox ethical() {
        CheckBox check = new CheckBox(ETHICAL_TEXT);
        check.setSelected(false);
        Label help = new Label(ETHICAL_HELP);
        help.setWrapText(true);
        help.getStyleClass().add("dp-help");
        check.setAccessibleHelp(ETHICAL_HELP);
        VBox node = new VBox(4, check, help);
        node.getStyleClass().add("dp-ethical");
        return new PartnerConsentBox(false, check, node);
    }

    public Node node() {
        return node;
    }

    public boolean isDark() {
        return dark;
    }

    public boolean isChecked() {
        return check.isSelected();
    }

    CheckBox checkBox() {
        return check;
    }

    /** What a real product would do after Save roster. The demo only prints it. */
    String outcome(String teamName, List<Player> players) {
        String prefix = "[Lab 10 dark pattern demo, nothing was saved or sent] ";
        if (!check.isSelected()) {
            return prefix + teamName + ": box not ticked, no player data would be shared.";
        }
        if (!dark) {
            return prefix + teamName + ": " + players.size()
                    + " players would each get an email asking if they want partner offers. Nothing is shared unless they say yes.";
        }
        long withEmail = players.stream().filter(p -> p.email() != null && !p.email().isBlank()).count();
        return prefix + teamName + ": the organizer \"agreed\". A real app would now share " + players.size()
                + " players' names and student numbers (" + withEmail + " with emails) with partners."
                + " None of these players saw the box.";
    }
}
