package ca.algonquin.courtside.dao;

import ca.algonquin.courtside.model.CaptainRole;
import ca.algonquin.courtside.model.Team;
import ca.algonquin.courtside.model.TeamCaptain;

import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** CRUD for the team table. Team names are unique inside a league. */
public class TeamDao {

    private final Connection conn;

    public TeamDao(Connection conn) {
        this.conn = conn;
    }

    public Team create(Team team) {
        validate(team);
        String sql = "INSERT INTO team (league_id, name) VALUES (?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, team.leagueId());
            ps.setString(2, team.name().trim());
            ps.executeUpdate();
            return team.withId(LeagueDao.generatedId(ps));
        } catch (SQLException e) {
            throw translate(e, team);
        }
    }

    public List<Team> findByLeague(int leagueId) {
        List<Team> teams = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM team WHERE league_id = ? ORDER BY id")) {
            ps.setInt(1, leagueId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    teams.add(new Team(rs.getInt("id"), rs.getInt("league_id"), rs.getString("name")));
                }
            }
            return teams;
        } catch (SQLException e) {
            throw new DataException("Couldn't load the teams.", e);
        }
    }

    public void rename(Team team) {
        validate(team);
        try (PreparedStatement ps = conn.prepareStatement("UPDATE team SET name = ? WHERE id = ?")) {
            ps.setString(1, team.name().trim());
            ps.setInt(2, team.id());
            ps.executeUpdate();
        } catch (SQLException e) {
            throw translate(e, team);
        }
    }

    /** Deletes the team. Its players and games go with it (ON DELETE CASCADE). */
    public void delete(int id) {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM team WHERE id = ?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DataException("Couldn't remove the team.", e);
        }
    }

    /** How many games a team is in. Used for the "this also removes N games" warning. */
    public int countGames(int teamId) {
        String sql = "SELECT COUNT(*) FROM game WHERE home_team_id = ? OR away_team_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, teamId);
            ps.setInt(2, teamId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        } catch (SQLException e) {
            throw new DataException("Couldn't count the team's games.", e);
        }
    }

    /** Makes the player the captain. Any other captain loses the role (stays on the roster);
     * if this player was an alternate they are promoted. The player must be on this team. */
    public TeamCaptain appointCaptain(int teamId, int playerId) {
        return appoint(teamId, playerId, CaptainRole.CAPTAIN);
    }

    /** Makes the player an alternate captain. Teams may have any number of alternates. */
    public TeamCaptain appointAlternate(int teamId, int playerId) {
        return appoint(teamId, playerId, CaptainRole.ALTERNATE);
    }

    /** Gives the player this role, replacing their previous role. Re-appointing to the same role
     * keeps the original appointed_at. */
    public TeamCaptain appoint(int teamId, int playerId, CaptainRole role) {
        try {
            return SqlTransaction.run(conn, () -> {
                if (role == CaptainRole.CAPTAIN) {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "DELETE FROM TeamCaptain WHERE team_id = ? AND role = 'CAPTAIN' AND player_id <> ?")) {
                        ps.setInt(1, teamId);
                        ps.setInt(2, playerId);
                        ps.executeUpdate();
                    }
                }
                upsertAppointment(teamId, playerId, role);
                return findAppointment(teamId, playerId)
                        .orElseThrow(() -> new DataException("That captain appointment no longer exists."));
            });
        } catch (SQLException e) {
            throw captainError(e, "Couldn't appoint the team " + role.label().toLowerCase(java.util.Locale.ROOT) + ".");
        }
    }

    /** Replaces the team's whole leadership group atomically: players missing from the map lose
     * their role, unchanged appointments keep their appointed_at. Keys are player IDs. */
    public void setLeadership(int teamId, Map<Integer, CaptainRole> roles) {
        if (roles.values().stream().filter(role -> role == CaptainRole.CAPTAIN).count() > 1) {
            throw new DataException("A team can only have one captain.");
        }
        try {
            SqlTransaction.run(conn, () -> {
                try (PreparedStatement ps = conn.prepareStatement(
                        "DELETE FROM TeamCaptain WHERE team_id = ? AND player_id = ?")) {
                    for (TeamCaptain current : findLeadership(teamId)) {
                        if (roles.get(current.playerId()) != current.role()) {
                            ps.setInt(1, teamId);
                            ps.setInt(2, current.playerId());
                            ps.executeUpdate();
                        }
                    }
                }
                for (var entry : roles.entrySet()) upsertAppointment(teamId, entry.getKey(), entry.getValue());
                return null;
            });
        } catch (SQLException e) {
            throw captainError(e, "Couldn't save the team captains.");
        }
    }

    /** The captain, if the team has one. */
    public Optional<TeamCaptain> findCaptain(int teamId) {
        return findLeadership(teamId).stream().filter(c -> c.role() == CaptainRole.CAPTAIN).findFirst();
    }

    /** Captain first, then alternates in the order they were appointed. */
    public List<TeamCaptain> findLeadership(int teamId) {
        List<TeamCaptain> leaders = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement("""
                SELECT * FROM TeamCaptain WHERE team_id = ?
                ORDER BY role = 'CAPTAIN' DESC, appointed_at, player_id
                """)) {
            ps.setInt(1, teamId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) leaders.add(mapCaptain(rs));
            }
            return leaders;
        } catch (SQLException e) {
            throw new DataException("Couldn't load the team captains.", e);
        }
    }

    /** Removes the captain's appointment, keeping the player on the roster. Alternates are untouched. */
    public void removeCaptain(int teamId) {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM TeamCaptain WHERE team_id = ? AND role = 'CAPTAIN'")) {
            ps.setInt(1, teamId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DataException("Couldn't remove the team captain.", e);
        }
    }

    /** Removes whatever role this player holds, keeping them on the roster. */
    public void removeAppointment(int teamId, int playerId) {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM TeamCaptain WHERE team_id = ? AND player_id = ?")) {
            ps.setInt(1, teamId);
            ps.setInt(2, playerId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DataException("Couldn't remove the captain appointment.", e);
        }
    }

    private void upsertAppointment(int teamId, int playerId, CaptainRole role) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("""
                INSERT INTO TeamCaptain(team_id, player_id, role) VALUES (?, ?, ?)
                ON CONFLICT(team_id, player_id) DO UPDATE SET role = excluded.role,
                    appointed_at = CURRENT_TIMESTAMP
                WHERE TeamCaptain.role <> excluded.role
                """)) {
            ps.setInt(1, teamId);
            ps.setInt(2, playerId);
            ps.setString(3, role.name());
            ps.executeUpdate();
        }
    }

    private Optional<TeamCaptain> findAppointment(int teamId, int playerId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM TeamCaptain WHERE team_id = ? AND player_id = ?")) {
            ps.setInt(1, teamId);
            ps.setInt(2, playerId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapCaptain(rs)) : Optional.empty();
            }
        }
    }

    private static TeamCaptain mapCaptain(ResultSet rs) throws SQLException {
        return new TeamCaptain(rs.getInt("team_id"), rs.getInt("player_id"), CaptainRole.valueOf(rs.getString("role")),
                LocalDateTime.parse(rs.getString("appointed_at").replace(' ', 'T')));
    }

    private static DataException captainError(SQLException e, String fallback) {
        String message = e.getMessage() == null ? "" : e.getMessage();
        if (message.contains("FOREIGN KEY")) {
            return new DataException("Choose an existing player who belongs to this team.", e);
        }
        if (message.contains("UNIQUE")) return new DataException("A team can only have one captain.", e);
        return new DataException(fallback, e);
    }

    private void validate(Team t) {
        if (LeagueDao.isBlank(t.name())) throw new DataException("Team name is required.");
    }

    private DataException translate(SQLException e, Team t) {
        if (e.getMessage() != null && e.getMessage().contains("UNIQUE")) {
            return new DataException("There is already a team called " + t.name().trim() + " in this league.", e);
        }
        return new DataException("Couldn't save the team.", e);
    }
}
