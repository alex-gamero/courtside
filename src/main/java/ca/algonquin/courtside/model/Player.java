package ca.algonquin.courtside.model;

/** A player belongs to one team. Null jerseyNumber means no number has been assigned.
 * Positions and captain appointments are represented by PlayerPosition and TeamCaptain.
 */
public record Player(int id, int teamId, String name, String studentNumber, String email,
                     Integer jerseyNumber) {
    public Player(int id, int teamId, String name, String studentNumber, String email) {
        this(id, teamId, name, studentNumber, email, null);
    }

    public Player withId(int newId) {
        return new Player(newId, teamId, name, studentNumber, email, jerseyNumber);
    }
}
