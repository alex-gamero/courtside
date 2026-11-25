package ca.algonquin.courtside.dao;

import ca.algonquin.courtside.model.Game;
import ca.algonquin.courtside.model.GameSchedule;
import ca.algonquin.courtside.model.GameResult;

import java.sql.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Maps matchups, schedules and results into the game model used by the UI. */
public class GameDao {

    private static final String SELECT = """
            SELECT g.*, s.scheduled_at, s.location, r.home_score, r.away_score, r.recorded_at
            FROM Game g
            LEFT JOIN GameSchedule s ON s.game_id = g.id
            LEFT JOIN GameResult r ON r.game_id = g.id
            """;
    private final Connection conn;

    public GameDao(Connection conn) {
        this.conn = conn;
    }

    public Game create(Game game) {
        validate(game);
        if (game.result() != null) throw new DataException("Create the game first, then save its result.");
        String sql = """
            INSERT INTO game (league_id, home_team_id, away_team_id)
            VALUES (?, ?, ?)""";
        try {
            return SqlTransaction.run(conn, () -> {
                Game saved;
                try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                    fill(ps, game);
                    ps.executeUpdate();
                    saved = game.withId(LeagueDao.generatedId(ps));
                }
                saveSchedule(saved);
                return findById(saved.id()).orElseThrow(() -> new SQLException("Saved game was not found."));
            });
        } catch (SQLException e) {
            throw new DataException("Couldn't save the game.", e);
        }
    }

    public Optional<Game> findById(int id) {
        try (PreparedStatement ps = conn.prepareStatement(SELECT + " WHERE g.id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DataException("Couldn't load the game.", e);
        }
    }

    public List<Game> findByLeague(int leagueId) {
        return query(SELECT + " WHERE g.league_id = ? ORDER BY s.scheduled_at", leagueId, null, null);
    }

    /** Games in one week (or any date range), for the Schedule calendar. */
    public List<Game> findBetween(int leagueId, LocalDate from, LocalDate to) {
        return query(SELECT + " WHERE g.league_id = ? AND date(s.scheduled_at) BETWEEN ? AND ? ORDER BY s.scheduled_at",
                leagueId, from, to);
    }

    /** Updates the matchup and schedule; results are saved separately through saveResult. */
    public void update(Game game) {
        validate(game);
        String sql = """
            UPDATE game SET league_id = ?, home_team_id = ?, away_team_id = ?
            WHERE id = ?""";
        try {
            SqlTransaction.run(conn, () -> {
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    fill(ps, game);
                    ps.setInt(4, game.id());
                    if (ps.executeUpdate() == 0) throw new DataException("That game no longer exists.");
                }
                saveSchedule(game);
                return null;
            });
        } catch (SQLException e) {
            throw new DataException("Couldn't update the game.", e);
        }
    }

    /** Saves the final score. Rejects draws, negative scores and games that haven't happened yet. */
    public void saveResult(int gameId, int homeScore, int awayScore, LocalDate today) {
        if (homeScore < 0 || awayScore < 0) {
            throw new DataException("Scores must be whole numbers, 0 or more.");
        }
        if (homeScore == awayScore) {
            throw new DataException("Final scores must have a winner. Draws are not supported.");
        }
        Game game = findById(gameId).orElseThrow(() -> new DataException("That game no longer exists."));
        if (game.date() == null) throw new DataException("Schedule the game before entering a result.");
        if (game.date().isAfter(today)) {
            throw new DataException("This game hasn't been played yet.");
        }
        try (PreparedStatement ps = conn.prepareStatement("""
                INSERT INTO GameResult(home_score, away_score, game_id) VALUES (?, ?, ?)
                ON CONFLICT(game_id) DO UPDATE SET home_score = excluded.home_score,
                    away_score = excluded.away_score, recorded_at = CURRENT_TIMESTAMP
                """)) {
            ps.setInt(1, homeScore);
            ps.setInt(2, awayScore);
            ps.setInt(3, gameId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DataException("Couldn't save the result.", e);
        }
    }

    public void delete(int id) {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM game WHERE id = ?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DataException("Couldn't cancel the game.", e);
        }
    }

    private void validate(Game g) {
        if (g.homeTeamId() == g.awayTeamId()) throw new DataException("A team can't play itself. Pick two different teams.");
        if (g.schedule() != null && LeagueDao.isBlank(g.location())) throw new DataException("Location is required.");
        String sql = "SELECT COUNT(*) FROM team WHERE id IN (?, ?) AND league_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, g.homeTeamId());
            ps.setInt(2, g.awayTeamId());
            ps.setInt(3, g.leagueId());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next() || rs.getInt(1) != 2) {
                    throw new DataException("Both teams have to be in this league.");
                }
            }
        } catch (SQLException e) {
            throw new DataException("Couldn't check the teams.", e);
        }
    }

    private void fill(PreparedStatement ps, Game g) throws SQLException {
        ps.setInt(1, g.leagueId());
        ps.setInt(2, g.homeTeamId());
        ps.setInt(3, g.awayTeamId());
    }

    private void saveSchedule(Game game) throws SQLException {
        if (game.schedule() == null) {
            try (PreparedStatement ps = conn.prepareStatement("DELETE FROM GameSchedule WHERE game_id = ?")) {
                ps.setInt(1, game.id());
                ps.executeUpdate();
            }
            return;
        }
        try (PreparedStatement ps = conn.prepareStatement("""
                INSERT INTO GameSchedule(game_id, scheduled_at, location) VALUES (?, ?, ?)
                ON CONFLICT(game_id) DO UPDATE SET scheduled_at = excluded.scheduled_at,
                    location = excluded.location
                """)) {
            ps.setInt(1, game.id());
            ps.setString(2, game.schedule().scheduledAt().toString());
            ps.setString(3, game.location().trim());
            ps.executeUpdate();
        }
    }

    private List<Game> query(String sql, int leagueId, LocalDate from, LocalDate to) {
        List<Game> games = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, leagueId);
            if (from != null) {
                ps.setString(2, from.toString());
                ps.setString(3, to.toString());
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    games.add(map(rs));
                }
            }
            return games;
        } catch (SQLException e) {
            throw new DataException("Couldn't load the games.", e);
        }
    }

    private Game map(ResultSet rs) throws SQLException {
        int id = rs.getInt("id");
        String scheduledAt = rs.getString("scheduled_at");
        GameSchedule schedule = scheduledAt == null ? null : new GameSchedule(id,
                LocalDateTime.parse(scheduledAt.replace(' ', 'T')), rs.getString("location"));
        String recordedAt = rs.getString("recorded_at");
        GameResult result = recordedAt == null ? null : new GameResult(id,
                rs.getInt("home_score"), rs.getInt("away_score"),
                LocalDateTime.parse(recordedAt.replace(' ', 'T')));
        return new Game(id, rs.getInt("league_id"), rs.getInt("home_team_id"), rs.getInt("away_team_id"),
                schedule, result);
    }
}
