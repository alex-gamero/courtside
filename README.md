<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/images/banner-dark.svg">
    <img src="docs/images/banner-light.svg" alt="Courtside logo" width="100%">
  </picture>
</p>

<p align="center">
  A desktop app for running intramural leagues.<br>
  Create a league, add teams, schedule games, enter scores and let the standings sort themselves out.
</p>

<p align="center">
  <img alt="Java" src="https://img.shields.io/badge/Java-0F4D32?style=flat-square&logo=openjdk&logoColor=F4F1EA">
  <img alt="JavaFX" src="https://img.shields.io/badge/JavaFX-0F4D32?style=flat-square&logoColor=F4F1EA">
  <img alt="SQLite" src="https://img.shields.io/badge/SQLite-0F4D32?style=flat-square&logo=sqlite&logoColor=F4F1EA">
  <img alt="Status" src="https://img.shields.io/badge/status-in%20design-C8F169?style=flat-square">
</p>

---

## About

Courtside is our final project for CST8412 User Interface Design in Application Development at Algonquin College.

Anyone who has organized an intramural league knows how it goes. The schedule lives in one spreadsheet, the scores in a group chat, and the standings get worked out by hand at the end of the week. Courtside puts all of that in one place. The organizer sets up the league once, and the app keeps track of the rest.

## What it does

- **Leagues:** create a league for any sport and season, edit it, or delete it when it's done
- **Teams:** add teams to a league by typing their names
- **Schedule:** plan games with a date, time and location
- **Results:** enter the final score once a game is played
- **Standings:** wins, losses and points update on their own every time a result is saved

## Design

The full design lives in our shared Figma file: logo, colours, type and every screen.

<p align="center">
  <img src="docs/images/icon.svg" alt="Courtside app icon" width="120">
</p>

The logo is a court seen from above, with the ball sitting right on the line. That's where the name comes from.

### Colours

<img src="docs/images/palette.svg" alt="Courtside colour palette" width="100%">

### Type

| Use | Font |
| --- | --- |
| Big headings and numbers | Big Shoulders Display, Black |
| Titles and body text | Archivo |

Both fonts are free on Google Fonts and load in JavaFX through CSS.

## Built with

| Part | Tool |
| --- | --- |
| Language | Java |
| UI | JavaFX with FXML and Scene Builder |
| Styling | JavaFX CSS |
| Database | SQLite through JDBC |
| Testing | JUnit |

## Roadmap

| Milestone | What's due | Date |
| --- | --- | --- |
| 1 | Proposal and mockups | Nov 15, 2026 |
| 2 | Check-in with working code, database and first tests | Nov 17, 2026 |
| 3 | Final report | Nov 28, 2026 |

## Getting started

There's no code here yet. Setup steps will show up once the JavaFX project is in.

## Team

Group 1, CST8412 Section 300, Algonquin College, Fall 2026.

| Name | Role |
| --- | --- |
| Alex Gamero | Mockups and design |
|  | Purpose, features and database |
|  | Use cases and workflows |
|  | Accessibility, testing and final review |
