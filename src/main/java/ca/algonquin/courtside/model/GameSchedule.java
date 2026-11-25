package ca.algonquin.courtside.model;

import java.time.LocalDateTime;
import java.util.Objects;

/** The current schedule of a game. scheduledAt is local venue time, without a zone. */
public record GameSchedule(int gameId, LocalDateTime scheduledAt, String location) {
    public GameSchedule { Objects.requireNonNull(scheduledAt, "scheduledAt"); }
    public GameSchedule withGameId(int newId) { return new GameSchedule(newId, scheduledAt, location); }
}
