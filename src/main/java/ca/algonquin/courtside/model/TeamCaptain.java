package ca.algonquin.courtside.model;

import java.time.LocalDateTime;

/** One leadership appointment. A team has at most one CAPTAIN and any number of ALTERNATEs;
 * the player must belong to teamId (both enforced by the database).
 * appointedAt is SQLite's UTC timestamp, or null until the database assigns it.
 */
public record TeamCaptain(int teamId, int playerId, CaptainRole role, LocalDateTime appointedAt) {}
