package ca.algonquin.courtside.service;

import ca.algonquin.courtside.dao.GameDao;
import ca.algonquin.courtside.dao.LeagueDao;
import ca.algonquin.courtside.dao.TeamDao;
import ca.algonquin.courtside.model.Game;
import ca.algonquin.courtside.model.League;

import java.util.List;

/**
 * One row on the Home screen: a league plus its team count and game progress.
 * Building these takes two queries per league, so Home runs {@link #forAll} on a background thread.
 */
public record LeagueSummary(League league, int teams, int playedGames, int totalGames) {

    /** A league is active until every one of its games has a result. A league with no games yet is active. */
    public boolean active() {
        return totalGames == 0 || playedGames < totalGames;
    }

    public static List<LeagueSummary> forAll(LeagueDao leagues, TeamDao teams, GameDao games) {
        return leagues.findAll().stream().map(league -> {
            List<Game> list = games.findByLeague(league.id());
            int played = (int) list.stream().filter(Game::isPlayed).count();
            return new LeagueSummary(league, teams.findByLeague(league.id()).size(), played, list.size());
        }).toList();
    }
}
