package ca.algonquin.courtside.model;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * A scheduled game. The scores are null until a result is entered.
 */
public record Game(int id, int leagueId, int homeTeamId, int awayTeamId,
                   LocalDate date, LocalTime time, String location,
                   Integer homeScore, Integer awayScore) {

    public boolean isPlayed() {
        return homeScore != null && awayScore != null;
    }

    public Game withId(int newId) {
        return new Game(newId, leagueId, homeTeamId, awayTeamId, date, time, location, homeScore, awayScore);
    }

    public Game withScore(int home, int away) {
        return new Game(id, leagueId, homeTeamId, awayTeamId, date, time, location, home, away);
    }
}
