package ca.algonquin.courtside.model;

import java.time.LocalDateTime;

/** A complete final score. recordedAt is SQLite's UTC timestamp, or null before saving. */
public record GameResult(int gameId, int homeScore, int awayScore, LocalDateTime recordedAt) {
    public GameResult {
        if (homeScore < 0 || awayScore < 0) throw new IllegalArgumentException("Scores cannot be negative.");
    }
    public GameResult withGameId(int newId) { return new GameResult(newId, homeScore, awayScore, recordedAt); }
}
