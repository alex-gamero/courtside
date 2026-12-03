# Development notes

## Run it

Open the project in IntelliJ as a Maven project. The run configurations live in `.run/`, so IntelliJ picks them up on its own. Pick one from the dropdown next to the green Run button:

| Configuration | What it does | Maven goals |
| --- | --- | --- |
| **Courtside** | Starts the app | `javafx:run` |
| **Courtside tests** | Runs every JUnit test | `test` |
| **Courtside package** | Builds the desktop app in `target/dist/Courtside` | `clean javafx:jlink jpackage:jpackage` |

The app keeps its database in `.courtside/courtside.db` inside your user folder (for example `C:\Users\you\.courtside`). It gets created the first time the app runs. An installed app can't write next to its own files, so the data lives with the user instead.

## Deploy

**Courtside package** builds a Windows desktop app with its own Java runtime, so the person using it doesn't need Java installed.

1. `javafx:jlink` builds a small runtime with only the modules Courtside uses (`target/courtside`).
2. `jpackage:jpackage` wraps that runtime into `target/dist/Courtside`, with `Courtside.exe` and the app icon (`src/main/deploy/courtside.ico`).

To hand it to someone, zip the `target/dist/Courtside` folder. They unzip it and double-click `Courtside.exe`.

## Threading

Database reads that can take a while run off the JavaFX Application Thread, so the window never freezes:

- `ui/Background.java` wraps the work in a `javafx.concurrent.Task` and runs it on one daemon worker thread (`courtside-db`). One thread means two reads never share the SQLite connection at the same time.
- The result comes back through `setOnSucceeded`, which JavaFX runs on the UI thread, so the screen can update safely.
- **Home** (`HomeController.load`) builds every league row with `LeagueSummary.forAll` in the background and shows a `ProgressIndicator` bound to `task.runningProperty()`.
- **Standings** (`StandingsController.load`) works out the table with `StandingsService` in the background and shows a spinner as the table placeholder.
- `BackgroundTest` checks that the work runs on `courtside-db` and the result comes back on the UI thread.

Saves stay on the UI thread on purpose: they're one quick statement, and the screen needs the result before it moves on.

## How the code is organized

```
src/main/java/ca/algonquin/courtside
├── App.java              starts the app, loads fonts, opens the database
├── db/Database.java      SQLite connection + creates the tables
├── model/                immutable records for schema tables + Standing
├── dao/                  DAOs map application models to database tables
├── service/              StandingsService (works out the table), LeagueSummary (Home rows)
└── ui/                   one controller per screen, Navigator, Background (threading),
                          Logo and CourtDrawing (shapes from the Figma)
src/main/resources/ca/algonquin/courtside/ui
├── home.fxml, setup.fxml, schedule.fxml, standings.fxml   screens
├── team-roster.fxml, game-form.fxml, enter-result.fxml    dialogs
├── courtside.css          brand colours and type from the Figma
├── fonts/                 Big Shoulders Display + Archivo
└── icons/                 window icon
src/main/deploy/courtside.ico   icon for Courtside.exe
```

Every screen follows the same pattern: an FXML file, a controller in `ui/`, and the controller only talks to the DAOs through `Navigator` (never writes SQL itself). Errors from the DAOs come back as a `DataException` with a message that's ready to show the user.

## Database

`src/main/resources/db_schema.sql` is the authoritative creation script. Maven packages it with the app, and `Database` loads `/db_schema.sql` as a classpath resource. Do not duplicate the table definitions in Java.

| Table | Purpose |
| --- | --- |
| Sport, Position | Sports and their allowed positions |
| League | Name, sport_id, season, and optional usual location |
| Team | Teams belonging to a league |
| Player | Name, team_id, optional jersey number, student_number, and email |
| PlayerPosition | Position assignments |
| TeamCaptain | Optional captain belonging to that team |
| Game | Matchup between two teams in the same league |
| GameSchedule | Date/time (`scheduled_at`) and location |
| GameResult | Final scores and recording time |

League location, student number, and email remain available to the existing app. Jersey numbers, positions, and captains are supported by the schema; their UI is not implemented yet. `LeagueDao` resolves sport names through `Sport`. `GameDao` joins matchups, schedules, and results into the existing `Game` model, and uses transactions when writing multiple tables. An unscheduled matchup has null date/time/location; the schedule calendar only includes scheduled games.

### Model relationships

The `model` package has records for all ten schema tables, plus the calculated `Standing` record:

