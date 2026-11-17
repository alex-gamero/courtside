package ca.algonquin.courtside.dao;

import ca.algonquin.courtside.model.Game;

import java.sql.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** CRUD for the game table, plus saving results. */
public class GameDao {

    private final Connection conn;

    public GameDao(Connection conn) {
        this.conn = conn;
    }

    public Game create(Game game) {
        validate(game);
        String sql = """
            INSERT INTO game (league_id, home_team_id, away_team_id, date, time, location)
            VALUES (?, ?, ?, ?, ?, ?)""";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            fill(ps, game);
            ps.executeUpdate();
            return game.withId(LeagueDao.generatedId(ps));
        } catch (SQLException e) {
            throw new DataException("Couldn't save the game.", e);
        }
    }

    public Optional<Game> findById(int id) {
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM game WHERE id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DataException("Couldn't load the game.", e);
        }
    }

    public List<Game> findByLeague(int leagueId) {
        return query("SELECT * FROM game WHERE league_id = ? ORDER BY date, time", leagueId, null, null);
    }

    /** Games in one week (or any date range), for the Schedule calendar. */
    public List<Game> findBetween(int leagueId, LocalDate from, LocalDate to) {
        return query("SELECT * FROM game WHERE league_id = ? AND date BETWEEN ? AND ? ORDER BY date, time",
                leagueId, from, to);
    }

    public void update(Game game) {
        validate(game);
        String sql = """
            UPDATE game SET league_id = ?, home_team_id = ?, away_team_id = ?, date = ?, time = ?, location = ?
            WHERE id = ?""";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            fill(ps, game);
            ps.setInt(7, game.id());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DataException("Couldn't update the game.", e);
        }
    }

    /** Saves the final score. Rejects negative scores and games that haven't happened yet. */
    public void saveResult(int gameId, int homeScore, int awayScore, LocalDate today) {
        if (homeScore < 0 || awayScore < 0) {
            throw new DataException("Scores must be whole numbers, 0 or more.");
        }
        Game game = findById(gameId).orElseThrow(() -> new DataException("That game no longer exists."));
        if (game.date().isAfter(today)) {
            throw new DataException("This game hasn't been played yet.");
        }
        try (PreparedStatement ps = conn.prepareStatement("UPDATE game SET home_score = ?, away_score = ? WHERE id = ?")) {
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
        if (g.date() == null) throw new DataException("Date is required.");
        if (g.time() == null) throw new DataException("Time is required.");
        if (LeagueDao.isBlank(g.location())) throw new DataException("Location is required.");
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
        ps.setString(4, g.date().toString());
        ps.setString(5, g.time().toString());
        ps.setString(6, g.location().trim());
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
        int hs = rs.getInt("home_score");
        Integer home = rs.wasNull() ? null : hs;
        int as = rs.getInt("away_score");
        Integer away = rs.wasNull() ? null : as;
        return new Game(rs.getInt("id"), rs.getInt("league_id"), rs.getInt("home_team_id"), rs.getInt("away_team_id"),
                LocalDate.parse(rs.getString("date")), LocalTime.parse(rs.getString("time")),
                rs.getString("location"), home, away);
    }
}
