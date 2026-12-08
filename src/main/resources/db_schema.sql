
-- ============================================================
-- COURTSIDE DATABASE
-- SQLite Schema - Version 1.0
--
-- Tables:
--  1. Sport
--  2. Position
--  3. League
--  4. Team
--  5. Player
--  6. PlayerPosition
--  7. TeamCaptain
--  8. Game
--  9. GameSchedule
-- 10. GameResult
-- ============================================================

-- Must also be enabled on every JavaFX database connection.
PRAGMA foreign_keys = ON;

-- The caller owns the transaction (Database.java runs this script atomically).

-- ============================================================
-- 1. SPORT
-- ============================================================

CREATE TABLE IF NOT EXISTS Sport (
                                     id INTEGER PRIMARY KEY,
                                     name TEXT NOT NULL COLLATE NOCASE
                                     CHECK (length(trim(name)) > 0),

    UNIQUE (name)
    );

-- ============================================================
-- 2. POSITION
-- Each position belongs to one sport.
-- ============================================================

CREATE TABLE IF NOT EXISTS Position (
                                        id INTEGER PRIMARY KEY,
                                        sport_id INTEGER NOT NULL,
                                        name TEXT NOT NULL COLLATE NOCASE
                                        CHECK (length(trim(name)) > 0),
    abbreviation TEXT COLLATE NOCASE,

    UNIQUE (sport_id, name),
    UNIQUE (sport_id, abbreviation),

    FOREIGN KEY (sport_id)
    REFERENCES Sport(id)
    ON DELETE CASCADE
    );

-- ============================================================
-- 3. LEAGUE
-- Each league belongs to one sport.
-- ============================================================

CREATE TABLE IF NOT EXISTS League (
                                      id INTEGER PRIMARY KEY,
                                      sport_id INTEGER NOT NULL,
                                      name TEXT NOT NULL COLLATE NOCASE
                                      CHECK (length(trim(name)) > 0),
    season TEXT NOT NULL COLLATE NOCASE
    CHECK (length(trim(season)) > 0),

    location TEXT,

    UNIQUE (name, season),

    FOREIGN KEY (sport_id)
    REFERENCES Sport(id)
    ON DELETE RESTRICT
    );

-- ============================================================
-- 4. TEAM
-- Each team belongs to one league.
-- ============================================================

CREATE TABLE IF NOT EXISTS Team (
                                    id INTEGER PRIMARY KEY,
                                    league_id INTEGER NOT NULL,
                                    name TEXT NOT NULL COLLATE NOCASE
                                    CHECK (length(trim(name)) > 0),

    UNIQUE (league_id, name),

    -- Required for composite game foreign keys.
    UNIQUE (league_id, id),

    FOREIGN KEY (league_id)
    REFERENCES League(id)
    ON DELETE CASCADE
    );

-- ============================================================
-- 5. PLAYER
-- Each player belongs to exactly one team.
-- ============================================================

CREATE TABLE IF NOT EXISTS Player (
                                      id INTEGER PRIMARY KEY,
                                      team_id INTEGER NOT NULL,
                                      name TEXT NOT NULL
                                      CHECK (length(trim(name)) > 0),
    student_number TEXT,
    email TEXT,
    jersey_number INTEGER
    CHECK (jersey_number >= 0),

    -- Jersey numbers must be unique within a team.
    -- Multiple NULL jersey numbers are permitted.
    UNIQUE (team_id, jersey_number),

    -- Required for the captain composite foreign key.
    UNIQUE (team_id, id),

    FOREIGN KEY (team_id)
    REFERENCES Team(id)
    ON DELETE CASCADE
    );

-- ============================================================
-- 6. PLAYER POSITION
-- Many-to-many junction between Player and Position.
-- ============================================================

CREATE TABLE IF NOT EXISTS PlayerPosition (
                                              player_id INTEGER NOT NULL,
                                              position_id INTEGER NOT NULL,

                                              PRIMARY KEY (player_id, position_id),

    FOREIGN KEY (player_id)
    REFERENCES Player(id)
    ON DELETE CASCADE,

    FOREIGN KEY (position_id)
    REFERENCES Position(id)
    ON DELETE RESTRICT
    );

