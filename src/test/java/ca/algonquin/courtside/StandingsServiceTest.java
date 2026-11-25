package ca.algonquin.courtside;

import ca.algonquin.courtside.model.Game;
import ca.algonquin.courtside.model.Standing;
import ca.algonquin.courtside.model.Team;
import ca.algonquin.courtside.service.StandingsService;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class StandingsServiceTest {

    private final Team a = new Team(1, 1, "Spikers");
    private final Team b = new Team(2, 1, "Net Ninjas");
    private final Team c = new Team(3, 1, "Block Party");

    private Game played(int day, Team home, Team away, int hs, int as) {
        return new Game(day, 1, home.id(), away.id(), LocalDate.of(2026, 11, day), LocalTime.NOON, "Gym B", hs, as);
    }

    @Test
    void twoWinsOneLoss() {
        List<Standing> table = StandingsService.calculate(List.of(a, b, c), List.of(
                played(10, a, b, 3, 1),
                played(11, a, c, 3, 2),
                played(12, b, a, 3, 0)));

        Standing spikers = table.stream().filter(s -> s.team() == a).findFirst().orElseThrow();
        assertEquals(3, spikers.played());
        assertEquals(2, spikers.wins());
        assertEquals(1, spikers.losses());
        assertEquals(4, spikers.points());
        assertEquals("WWL", spikers.lastFive());
        assertEquals(a, table.get(0).team());
    }

    @Test
    void unplayedGamesDontCount() {
        Game upcoming = new Game(9, 1, a.id(), b.id(), LocalDate.of(2026, 12, 1), LocalTime.NOON, "Gym B", null, null);
        List<Standing> table = StandingsService.calculate(List.of(a, b), List.of(upcoming));
        assertTrue(table.stream().allMatch(s -> s.played() == 0 && s.points() == 0));
    }

    @Test
    void headToHeadBreaksATie() {
        // Spikers and Net Ninjas both end on 2 points, but Net Ninjas beat Spikers, so they go first.
        List<Standing> table = StandingsService.calculate(List.of(a, b, c), List.of(
                played(10, b, a, 3, 1),
                played(11, a, c, 3, 0)));
        assertEquals(b, table.get(0).team());
        assertEquals(a, table.get(1).team());
        assertEquals(c, table.get(2).team());
    }

    @Test
    void lastFiveKeepsOnlyTheLatestFive() {
        List<Game> games = List.of(
                played(1, a, b, 1, 0), played(2, a, b, 1, 0), played(3, a, b, 0, 1),
                played(4, a, b, 1, 0), played(5, a, b, 1, 0), played(6, a, b, 0, 1));
        Standing spikers = StandingsService.calculate(List.of(a, b), games).stream()
                .filter(s -> s.team() == a).findFirst().orElseThrow();
        assertEquals("WLWWL", spikers.lastFive());
    }
    @Test
    void threeWayCycleHasTheSameOrderForEveryInputOrder() {
        List<Game> games = List.of(played(1, a, b, 1, 0), played(2, b, c, 1, 0), played(3, c, a, 1, 0));
        for (List<Team> input : List.of(List.of(a, b, c), List.of(a, c, b), List.of(b, a, c),
                List.of(b, c, a), List.of(c, a, b), List.of(c, b, a))) {
            assertEquals(List.of(c, b, a), StandingsService.calculate(input, games).stream()
                    .map(Standing::team).toList());
        }
    }

    @Test
    void threeWayTieCountsOnlyWinsAgainstTheTiedGroup() {
        Team d = new Team(4, 1, "Fourth team");
        List<Game> games = List.of(played(1, a, b, 1, 0), played(2, a, c, 1, 0),
                played(3, b, c, 1, 0), played(4, b, d, 1, 0),
                played(5, c, d, 1, 0), played(6, c, d, 1, 0));
        List<Standing> table = StandingsService.calculate(List.of(c, d, b, a), games);
        // A, B and C all have four points. Their wins within that group are 2, 1 and 0.
        assertEquals(List.of(a, b, c, d), table.stream().map(Standing::team).toList());
        assertEquals(List.of(4, 4, 4, 0), table.stream().map(Standing::points).toList());
    }

    @Test
    void equalNamesHaveAStableIdFallback() {
        Team first = new Team(10, 1, "Same name");
        Team second = new Team(20, 1, "same NAME");
        assertEquals(List.of(first, second), StandingsService.calculate(List.of(second, first), List.of())
                .stream().map(Standing::team).toList());
    }
}
