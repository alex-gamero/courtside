package ca.algonquin.courtside.service;

import ca.algonquin.courtside.dao.GameDao;
import ca.algonquin.courtside.dao.TeamDao;
import ca.algonquin.courtside.model.Game;
import ca.algonquin.courtside.model.Standing;
import ca.algonquin.courtside.model.Team;

import java.util.*;

/**
 * Works out the standings from the played games. Nothing is stored, so the table can't get out of sync.
 * Rules: win = 2 points, loss = 0. Ties on points use wins within the entire tied group, then name and team ID.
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
        for (Team t : teamList) {
            record.put(t.id(), new int[3]);
            form.put(t.id(), new StringBuilder());
        }

        List<Game> played = gameList.stream().filter(Game::isPlayed)
                .sorted(Comparator.comparing(Game::date, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Game::time, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparingInt(Game::id)).toList();
        for (Game g : played) {
            if (g.homeScore().equals(g.awayScore())) continue;   // ties don't count in our sports
            int winner = g.homeScore() > g.awayScore() ? g.homeTeamId() : g.awayTeamId();
            int loser = winner == g.homeTeamId() ? g.awayTeamId() : g.homeTeamId();
            if (!record.containsKey(winner) || !record.containsKey(loser)) continue;
            record.get(winner)[0]++; record.get(winner)[1]++;
            record.get(loser)[0]++;  record.get(loser)[2]++;
            form.get(winner).append('W');
            form.get(loser).append('L');
        }

        List<Standing> rows = new ArrayList<>();
        for (Team t : teamList) {
            int[] r = record.get(t.id());
            String f = form.get(t.id()).toString();
            String lastFive = f.length() > 5 ? f.substring(f.length() - 5) : f;
            rows.add(new Standing(t, r[0], r[1], r[2], r[1] * POINTS_PER_WIN, lastFive));
        }
        // Calculate a fixed tie-break value before sorting. Pairwise head-to-head
        // comparisons can form a cycle (A beats B, B beats C, C beats A).
        Map<Integer, Integer> tiedGroupWins = new HashMap<>();
        for (Game g : played) {
            if (g.homeScore().equals(g.awayScore())) continue;
            int winner = g.homeScore() > g.awayScore() ? g.homeTeamId() : g.awayTeamId();
            int loser = winner == g.homeTeamId() ? g.awayTeamId() : g.homeTeamId();
            if (!record.containsKey(winner) || !record.containsKey(loser)) continue;
            if (record.get(winner)[1] == record.get(loser)[1]) {
                tiedGroupWins.merge(winner, 1, Integer::sum);
            }
        }
        rows.sort(Comparator.comparingInt(Standing::points).reversed()
                .thenComparing(Comparator.comparingInt(
                        (Standing row) -> tiedGroupWins.getOrDefault(row.team().id(), 0)).reversed())
                .thenComparing(row -> row.team().name(), String.CASE_INSENSITIVE_ORDER)
                .thenComparingInt(row -> row.team().id()));
        return rows;
    }
}
