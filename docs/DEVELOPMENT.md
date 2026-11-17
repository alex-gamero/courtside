# Development notes

## Run it

Open the project in IntelliJ as a Maven project, then:

- **App:** `mvn javafx:run` (or the Maven panel: Plugins > javafx > javafx:run)
- **Tests:** `mvn test`

The app creates `courtside.db` (SQLite) in the project folder the first time it runs. It's in `.gitignore`, so everyone has their own local data.

## How the code is organized

```
src/main/java/ca/algonquin/courtside
├── App.java              starts the app, loads fonts, opens the database
├── db/Database.java      SQLite connection + creates the tables
├── model/                League, Team, Player, Game, Standing (records)
├── dao/                  one DAO per table, all SQL lives here
├── service/              StandingsService (works out the table from the games)
└── ui/                   one controller per screen + Navigator to switch screens
src/main/resources/ca/algonquin/courtside/ui
├── home.fxml, setup.fxml  screens
├── courtside.css          brand colours and type from the Figma
└── fonts/                 Big Shoulders Display + Archivo
```

Every screen follows the same pattern: an FXML file, a controller in `ui/`, and the controller only talks to the DAOs through `Navigator` (never writes SQL itself). Errors from the DAOs come back as a `DataException` with a message that's ready to show the user.

## Database

| Table | Columns |
| --- | --- |
| league | id, name, sport, season, location |
| team | id, league_id, name |
| player | id, team_id, name, student_number, email |
| game | id, league_id, home_team_id, away_team_id, date, time, location, home_score, away_score |

The database enforces the rules too, not just the UI:
- League name is unique per season, team name is unique per league
- A team can't play itself (`CHECK`), scores can't be negative
- Foreign keys with `ON DELETE CASCADE`, so deleting a league or team never leaves orphan rows

Standings are never stored. `StandingsService` works them out from the played games: win = 2 pts, loss = 0, ties on points go to head-to-head.

## Status (Milestone 2)

| Part | Status |
| --- | --- |
| Database + all four DAOs | Done |
| Standings calculation | Done |
| Unit tests | 19 passing (DAOs + standings) |
| M1 Home | Done |
| M2 League setup | Done (create, edit, delete league, add, rename, remove teams) |
| M2b Team roster | Next |
| M3 Schedule + M3b Game form | Next |
| M4 Enter result | Next |
| M5 Standings | Next |

The DAOs for the screens that are still missing are already written and tested, so those screens only need the FXML and the controller.

## Changes since Milestone 1

- **No team captain.** The mockups never used it and it added a link between Team and Player that nothing needed.
- **Player has student number and email instead of a jersey number**, to match the roster screen and to check that a student is only on one team per league.
- **No draws in the standings.** Our sports don't end in a tie, so the table is W / L / points only.
- **Game has a time, league has a usual location.** Both are on the mockups (Schedule and Setup).
