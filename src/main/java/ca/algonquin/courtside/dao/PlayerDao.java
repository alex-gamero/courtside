package ca.algonquin.courtside.dao;

import ca.algonquin.courtside.model.Player;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

/** CRUD for the player table. A student can only be on one team per league. */
public class PlayerDao {

    private final Connection conn;

    public PlayerDao(Connection conn) {
        this.conn = conn;
    }

    public Player create(Player player) {
        validate(player);
        String other = teamInLeagueFor(player);
        if (other != null) {
            throw new DataException("This student is already on " + other + ". A player can only be on one team per league.");
        }
        String sql = "INSERT INTO player (team_id, name, student_number, email) VALUES (?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, player.teamId());
            ps.setString(2, player.name().trim());
            ps.setString(3, player.studentNumber().trim());
            ps.setString(4, player.email());
            ps.executeUpdate();
            return player.withId(LeagueDao.generatedId(ps));
        } catch (SQLException e) {
            throw new DataException("Couldn't add the player.", e);
        }
    }

    public List<Player> findByTeam(int teamId) {
        List<Player> players = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM player WHERE team_id = ? ORDER BY name")) {
            ps.setInt(1, teamId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    players.add(new Player(rs.getInt("id"), rs.getInt("team_id"), rs.getString("name"),
                            rs.getString("student_number"), rs.getString("email")));
                }
            }
            return players;
        } catch (SQLException e) {
            throw new DataException("Couldn't load the roster.", e);
        }
    }

    public void delete(int id) {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM player WHERE id = ?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DataException("Couldn't remove the player.", e);
        }
    }

    private void validate(Player p) {
        if (LeagueDao.isBlank(p.name())) throw new DataException("Player name is required.");
        if (p.studentNumber() == null || !p.studentNumber().trim().matches("\\d{9}")) {
            throw new DataException("Student number must be 9 digits.");
        }
    }

    /** Returns the name of another team in the same league this student is already on, or null. */
    private String teamInLeagueFor(Player p) {
        String sql = """
            SELECT t2.name FROM player pl
            JOIN team t2 ON t2.id = pl.team_id
            JOIN team t1 ON t1.league_id = t2.league_id
            WHERE t1.id = ? AND pl.student_number = ?
            LIMIT 1""";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, p.teamId());
            ps.setString(2, p.studentNumber().trim());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : null;
            }
        } catch (SQLException e) {
            throw new DataException("Couldn't check the roster.", e);
        }
    }
}
