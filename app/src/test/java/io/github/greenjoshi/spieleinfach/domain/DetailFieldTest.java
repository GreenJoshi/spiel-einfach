package io.github.greenjoshi.spieleinfach.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

public class DetailFieldTest {
    private final Game current = new Game();
    private final Game found = new Game();

    @Test
    public void onlyRealDifferencesCount() {
        current.minPlayers = 2;
        current.maxPlayers = 4;
        current.minAge = 8;
        current.notes = "Notiz";
        found.minPlayers = 2;
        found.maxPlayers = 5;
        found.minAge = 8;
        found.maxMinutes = 45;
        assertEquals(List.of(DetailField.PLAYERS, DetailField.DURATION), DetailField.differences(current, found));
        assertTrue(DetailField.differences(current, new Game()).isEmpty());
    }

    @Test
    public void copiesOnlyTheChosenField() {
        found.minPlayers = 1;
        found.maxPlayers = 6;
        found.minAge = 12;
        DetailField.PLAYERS.copy(found, current);
        assertEquals("1–6", DetailField.PLAYERS.describe(current));
        assertNull(current.minAge);
    }

    @Test
    public void cooperativeIsNeverTakenAway() {
        current.cooperative = true;
        assertTrue(DetailField.differences(current, found).isEmpty());
    }

    @Test
    public void recognizesSeriesByTitle() {
        for (String title : List.of("EXIT – Das Spiel: Die Station im ewigen Eis", "EXIT: The Game – The Polar Station",
                "Unlock! Escape Adventures", "Escape Room: Das Spiel", "Adventure Games: Das Verlies")) {
            assertEquals(title, "ESCAPE", hints(title));
        }
        for (String title : List.of("Hidden Games Tatort: Klein-Borstelheim", "MicroMacro: Crime City",
                "Sherlock Holmes Criminal-Cabinet", "Cold Case: Ein Hauch von Mord")) {
            assertEquals(title, "CRIME", hints(title));
        }
        for (String title : List.of("Cluedo", "Catan", "Flucht aus Atlantis", "Existenz")) {
            assertNull(title, hints(title));
        }
    }

    @Test
    public void incompleteUntilTheBasicsAreKnown() {
        assertTrue(DetailField.isIncomplete(current));
        current.maxPlayers = 4;
        assertEquals("Dauer, Alter, Kategorien", DetailField.describeMissing(current));
        current.maxMinutes = 30;
        current.minAge = 8;
        current.categories = "CARDS";
        assertEquals("", DetailField.describeMissing(current));
        assertFalse(DetailField.isIncomplete(current));
    }

    @Test
    public void secondSourceOnlyFillsGaps() {
        current.minPlayers = 3;
        current.maxPlayers = 4;
        found.maxPlayers = 6;
        found.minAge = 10;
        found.categories = "CARDS";
        DetailField.fillGaps(current, found);
        assertEquals("3–4", DetailField.PLAYERS.describe(current));
        assertEquals(Integer.valueOf(10), current.minAge);
        assertEquals("CARDS", current.categories);
        assertNull(current.maxMinutes);
    }

    private static String hints(String title) {
        Game game = new Game();
        TitleHints.apply(game, title, null);
        return game.categories;
    }

    @Test
    public void bggTextNeverReplacesAnotherDescription() {
        Game bgg = new Game();
        bgg.description = "English";
        bgg.descriptionUrl = Game.BGG + 13;
        Game own = new Game();
        assertTrue(DetailField.differences(own, bgg).contains(DetailField.DESCRIPTION));
        own.description = "Eigener Text";
        assertFalse(DetailField.differences(own, bgg).contains(DetailField.DESCRIPTION));
        DetailField.fillGaps(own, bgg);
        assertEquals("Eigener Text", own.description);
        DetailField.fillGaps(bgg, own);
        assertEquals("Eigener Text", bgg.description);
        assertFalse(bgg.hasBggDescription());
    }
}
