package ca.algonquin.courtside.dao;

import ca.algonquin.courtside.model.CaptainRole;
import ca.algonquin.courtside.model.Player;
import ca.algonquin.courtside.model.PlayerPosition;
import ca.algonquin.courtside.model.Position;

import java.sql.*;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/** CRUD for the player table. A student can only be on one team per league. */
public class PlayerDao {

    private final Connection conn;

    public PlayerDao(Connection conn) {
        this.conn = conn;
    }

    public Player create(Player player) {
        validate(player);
        String other = teamInLeagueFor(player.teamId(), player.studentNumber(), false);
        if (other != null) {
            throw new DataException("This student is already on " + other + ". A player can only be on one team per league.");
        }
        String sql = "INSERT INTO player (team_id, name, student_number, email, jersey_number) VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, player.teamId());
            ps.setString(2, player.name().trim());
            ps.setString(3, player.studentNumber().trim());
            ps.setString(4, player.email());
            ps.setObject(5, player.jerseyNumber(), Types.INTEGER);
            ps.executeUpdate();
            return player.withId(LeagueDao.generatedId(ps));
        } catch (SQLException e) {
            if (String.valueOf(e.getMessage()).toLowerCase(java.util.Locale.ROOT)
                    .contains("unique constraint failed: player.team_id, player.jersey_number")) {
                throw new DataException("Jersey #" + player.jerseyNumber() + " is already taken on this team.", e);
            }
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
                            rs.getString("student_number"), rs.getString("email"),
                            (Integer) rs.getObject("jersey_number")));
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

    /** Checks other teams while the current team's roster is still a draft. */
    public String findOtherTeamForStudent(int teamId, String studentNumber) {
        return teamInLeagueFor(teamId, studentNumber, true);
    }

    /** Applies the draft as one transaction, preserving IDs and relationships of unchanged players. */
    public void saveRoster(int teamId, Collection<Integer> removedIds, Collection<Player> addedPlayers) {
        saveRoster(teamId, removedIds, addedPlayers, Map.of());
    }

    /** Saves new players and their selected positions in the same roster transaction. */
    public void saveRoster(int teamId, Collection<Integer> removedIds, Collection<Player> addedPlayers,
                           Map<Player, List<Integer>> positionIds) {
        saveRoster(teamId, removedIds, addedPlayers, List.of(), positionIds);
    }

    /** Applies edits in place so player IDs and captain appointments survive roster changes. */
    public void saveRoster(int teamId, Collection<Integer> removedIds, Collection<Player> addedPlayers,
                           Collection<Player> updatedPlayers, Map<Player, List<Integer>> positionIds) {
        saveRoster(teamId, removedIds, addedPlayers, updatedPlayers, positionIds, null);
    }

    /**
     * Same as above, and also replaces the team's captains in the same transaction.
     * roles lists every player who should hold a role (new players included, keyed by their draft record);
     * anyone left out loses theirs. Pass null to leave captain appointments unchanged.
     */
    public void saveRoster(int teamId, Collection<Integer> removedIds, Collection<Player> addedPlayers,
                           Collection<Player> updatedPlayers, Map<Player, List<Integer>> positionIds,
                           Map<Player, CaptainRole> roles) {
        try {
            SqlTransaction.run(conn, () -> {
                List<Player> remaining = new ArrayList<>(findByTeam(teamId));
                var updatedIds = new LinkedHashSet<Integer>();
                for (Player player : updatedPlayers) {
                    if (player.teamId() != teamId || !updatedIds.add(player.id()) || removedIds.contains(player.id())
                            || remaining.stream().noneMatch(existing -> existing.id() == player.id())) {
                        throw new DataException("That player no longer belongs to this roster.");
                    }
                }
                remaining.removeIf(player -> removedIds.contains(player.id()) || updatedIds.contains(player.id()));
                remaining.addAll(updatedPlayers);
                remaining.addAll(addedPlayers);
                var students = new LinkedHashSet<String>();
                var jerseys = new LinkedHashSet<Integer>();
                for (Player player : remaining) {
                    validate(player);
                    if (player.teamId() != teamId) throw new DataException("Choose a player for this team.");
                    if (!students.add(player.studentNumber().trim())) {
                        throw new DataException("This student is already on this team.");
                    }
                    if (player.jerseyNumber() != null && !jerseys.add(player.jerseyNumber())) {
                        throw new DataException("Jersey #" + player.jerseyNumber() + " is already taken on this team.");
                    }
                }
                for (Player player : updatedPlayers) {
                    String other = findOtherTeamForStudent(teamId, player.studentNumber());
                    if (other != null) throw new DataException("This student is already on " + other + ".");
                }
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM player WHERE id = ? AND team_id = ?")) {
                    for (int id : removedIds) {
                        ps.setInt(1, id);
                        ps.setInt(2, teamId);
                        ps.executeUpdate();
                    }
                }
                // Release edited jersey numbers first, allowing reassignment within the draft.
                try (PreparedStatement ps = conn.prepareStatement("UPDATE Player SET jersey_number = NULL WHERE id = ? AND team_id = ?")) {
                    for (Player player : updatedPlayers) {
                        ps.setInt(1, player.id());
                        ps.setInt(2, teamId);
                        ps.executeUpdate();
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE Player SET name = ?, student_number = ?, email = ?, jersey_number = ? WHERE id = ? AND team_id = ?")) {
                    for (Player player : updatedPlayers) {
                        ps.setString(1, player.name().trim());
                        ps.setString(2, player.studentNumber().trim());
                        ps.setString(3, player.email());
                        ps.setObject(4, player.jerseyNumber(), Types.INTEGER);
                        ps.setInt(5, player.id());
                        ps.setInt(6, teamId);
                        if (ps.executeUpdate() != 1) throw new DataException("That player no longer belongs to this roster.");
                        setPositions(player.id(), positionIds.getOrDefault(player, List.of()));
                    }
                }
                Map<Player, Integer> createdIds = new HashMap<>();
                for (Player player : addedPlayers) {
                    if (player.teamId() != teamId) throw new DataException("Choose a player for this team.");
                    Player created = create(player);
                    createdIds.put(player, created.id());
                    setPositions(created.id(), positionIds.getOrDefault(player, List.of()));
                }
                if (roles != null) {
                    Map<Integer, CaptainRole> byId = new LinkedHashMap<>();
                    roles.forEach((player, role) -> {
                        int id = player.id() != 0 ? player.id() : createdIds.getOrDefault(player, 0);
                        if (id == 0 || removedIds.contains(id)) {
                            throw new DataException(player.name() + " must be on this roster to be a captain.");
                        }
                        byId.put(id, role);
                    });
                    new TeamDao(conn).setLeadership(teamId, byId);
                }
                return null;
            });
        } catch (SQLException e) {
            throw new DataException("Couldn't save the roster.", e);
        }
    }

    /** Assigns a sport-compatible position. Repeating an existing assignment is harmless. */
    public PlayerPosition assignPosition(int playerId, int positionId) {
        try (PreparedStatement ps = conn.prepareStatement("""
                INSERT INTO PlayerPosition(player_id, position_id) VALUES (?, ?)
                ON CONFLICT(player_id, position_id) DO NOTHING
                """)) {
            ps.setInt(1, playerId);
            ps.setInt(2, positionId);
            ps.executeUpdate();
            return new PlayerPosition(playerId, positionId);
        } catch (SQLException e) {
            throw positionError(e);
        }
    }

    public void removePosition(int playerId, int positionId) {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM PlayerPosition WHERE player_id = ? AND position_id = ?")) {
            ps.setInt(1, playerId);
            ps.setInt(2, positionId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DataException("Couldn't remove the player's position.", e);
        }
    }

    /** Returns the full position records assigned to this player, ordered by name. */
    public List<Position> findPositions(int playerId) {
        List<Position> positions = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("""
                SELECT p.* FROM Position p JOIN PlayerPosition pp ON pp.position_id = p.id
                WHERE pp.player_id = ? ORDER BY p.name, p.id
                """)) {
            ps.setInt(1, playerId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) positions.add(PositionDao.map(rs));
            }
            return positions;
        } catch (SQLException e) {
            throw new DataException("Couldn't load the player's positions.", e);
        }
    }

    /** Replaces all assignments atomically. An empty collection clears them; duplicates are ignored. */
    public void setPositions(int playerId, Collection<Integer> positionIds) {
        if (positionIds == null || positionIds.stream().anyMatch(id -> id == null)) {
            throw new DataException("Choose valid positions for the player.");
        }
        var uniqueIds = new LinkedHashSet<>(positionIds);
        try {
            SqlTransaction.run(conn, () -> {
                try (PreparedStatement ps = conn.prepareStatement("SELECT id FROM Player WHERE id = ?")) {
                    ps.setInt(1, playerId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) throw new DataException("That player no longer exists.");
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM PlayerPosition WHERE player_id = ?")) {
                    ps.setInt(1, playerId);
                    ps.executeUpdate();
                }
                for (int positionId : uniqueIds) assignPosition(playerId, positionId);
                return null;
            });
        } catch (SQLException e) {
            throw positionError(e);
        }
    }

    private DataException positionError(SQLException e) {
        String message = e.getMessage() == null ? "" : e.getMessage();
        if (message.contains("Position does not belong")) {
            return new DataException("Choose a position for the sport played by this player's league.", e);
        }
        if (message.contains("FOREIGN KEY")) {
            return new DataException("The player or position no longer exists.", e);
        }
        return new DataException("Couldn't save the player's positions.", e);
    }

    private void validate(Player p) {
        if (p.jerseyNumber() != null && p.jerseyNumber() < 0) {
            throw new DataException("Jersey number must be 0 or more.");
        }
        if (LeagueDao.isBlank(p.name())) throw new DataException("Player name is required.");
        if (p.studentNumber() == null || !p.studentNumber().trim().matches("\\d{9}")) {
            throw new DataException("Student number must be 9 digits.");
        }
    }

    private String teamInLeagueFor(int teamId, String studentNumber, boolean otherTeamsOnly) {
        String sql = """
            SELECT t2.name FROM player pl
            JOIN team t2 ON t2.id = pl.team_id
            JOIN team t1 ON t1.league_id = t2.league_id
            WHERE t1.id = ? AND pl.student_number = ? AND (? = 0 OR t2.id <> t1.id)
            LIMIT 1""";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, teamId);
            ps.setString(2, studentNumber.trim());
            ps.setBoolean(3, otherTeamsOnly);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : null;
            }
        } catch (SQLException e) {
            throw new DataException("Couldn't check the roster.", e);
        }
    }
}
