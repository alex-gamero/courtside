package ca.algonquin.courtside.dao;

import ca.algonquin.courtside.model.Position;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Positions belong to a sport; assigned positions cannot be deleted. */
public class PositionDao {
    private final Connection conn;

    public PositionDao(Connection conn) { this.conn = conn; }

    public Position create(Position position) {
        Position normalized = normalize(position);
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO Position(sport_id, name, abbreviation) VALUES (?, ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
            fill(ps, normalized);
            ps.executeUpdate();
            return normalized.withId(LeagueDao.generatedId(ps));
        } catch (SQLException e) {
            throw translate(e, "Couldn't save the position.", "Choose an existing sport for this position.");
        }
    }

    public Optional<Position> findById(int id) {
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM Position WHERE id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DataException("Couldn't load the position.", e);
        }
    }

    public List<Position> findBySport(int sportId) {
        List<Position> positions = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM Position WHERE sport_id = ? ORDER BY name, id")) {
            ps.setInt(1, sportId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) positions.add(map(rs));
            }
            return positions;
        } catch (SQLException e) {
            throw new DataException("Couldn't load the positions.", e);
        }
    }

    public Position update(Position position) {
        Position normalized = normalize(position);
        try (PreparedStatement ps = conn.prepareStatement("UPDATE Position SET sport_id = ?, name = ?, abbreviation = ? WHERE id = ?")) {
            fill(ps, normalized);
            ps.setInt(4, position.id());
            if (ps.executeUpdate() == 0) throw new DataException("That position no longer exists.");
            return normalized;
        } catch (SQLException e) {
            throw translate(e, "Couldn't update the position.", "Choose an existing sport for this position.");
        }
    }

    public void delete(int id) {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM Position WHERE id = ?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw translate(e, "Couldn't remove the position.", "Remove this position from its players before deleting it.");
        }
    }

    private Position normalize(Position position) {
        if (LeagueDao.isBlank(position.name())) throw new DataException("Position name is required.");
        String abbreviation = LeagueDao.isBlank(position.abbreviation()) ? null : position.abbreviation().trim();
        return new Position(position.id(), position.sportId(), position.name().trim(), abbreviation);
    }

    private void fill(PreparedStatement ps, Position position) throws SQLException {
        ps.setInt(1, position.sportId());
        ps.setString(2, position.name());
        ps.setString(3, position.abbreviation());
    }

    static Position map(ResultSet rs) throws SQLException {
        return new Position(rs.getInt("id"), rs.getInt("sport_id"), rs.getString("name"), rs.getString("abbreviation"));
    }

    private DataException translate(SQLException e, String fallback, String referenceMessage) {
        String message = e.getMessage() == null ? "" : e.getMessage();
        if (message.contains("UNIQUE")) return new DataException("That position name or abbreviation already exists in this sport.", e);
        if (message.contains("Position sport conflicts")) return new DataException("This position is assigned to players in another sport. Remove those assignments before changing its sport.", e);
        if (message.contains("FOREIGN KEY")) return new DataException(referenceMessage, e);
        return new DataException(fallback, e);
    }
}
