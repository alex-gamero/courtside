-- Default roster choices for the sports offered by League Setup.
INSERT INTO Sport(name) VALUES
    ('Volleyball'), ('Basketball'), ('Soccer'), ('Hockey'), ('Dodgeball'), ('Badminton')
ON CONFLICT(name) DO NOTHING;

WITH defaults(sport_name, position_name, abbreviation) AS (VALUES
    ('Volleyball', 'Setter', 'S'),
    ('Volleyball', 'Outside Hitter', 'OH'),
    ('Volleyball', 'Opposite Hitter', 'OPP'),
    ('Volleyball', 'Middle Blocker', 'MB'),
    ('Volleyball', 'Libero', 'L'),
    ('Volleyball', 'Defensive Specialist', 'DS'),
    ('Basketball', 'Point Guard', 'PG'),
    ('Basketball', 'Shooting Guard', 'SG'),
    ('Basketball', 'Small Forward', 'SF'),
    ('Basketball', 'Power Forward', 'PF'),
    ('Basketball', 'Centre', 'C'),
    ('Soccer', 'Goalkeeper', 'GK'),
    ('Soccer', 'Centre Back', 'CB'),
    ('Soccer', 'Left Back', 'LB'),
    ('Soccer', 'Right Back', 'RB'),
    ('Soccer', 'Defensive Midfielder', 'DM'),
    ('Soccer', 'Central Midfielder', 'CM'),
    ('Soccer', 'Attacking Midfielder', 'AM'),
    ('Soccer', 'Left Winger', 'LW'),
    ('Soccer', 'Right Winger', 'RW'),
    ('Soccer', 'Striker', 'ST'),
    ('Hockey', 'Goaltender', 'G'),
    ('Hockey', 'Left Defence', 'LD'),
    ('Hockey', 'Right Defence', 'RD'),
    ('Hockey', 'Centre', 'C'),
    ('Hockey', 'Left Wing', 'LW'),
    ('Hockey', 'Right Wing', 'RW'),
    ('Dodgeball', 'Thrower', 'TH'),
    ('Dodgeball', 'Catcher', 'CA'),
    ('Dodgeball', 'Corner', 'CO'),
    ('Dodgeball', 'Centre', 'CE'),
    ('Badminton', 'Singles', 'S'),
    ('Badminton', 'Front Court (Doubles)', 'FC'),
    ('Badminton', 'Rear Court (Doubles)', 'RC')
)
INSERT INTO Position(sport_id, name, abbreviation)
SELECT s.id, d.position_name, d.abbreviation
FROM defaults d JOIN Sport s ON s.name = d.sport_name
WHERE true
ON CONFLICT DO NOTHING;

PRAGMA user_version = 1;
