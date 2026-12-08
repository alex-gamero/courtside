package ca.algonquin.courtside.model;

/** A player's place in the team's leadership group. Stored by name in TeamCaptain.role. */
public enum CaptainRole {
    CAPTAIN("Captain", "C"),
    ALTERNATE("Alternate captain", "A");

    private final String label;
    private final String badge;

    CaptainRole(String label, String badge) {
        this.label = label;
        this.badge = badge;
    }

    /** Full name for screens and screen readers, e.g. "Alternate captain". */
    public String label() { return label; }

    /** The letter worn on the jersey: C or A. */
    public String badge() { return badge; }
}
