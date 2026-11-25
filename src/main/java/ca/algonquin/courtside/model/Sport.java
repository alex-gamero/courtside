package ca.algonquin.courtside.model;

/** A sport shared by leagues and positions. An ID of 0 denotes an unsaved sport. */
public record Sport(int id, String name) {
    public Sport withId(int newId) { return new Sport(newId, name); }
}
