package ca.algonquin.courtside.model;

/** A league, for example "Fall Volleyball League". id is 0 until it's saved. */
public record League(int id, String name, String sport, String season, String location) {
    public League withId(int newId) {
        return new League(newId, name, sport, season, location);
    }
}
