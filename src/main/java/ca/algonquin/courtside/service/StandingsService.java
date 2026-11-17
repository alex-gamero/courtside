package ca.algonquin.courtside.service;

import ca.algonquin.courtside.dao.GameDao;
import ca.algonquin.courtside.dao.TeamDao;
import ca.algonquin.courtside.model.Game;
import ca.algonquin.courtside.model.Standing;
import ca.algonquin.courtside.model.Team;

import java.util.*;

/**
 * Works out the standings from the played games. Nothing is stored, so the table can't get out of sync.
 * Rules: win = 2 points, loss = 0. Ties on points are broken by head-to-head wins, then by name.
 */
public class StandingsService {

    public static final int POINTS_PER_WIN = 2;

    private final TeamDao teams;
    private final GameDao games;

    public StandingsService(TeamDao teams, GameDao games) {
        this.teams = teams;
        this.games = games;
    }

    public List<Standing> forLeague(int leagueId) {
        return calculate(teams.findByLeague(leagueId), games.findByLeague(leagueId));
    }

    /** Pure calculation, kept separate so it's easy to unit test. */
    public static List<Standing> calculate(List<Team> teamList, List<Game> gameList) {
        Map<Integer, int[]> record = new HashMap<>();        // teamId -> {played, wins, losses}
        Map<Integer, StringBuilder> form = new HashMap<>();   // teamId -> W/L in date order
        Map<String, Integer> headToHead = new HashMap<>();    // "winner:loser" -> wins
        for (Team t : teamList) {
            record.put(t.id(), new int[3]);
            form.put(t.id(), new StringBuilder());
        }

        List<Game> played = gameList.stream().filter(Game::isPlayed)
                .sorted(Comparator.comparing(Game::date).thenComparing(Game::time)).toList();
        for (Game g : played) {
            if (g.homeScore().equals(g.awayScore())) continue;   // ties don't count in our sports
            int winner = g.homeScore() > g.awayScore() ? g.homeTeamId() : g.awayTeamId();
            int loser = winner == g.homeTeamId() ? g.awayTeamId() : g.homeTeamId();
            if (!record.containsKey(winner) || !record.containsKey(loser)) continue;
            record.get(winner)[0]++; record.get(winner)[1]++;
            record.get(loser)[0]++;  record.get(loser)[2]++;
            form.get(winner).append('W');
            form.get(loser).append('L');
            headToHead.merge(winner + ":" + loser, 1, Integer::sum);
        }

        List<Standing> rows = new ArrayList<>();
        for (Team t : teamList) {
            int[] r = record.get(t.id());
            String f = form.get(t.id()).toString();
            String lastFive = f.length() > 5 ? f.substring(f.length() - 5) : f;
            rows.add(new Standing(t, r[0], r[1], r[2], r[1] * POINTS_PER_WIN, lastFive));
        }
        rows.sort((a, b) -> {
            if (a.points() != b.points()) return Integer.compare(b.points(), a.points());
            int aBeatB = headToHead.getOrDefault(a.team().id() + ":" + b.team().id(), 0);
            int bBeatA = headToHead.getOrDefault(b.team().id() + ":" + a.team().id(), 0);
            if (aBeatB != bBeatA) return Integer.compare(bBeatA, aBeatB);
            return a.team().name().compareToIgnoreCase(b.team().name());
        });
        return rows;
    }
}
