package ca.algonquin.courtside;

import ca.algonquin.courtside.dao.DataException;
import ca.algonquin.courtside.dao.LeagueDao;
import ca.algonquin.courtside.db.Database;
import ca.algonquin.courtside.model.League;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LeagueDaoTest {

    private Database db;
    private LeagueDao leagues;

    @BeforeEach
    void setUp() {
        db = TestDb.fresh();
        leagues = new LeagueDao(db.connection());
    }

    @AfterEach
    void tearDown() {
        db.close();
    }

    @Test
    void createReadUpdateDelete() {
        League saved = leagues.create(new League(0, "Fall Volleyball League", "Volleyball", "Fall 2026", "Gym B"));
        assertTrue(saved.id() > 0);
        assertEquals("Fall Volleyball League", leagues.findById(saved.id()).orElseThrow().name());

        leagues.update(new League(saved.id(), "Fall Volleyball League", "Volleyball", "Winter 2027", "Gym B"));
        assertEquals("Winter 2027", leagues.findById(saved.id()).orElseThrow().season());

        leagues.delete(saved.id());
        assertTrue(leagues.findById(saved.id()).isEmpty());
    }

    @Test
    void blankNameIsRejected() {
        DataException e = assertThrows(DataException.class,
                () -> leagues.create(new League(0, "  ", "Volleyball", "Fall 2026", null)));
        assertEquals("League name is required.", e.getMessage());
        assertTrue(leagues.findAll().isEmpty());
    }

    @Test
    void sameNameAndSeasonIsRejected() {
        leagues.create(new League(0, "3v3 Basketball", "Basketball", "Fall 2026", null));
        assertThrows(DataException.class,
                () -> leagues.create(new League(0, "3v3 Basketball", "Basketball", "Fall 2026", null)));
        // Same name in a different season is fine.
        assertDoesNotThrow(() -> leagues.create(new League(0, "3v3 Basketball", "Basketball", "Winter 2027", null)));
    }
}
