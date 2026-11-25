package ca.algonquin.courtside.model;

/** A position belonging to one Sport; abbreviation may be null. */
public record Position(int id, int sportId, String name, String abbreviation) {
    public Position withId(int newId) { return new Position(newId, sportId, name, abbreviation); }
}
