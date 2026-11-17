package ca.algonquin.courtside.dao;

import ca.algonquin.courtside.model.League;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** CRUD for the league table. */
public class LeagueDao {

    private final Connection conn;

    public LeagueDao(Connection conn) {
        this.conn = conn;
    }

    public League create(League league) {
        validate(league);
        String sql = "INSERT INTO league (name, sport, season, location) VALUES (?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            fill(ps, league);
            ps.executeUpdate();
            return league.withId(generatedId(ps));
        } catch (SQLException e) {
            throw translate(e, league);
        }
    }

    public Optional<League> findById(int id) {
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM league WHERE id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DataException("Couldn't load the league.", e);
        }
    }

    public List<League> findAll() {
        List<League> leagues = new ArrayList<>();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery("SELECT * FROM league ORDER BY id")) {
            while (rs.next()) {
                leagues.add(map(rs));
            }
            return leagues;
        } catch (SQLException e) {
            throw new DataException("Couldn't load the leagues.", e);
        }
    }

    public void update(League league) {
        validate(league);
        String sql = "UPDATE league SET name = ?, sport = ?, season = ?, location = ? WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            fill(ps, league);
            ps.setInt(5, league.id());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw translate(e, league);
        }
    }

    /** Deletes the league. Its teams, players and games go with it (ON DELETE CASCADE). */
    public void delete(int id) {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM league WHERE id = ?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DataException("Couldn't delete the league.", e);
        }
    }

    private void validate(League l) {
        if (isBlank(l.name())) throw new DataException("League name is required.");
        if (isBlank(l.sport())) throw new DataException("Sport is required.");
        if (isBlank(l.season())) throw new DataException("Season is required.");
    }

    private void fill(PreparedStatement ps, League l) throws SQLException {
        ps.setString(1, l.name().trim());
        ps.setString(2, l.sport().trim());
        ps.setString(3, l.season().trim());
        ps.setString(4, l.location());
    }

    private DataException translate(SQLException e, League l) {
        if (e.getMessage() != null && e.getMessage().contains("UNIQUE")) {
            return new DataException("A league with this name already exists for " + l.season() + ".", e);
        }
        return new DataException("Couldn't save the league.", e);
    }

    private League map(ResultSet rs) throws SQLException {
        return new League(rs.getInt("id"), rs.getString("name"), rs.getString("sport"),
                rs.getString("season"), rs.getString("location"));
    }

    static int generatedId(Statement st) throws SQLException {
        try (ResultSet keys = st.getGeneratedKeys()) {
            keys.next();
            return keys.getInt(1);
        }
    }

    static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
