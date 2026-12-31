package io.github.greenjoshi.spieleinfach.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;
import java.util.stream.Collectors;

public class DuplicatesTest {
    private static Game game(String id, String ean, Integer bggId, long addedAt) {
        Game game = new Game();
        game.id = id;
        game.title = "Spiel " + id;
        game.ean = ean;
        game.bggId = bggId;
        game.addedAt = addedAt;
        return game;
    }

    private static List<String> ids(List<Game> group) {
        return group.stream().map(game -> game.id).collect(Collectors.toList());
    }

    @Test
    public void findsSameBarcodeOrBggNumber() {
        List<List<Game>> found = Duplicates.find(List.of(game("a", "1", 7, 30), game("b", "2", 7, 10),
                game("c", null, null, 1), game("d", null, null, 1), game("e", "3", 8, 1), game("f", "2", null, 20)));
        assertEquals(1, found.size());
        assertEquals(List.of("b", "f", "a"), ids(found.get(0)));
    }

    /** a und c haben nichts gemeinsam, gehören aber über b zusammen. */
    @Test
    public void joinsGroupsThroughACommonGame() {
        List<List<Game>> found = Duplicates.find(List.of(game("a", "1", null, 1), game("c", null, 7, 3), game("b", "1", 7, 2)));
        assertEquals(List.of(List.of("a", "b", "c")), found.stream().map(DuplicatesTest::ids).collect(Collectors.toList()));
    }

    @Test
    public void everyPhoneKeepsTheSameGame() {
        Game one = game("a", "1", 7, 5), two = game("b", "1", 7, 5);
        assertEquals("a", Duplicates.find(List.of(one, two)).get(0).get(0).id);
        assertEquals("a", Duplicates.find(List.of(two, one)).get(0).get(0).id);
        assertEquals(Duplicates.key(List.of(one, two)), Duplicates.key(List.of(two, one)));
    }

    @Test
    public void combiningLosesNothing() {
        Game kept = game("a", "1", null, 1), other = game("b", "2", 7, 2);
        kept.notes = "Karte fehlt";
        kept.minPlayers = kept.maxPlayers = 2;
        kept.coverUrl = "https://example.org/bild.jpg";
        other.notes = "Geschenk";
        other.minPlayers = other.maxPlayers = 5;
        other.minAge = 8;
        other.cooperative = true;
        other.coverUrl = Game.PHOTO + "abc";
        Duplicates.combine(kept, other);
        assertEquals("Karte fehlt\n\nGeschenk", kept.notes);
        assertEquals("1", kept.ean);
        assertEquals(Integer.valueOf(7), kept.bggId);
        assertEquals(Integer.valueOf(2), kept.maxPlayers);
        assertEquals(Integer.valueOf(8), kept.minAge);
        assertTrue(kept.cooperative);
        assertEquals(other.coverUrl, kept.coverUrl);
        other.notes = kept.notes;
        Duplicates.combine(kept, other);
        assertEquals("Karte fehlt\n\nGeschenk", kept.notes);
    }
}
