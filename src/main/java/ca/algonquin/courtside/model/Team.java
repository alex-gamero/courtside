package ca.algonquin.courtside.model;

/** A team inside one league. */
public record Team(int id, int leagueId, String name) {
    public Team withId(int newId) {
        return new Team(newId, leagueId, name);
    }
}
