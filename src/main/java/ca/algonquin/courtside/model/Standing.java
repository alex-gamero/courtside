package ca.algonquin.courtside.model;

/** One row of the standings table. Worked out from the games, never stored. */
public record Standing(Team team, int played, int wins, int losses, int points, String lastFive) {
}