-- ============================================================
-- 7. TEAM CAPTAIN
-- A team's leadership group: zero or one CAPTAIN plus any
-- number of ALTERNATE captains (e.g. hockey's "A"s).
-- Each appointee must be a player on that team, and a player
-- holds at most one role per team.
-- ============================================================

CREATE TABLE IF NOT EXISTS TeamCaptain (
                                           team_id INTEGER NOT NULL,
                                           player_id INTEGER NOT NULL,
                                           role TEXT NOT NULL DEFAULT 'CAPTAIN'
                                           CHECK (role IN ('CAPTAIN', 'ALTERNATE')),
                                           appointed_at TEXT NOT NULL
                                           DEFAULT CURRENT_TIMESTAMP,

                                           PRIMARY KEY (team_id, player_id),

                                           FOREIGN KEY (team_id)
    REFERENCES Team(id)
    ON DELETE CASCADE,

    FOREIGN KEY (team_id, player_id)
    REFERENCES Player(team_id, id)
    ON DELETE CASCADE
    );

-- ============================================================
-- 8. GAME
-- Defines the matchup between two teams.
-- Both teams must belong to the specified league.
-- ============================================================

CREATE TABLE IF NOT EXISTS Game (
                                    id INTEGER PRIMARY KEY,
                                    league_id INTEGER NOT NULL,
                                    home_team_id INTEGER NOT NULL,
                                    away_team_id INTEGER NOT NULL,

                                    CHECK (home_team_id <> away_team_id),

    FOREIGN KEY (league_id)
    REFERENCES League(id)
    ON DELETE CASCADE,

    FOREIGN KEY (league_id, home_team_id)
    REFERENCES Team(league_id, id)
    ON DELETE CASCADE,

    FOREIGN KEY (league_id, away_team_id)
    REFERENCES Team(league_id, id)
    ON DELETE CASCADE
    );

-- ============================================================
-- 9. GAME SCHEDULE
-- One current schedule per game.
-- A game may exist without being scheduled.
-- ============================================================

CREATE TABLE IF NOT EXISTS GameSchedule (
                                            game_id INTEGER PRIMARY KEY,
                                            scheduled_at TEXT NOT NULL
                                            CHECK (length(trim(scheduled_at)) > 0),
    location TEXT NOT NULL
    CHECK (length(trim(location)) > 0),

    FOREIGN KEY (game_id)
    REFERENCES Game(id)
    ON DELETE CASCADE
    );

-- ============================================================
-- 10. GAME RESULT
-- One final result per game.
-- Unplayed games have no GameResult record.
-- ============================================================

CREATE TABLE IF NOT EXISTS GameResult (
                                          game_id INTEGER PRIMARY KEY,
                                          home_score INTEGER NOT NULL
                                          CHECK (home_score >= 0),
    away_score INTEGER NOT NULL
    CHECK (away_score >= 0),
    recorded_at TEXT NOT NULL
    DEFAULT CURRENT_TIMESTAMP,

    FOREIGN KEY (game_id)
    REFERENCES Game(id)
    ON DELETE CASCADE
    );

-- ============================================================
-- INDEXES
-- Improve common roster, schedule and game queries.
-- ============================================================

CREATE INDEX IF NOT EXISTS idx_player_team
    ON Player(team_id);

CREATE INDEX IF NOT EXISTS idx_playerposition_position
    ON PlayerPosition(position_id);

CREATE INDEX IF NOT EXISTS idx_teamcaptain_player
    ON TeamCaptain(player_id);

-- At most one (full) captain per team; alternates are unlimited.
CREATE UNIQUE INDEX IF NOT EXISTS idx_teamcaptain_one_captain
    ON TeamCaptain(team_id)
    WHERE role = 'CAPTAIN';

CREATE INDEX IF NOT EXISTS idx_game_home
    ON Game(league_id, home_team_id);

CREATE INDEX IF NOT EXISTS idx_game_away
    ON Game(league_id, away_team_id);

CREATE INDEX IF NOT EXISTS idx_gameschedule_datetime
    ON GameSchedule(scheduled_at);

-- ============================================================
-- TRIGGERS: SPORT/POSITION VALIDATION
--
-- Ensure that players can only have positions defined
-- for the sport associated with their team's league.
-- ============================================================

-- Validate a new position assignment.

CREATE TRIGGER IF NOT EXISTS trg_playerposition_insert_sport
BEFORE INSERT ON PlayerPosition
FOR EACH ROW
BEGIN
SELECT RAISE(
               ABORT,
               'Position does not belong to the player league sport'
       )
    WHERE EXISTS (
        SELECT 1
        FROM Player p
        JOIN Team t ON t.id = p.team_id
        JOIN League l ON l.id = t.league_id
        JOIN Position pos ON pos.id = NEW.position_id
        WHERE p.id = NEW.player_id
          AND pos.sport_id <> l.sport_id
    );
END;

-- Validate updates to position assignments.

CREATE TRIGGER IF NOT EXISTS trg_playerposition_update_sport
BEFORE UPDATE OF player_id, position_id ON PlayerPosition
    FOR EACH ROW
BEGIN
SELECT RAISE(
               ABORT,
               'Position does not belong to the player league sport'
       )
    WHERE EXISTS (
        SELECT 1
        FROM Player p
        JOIN Team t ON t.id = p.team_id
        JOIN League l ON l.id = t.league_id
        JOIN Position pos ON pos.id = NEW.position_id
        WHERE p.id = NEW.player_id
          AND pos.sport_id <> l.sport_id
    );
END;

-- Prevent moving a player to a team with an incompatible sport.

CREATE TRIGGER IF NOT EXISTS trg_player_change_team_sport
BEFORE UPDATE OF team_id ON Player
    FOR EACH ROW
BEGIN
SELECT RAISE(
               ABORT,
               'New team sport conflicts with player positions'
       )
    WHERE EXISTS (
        SELECT 1
        FROM PlayerPosition pp
        JOIN Position pos ON pos.id = pp.position_id
        JOIN Team t ON t.id = NEW.team_id
        JOIN League l ON l.id = t.league_id
        WHERE pp.player_id = OLD.id
          AND pos.sport_id <> l.sport_id
    );
END;

-- Prevent moving a team into a league with an
-- incompatible sport.

CREATE TRIGGER IF NOT EXISTS trg_team_change_league_sport
BEFORE UPDATE OF league_id ON Team
    FOR EACH ROW
BEGIN
SELECT RAISE(
               ABORT,
               'New league sport conflicts with player positions'
       )
    WHERE EXISTS (
        SELECT 1
        FROM Player p
        JOIN PlayerPosition pp ON pp.player_id = p.id
        JOIN Position pos ON pos.id = pp.position_id
        JOIN League l ON l.id = NEW.league_id
        WHERE p.team_id = OLD.id
          AND pos.sport_id <> l.sport_id
    );
END;

-- Prevent changing a league's sport when its players
-- have incompatible position assignments.

CREATE TRIGGER IF NOT EXISTS trg_league_change_sport
BEFORE UPDATE OF sport_id ON League
    FOR EACH ROW
BEGIN
SELECT RAISE(
               ABORT,
               'League sport conflicts with assigned player positions'
       )
    WHERE EXISTS (
        SELECT 1
        FROM Team t
        JOIN Player p ON p.team_id = t.id
        JOIN PlayerPosition pp ON pp.player_id = p.id
        JOIN Position pos ON pos.id = pp.position_id
        WHERE t.league_id = OLD.id
          AND pos.sport_id <> NEW.sport_id
    );
END;

-- Prevent changing a position's sport when assigned
-- players belong to leagues of a different sport.

CREATE TRIGGER IF NOT EXISTS trg_position_change_sport
BEFORE UPDATE OF sport_id ON Position
    FOR EACH ROW
BEGIN
SELECT RAISE(
               ABORT,
               'Position sport conflicts with player leagues'
       )
    WHERE EXISTS (
        SELECT 1
        FROM PlayerPosition pp
        JOIN Player p ON p.id = pp.player_id
        JOIN Team t ON t.id = p.team_id
        JOIN League l ON l.id = t.league_id
        WHERE pp.position_id = OLD.id
          AND l.sport_id <> NEW.sport_id
    );
END;

-- ============================================================
-- VALIDATION
-- ============================================================

-- Should return no rows if all foreign keys are valid.
PRAGMA foreign_key_check;
