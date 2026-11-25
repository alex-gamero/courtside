package ca.algonquin.courtside.model;

/** A league and its sport. IDs are 0 until saved; location is an optional usual venue. */
public record League(int id, String name, Sport sport, String season, String location) {
    /** Convenience for forms where the user enters a sport name. The DAO resolves its ID. */
    public League(int id, String name, String sportName, String season, String location) {
        this(id, name, new Sport(0, sportName), season, location);
    }

    public int sportId() { return sport == null ? 0 : sport.id(); }
    public String sportName() { return sport == null ? null : sport.name(); }

    public League withId(int newId) {
        return new League(newId, name, sport, season, location);
    }
}
