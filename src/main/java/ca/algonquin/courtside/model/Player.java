package ca.algonquin.courtside.model;

/** A player on a team's roster. */
public record Player(int id, int teamId, String name, String studentNumber, String email) {
    public Player withId(int newId) {
        return new Player(newId, teamId, name, studentNumber, email);
    }
}