- `Sport(id, name)` is shared by leagues and positions. `League.sport()` returns a `Sport`; `sportId()` and `sportName()` expose its key and display name. The convenience constructor accepting a sport name creates an unresolved sport with ID 0. `LeagueDao.create` and `update` return the persisted league with its resolved sport ID and name.
- `Position(id, sportId, name, abbreviation)` belongs to a sport. `PlayerPosition(playerId, positionId)` represents each many-to-many assignment; the two IDs form its primary key.
- `Team.leagueId()` and `Player.teamId()` retain their foreign-key relationships. `Player.jerseyNumber()` is nullable, with 0 treated as an assigned number. Student number and email remain available.
- `TeamCaptain(teamId, playerId, appointedAt)` represents the optional captain appointment. The database enforces membership of the player in that team. There is no separate captain ID.
- `Game` contains matchup IDs plus nullable `GameSchedule` and `GameResult` records. Each related record carries the same `gameId`; null means no schedule/result row. `GameSchedule` holds `scheduledAt` and `location`. `GameResult` holds both scores and `recordedAt`. Existing `date()`, `time()`, `location()`, score accessors, and the flat convenience constructor remain available for forms and standings.

Schedules use venue-local `LocalDateTime`. Database-generated `recordedAt` and `appointedAt` timestamps are UTC represented as `LocalDateTime`; they can be null in records that have not been saved yet. Game schedule/result records must reference their owning game. `Game.withId` updates these child references when assigning a generated ID.

`GameDao.create` accepts unscheduled games. `update` saves or removes the supplied schedule and leaves results alone; `saveResult` is the explicit operation for saving scores. Results cannot be supplied during game creation. Position and captain editing screens remain future work; their DAO operations are available now.

### DAO operations

| DAO | Operations |
| --- | --- |
| `SportDao` | `create`, `findById`, `findByName`, `findAll`, `update`, `delete`, `findOrCreate` |
| `PositionDao` | `create`, `findById`, `findBySport`, `update`, `delete` |
| `PlayerDao` | Existing roster methods plus `assignPosition`, `removePosition`, `findPositions`, `setPositions` |
| `TeamDao` | Existing team methods plus `appointCaptain`, `findCaptain`, `removeCaptain` |
| `LeagueDao` | League operations; delegates sport resolution to `SportDao` |
| `GameDao` | Matchups, schedules, and results |

`Navigator` initializes all six DAOs with the shared connection. Sports and position names/abbreviations follow the database's case-insensitive uniqueness rules. Blank optional abbreviations are stored as null. A sport used by a league cannot be deleted; deleting an unused sport also deletes its positions. Assigned positions must be removed from players before deletion or a change to an incompatible sport.

`PlayerDao.findPositions(playerId)` returns full `Position` records in name order. Assigning the same position twice is harmless. `setPositions(playerId, positionIds)` replaces the entire set, ignores duplicate IDs, and clears assignments when given an empty collection. The operation uses `SqlTransaction`: any invalid assignment restores the previous set, including when the caller already has an open transaction.

`TeamDao.appointCaptain(teamId, playerId)` creates or replaces the appointment and returns a `TeamCaptain` with its database timestamp. Reappointing the same player preserves that timestamp. A player from another team is rejected without changing the current captain. `findCaptain` returns an `Optional`; `removeCaptain` removes the appointment without deleting the player.

Constraint and trigger failures become `DataException` messages suitable for the UI. These operations use the current schema directly.

`Database` enables foreign keys on every connection and owns the initialization transaction. It executes each SQL resource whole using Xerial SQLite JDBC's `Statement.executeUpdate`, which supports scripts and trigger bodies. Do not split SQL on semicolons or replace this with `Statement.execute`. When running `db_schema.sql` manually, enable foreign keys before starting your transaction and commit only after checking for errors and foreign-key violations.

Initialization creates the current schema directly from `db_schema.sql`. During development, close the app and delete the disposable local `courtside.db` after changing table definitions; the next launch creates a fresh database. Tests create isolated in-memory databases.

The database enforces league/team name uniqueness, valid same-league matchups, nonnegative scores, jersey uniqueness per team, captain membership, and sport-compatible player positions. Foreign keys cascade dependent data when deleting leagues, teams, players, or games.

Standings are never stored. `StandingsService` works them out from the played games: win = 2 pts, loss = 0, ties on points use total wins against all teams with the same points, then case-insensitive team name and team ID. This is a single comparison across the full tied group, with no recursive subgroup ranking. Final tied scores are rejected by `GameDao.saveResult`.

## Status (Milestone 3)

| Part | Status |
| --- | --- |
| Database + all six DAOs | Done |
| Standings calculation | Done |
| Unit tests | 50 passing (models, schema, DAOs, relationships, standings, Home rows, threading) |
| M1 Home | Done |
| M2 League setup | Done (create, edit, delete league, add, rename, remove teams) |
| M2b Team roster | Done (add or remove players, then save the roster) |
| M3 Schedule + M3b Game form | Done |
| M4 Enter result | Done |
| M5 Standings | Done (podium and full table from saved results) |
| Threading | Done (Home and Standings load in the background) |
| Desktop package | Done (`Courtside package` builds `Courtside.exe`) |

## Changes since Milestone 1

- **Captains and positions** are supported in the schema; their UI remains future work.
- **Player keeps student number and email alongside optional jersey number.** Existing roster validation still checks that a student is only on one team per league.
- **No draws in the standings.** Our sports don't end in a tie, so the table is W / L / points only.
- **Game date/time and location live in GameSchedule; scores live in GameResult.** League retains its usual location for Setup.
