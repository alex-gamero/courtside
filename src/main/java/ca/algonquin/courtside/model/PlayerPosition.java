package ca.algonquin.courtside.model;

/** One many-to-many assignment. The pair of IDs is the database primary key. */
public record PlayerPosition(int playerId, int positionId) {}
