package ca.algonquin.courtside.model;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

/** A matchup with its optional one-to-one schedule and result. Null means no related row. */
public record Game(int id, int leagueId, int homeTeamId, int awayTeamId,
                   GameSchedule schedule, GameResult result) {
    public Game {
        if (schedule != null && schedule.gameId() != id)
            throw new IllegalArgumentException("Schedule belongs to a different game.");
        if (result != null && result.gameId() != id)
            throw new IllegalArgumentException("Result belongs to a different game.");
    }

    /** An unscheduled, unplayed matchup. */
    public Game(int id, int leagueId, int homeTeamId, int awayTeamId) {
        this(id, leagueId, homeTeamId, awayTeamId, null, null);
    }

    /** Convenience for existing forms and standings fixtures. */
    public Game(int id, int leagueId, int homeTeamId, int awayTeamId,
                LocalDate date, LocalTime time, String location, Integer homeScore, Integer awayScore) {
        this(id, leagueId, homeTeamId, awayTeamId,
                scheduleOf(id, date, time, location), resultOf(id, homeScore, awayScore));
    }

    private static GameSchedule scheduleOf(int id, LocalDate date, LocalTime time, String location) {
        if (date == null && time == null && location == null) return null;
        if (date == null || time == null) throw new IllegalArgumentException("A schedule needs both date and time.");
        return new GameSchedule(id, LocalDateTime.of(date, time), location);
    }

    private static GameResult resultOf(int id, Integer home, Integer away) {
        if (home == null && away == null) return null;
        if (home == null || away == null) throw new IllegalArgumentException("A result needs both scores.");
        return new GameResult(id, home, away, null);
    }

    public boolean isScheduled() { return schedule != null; }
    public boolean isPlayed() { return result != null; }
    public LocalDate date() { return schedule == null ? null : schedule.scheduledAt().toLocalDate(); }
    public LocalTime time() { return schedule == null ? null : schedule.scheduledAt().toLocalTime(); }
    public String location() { return schedule == null ? null : schedule.location(); }
    public Integer homeScore() { return result == null ? null : result.homeScore(); }
    public Integer awayScore() { return result == null ? null : result.awayScore(); }

    public Game withId(int newId) {
        return new Game(newId, leagueId, homeTeamId, awayTeamId,
                schedule == null ? null : schedule.withGameId(newId),
                result == null ? null : result.withGameId(newId));
    }

    public Game withSchedule(GameSchedule newSchedule) {
        return new Game(id, leagueId, homeTeamId, awayTeamId, newSchedule, result);
    }

    public Game withScore(int home, int away) {
        return new Game(id, leagueId, homeTeamId, awayTeamId, schedule, new GameResult(id, home, away, null));
    }
}
