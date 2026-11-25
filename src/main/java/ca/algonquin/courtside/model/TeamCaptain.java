package ca.algonquin.courtside.model;

import java.time.LocalDateTime;

/** One captain per team. The player must belong to teamId (enforced by the database).
 * appointedAt is SQLite's UTC timestamp, or null until the database assigns it.
 */
public record TeamCaptain(int teamId, int playerId, LocalDateTime appointedAt) {}
