package ca.algonquin.courtside.dao;

import ca.algonquin.courtside.model.Sport;
import ca.algonquin.courtside.model.Position;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Manages the sports shared by leagues and positions. */
public class SportDao {
    private final Connection conn;

    public SportDao(Connection conn) { this.conn = conn; }

    /** Saves a new sport and its positions together, rolling back all writes on failure. */
    public Sport createWithPositions(String name, List<String> positionNames) {
        if (positionNames == null) throw new DataException("Provide a list of positions.");
        try {
            return SqlTransaction.run(conn, () -> {
                Sport sport = create(new Sport(0, name));
                PositionDao positions = new PositionDao(conn);
                for (String positionName : positionNames) {
                    positions.create(new Position(0, sport.id(), positionName, null));
                }
                return sport;
            });
        } catch (SQLException e) {
            throw translate(e, "Couldn't save the sport and its positions.");
        }
    }

    public Sport create(Sport sport) {
        String name = validName(sport.name());
        try (PreparedStatement ps = conn.prepareStatement("INSERT INTO Sport(name) VALUES (?)", Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, name);
            ps.executeUpdate();
            return new Sport(LeagueDao.generatedId(ps), name);
        } catch (SQLException e) {
            throw translate(e, "Couldn't save the sport.");
        }
    }

    /** Resolves a name case-insensitively, creating it only when necessary. */
    public Sport findOrCreate(String name) {
        String normalized = validName(name);
        try {
            return SqlTransaction.run(conn, () -> {
                try (PreparedStatement ps = conn.prepareStatement("INSERT INTO Sport(name) VALUES (?) ON CONFLICT(name) DO NOTHING")) {
                    ps.setString(1, normalized);
                    ps.executeUpdate();
                }
                return findByName(normalized).orElseThrow(() -> new DataException("That sport no longer exists."));
            });
        } catch (SQLException e) {
            throw translate(e, "Couldn't save the sport.");
        }
    }

    public Optional<Sport> findById(int id) {
        try (PreparedStatement ps = conn.prepareStatement("SELECT id, name FROM Sport WHERE id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DataException("Couldn't load the sport.", e);
        }
    }

    public Optional<Sport> findByName(String name) {
        try (PreparedStatement ps = conn.prepareStatement("SELECT id, name FROM Sport WHERE name = ?")) {
            ps.setString(1, validName(name));
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        } catch (SQLException e) {
            throw new DataException("Couldn't load the sport.", e);
        }
    }

    public List<Sport> findAll() {
        List<Sport> sports = new ArrayList<>();
        try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery("SELECT id, name FROM Sport ORDER BY name, id")) {
            while (rs.next()) sports.add(map(rs));
            return sports;
        } catch (SQLException e) {
            throw new DataException("Couldn't load the sports.", e);
        }
    }

    public Sport update(Sport sport) {
        String name = validName(sport.name());
        try (PreparedStatement ps = conn.prepareStatement("UPDATE Sport SET name = ? WHERE id = ?")) {
            ps.setString(1, name);
            ps.setInt(2, sport.id());
            if (ps.executeUpdate() == 0) throw new DataException("That sport no longer exists.");
            return new Sport(sport.id(), name);
        } catch (SQLException e) {
            throw translate(e, "Couldn't update the sport.");
        }
    }

    /** Deletes an unused sport and its positions. Leagues prevent deletion. */
    public void delete(int id) {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM Sport WHERE id = ?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw translate(e, "Couldn't remove the sport.");
        }
    }

    private String validName(String name) {
        if (LeagueDao.isBlank(name)) throw new DataException("Sport name is required.");
        return name.trim();
    }

    private Sport map(ResultSet rs) throws SQLException {
        return new Sport(rs.getInt("id"), rs.getString("name"));
    }

    private DataException translate(SQLException e, String fallback) {
        String message = e.getMessage() == null ? "" : e.getMessage();
        if (message.contains("UNIQUE")) return new DataException("A sport with this name already exists.", e);
        if (message.contains("FOREIGN KEY")) return new DataException("This sport is still used by a league or assigned positions.", e);
        return new DataException(fallback, e);
    }
}
