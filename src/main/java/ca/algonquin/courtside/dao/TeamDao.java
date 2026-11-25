package ca.algonquin.courtside.dao;

import ca.algonquin.courtside.model.Team;
import ca.algonquin.courtside.model.TeamCaptain;

import java.sql.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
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

    /** Appoints or replaces the captain; the database requires the player to be on this team. */
    public TeamCaptain appointCaptain(int teamId, int playerId) {
        try {
            return SqlTransaction.run(conn, () -> {
                try (PreparedStatement ps = conn.prepareStatement("""
                        INSERT INTO TeamCaptain(team_id, player_id) VALUES (?, ?)
                        ON CONFLICT(team_id) DO UPDATE SET player_id = excluded.player_id,
                            appointed_at = CURRENT_TIMESTAMP
                        WHERE TeamCaptain.player_id <> excluded.player_id
                        """)) {
                    ps.setInt(1, teamId);
                    ps.setInt(2, playerId);
                    ps.executeUpdate();
                }
                return findCaptain(teamId).orElseThrow(() -> new DataException("That captain appointment no longer exists."));
            });
        } catch (SQLException e) {
            if (e.getMessage() != null && e.getMessage().contains("FOREIGN KEY")) {
                throw new DataException("Choose an existing player who belongs to this team.", e);
            }
            throw new DataException("Couldn't appoint the team captain.", e);
        }
    }

    public Optional<TeamCaptain> findCaptain(int teamId) {
        try (PreparedStatement ps = conn.prepareStatement("SELECT * FROM TeamCaptain WHERE team_id = ?")) {
            ps.setInt(1, teamId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return Optional.empty();
                return Optional.of(new TeamCaptain(rs.getInt("team_id"), rs.getInt("player_id"),
                        LocalDateTime.parse(rs.getString("appointed_at").replace(' ', 'T'))));
            }
        } catch (SQLException e) {
            throw new DataException("Couldn't load the team captain.", e);
        }
    }

    /** Removes only the appointment, keeping the player on the roster. */
    public void removeCaptain(int teamId) {
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM TeamCaptain WHERE team_id = ?")) {
            ps.setInt(1, teamId);
            ps.executeUpdate();
        } catch (SQLException e) {
            throw new DataException("Couldn't remove the team captain.", e);
        }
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
