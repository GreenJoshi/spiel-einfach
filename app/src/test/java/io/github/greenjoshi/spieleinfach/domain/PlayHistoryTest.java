package io.github.greenjoshi.spieleinfach.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import io.github.greenjoshi.spieleinfach.domain.PlayHistory.Status;

public class PlayHistoryTest {
    private final List<Person> family = List.of(Person.of("Anna"), Person.of("Ben"));
    private final Game exit = game("Exit", Category.ESCAPE);
    private final Game crime = game("Krimi", Category.CRIME);
    private final Game catan = game("Catan", Category.BOARD);

    @Test
    public void statusDependsOnTheWholeFamily() {
        assertEquals(Status.OPEN, history().status(exit));
        assertEquals(Status.PARTLY, history(play(exit, "Anna")).status(exit));
        assertEquals(Status.PARTLY, history(play(exit, "Opa")).status(exit));
        assertEquals(Status.ALL, history(play(exit, "anna ", "Ben")).status(exit));
        assertEquals(Status.ALL, history(play(exit, "Anna"), play(exit, "Ben")).status(exit));
        assertEquals(Status.ALL, history(play(exit)).status(exit));
        assertEquals(Status.PARTLY, new PlayHistory(List.of(play(exit, "Opa")), List.of()).status(exit));
    }

    @Test
    public void onlyCountsForGamesPlayedOnce() {
        assertEquals(Status.OPEN, history(play(catan)).status(catan));
        catan.playOnce = true;
        assertEquals(Status.ALL, history(play(catan)).status(catan));
        crime.playOnce = false;
        assertFalse(crime.isPlayedOnce());
        assertFalse(OnceGroup.CRIME.contains(crime));
        assertTrue(OnceGroup.OTHER.contains(catan));
        assertTrue(OnceGroup.ESCAPE.contains(exit));
        assertFalse(OnceGroup.OTHER.contains(exit));
    }

    @Test
    public void knownDependsOnTheGroup() {
        PlayHistory history = history(play(exit, "Anna"), play(crime));
        assertTrue(history.isKnownTo(exit, Set.of()));
        assertTrue(history.isKnownTo(exit, Set.of("anna", "ben")));
        assertFalse(history.isKnownTo(exit, Set.of("ben")));
        assertTrue(history.isKnownTo(crime, Set.of("ben")));
    }

    @Test
    public void knownGamesStayButComeLast() {
        PlayHistory history = history(play(exit, "Anna"));
        for (int seed = 0; seed < 10; seed++) {
            List<Recommender.Suggestion> found = suggest(history, Set.of(), seed);
            assertEquals(3, found.size());
            assertEquals("Exit", found.get(2).game().title);
            assertTrue(found.get(2).known());
            assertEquals("Schon gespielt: Anna", found.get(2).reasons().get(0));
        }
        assertTrue(suggest(history, Set.of("ben"), 1).stream().noneMatch(Recommender.Suggestion::known));
    }

    private List<Recommender.Suggestion> suggest(PlayHistory history, Set<String> group, long seed) {
        return new Recommender(List.of(exit, crime, catan), Map.of(), history, group, Set.of(), CategoryWish.NONE).suggest(Map.of(), seed);
    }

    private PlayHistory history(Play... plays) {
        return new PlayHistory(List.of(plays), family);
    }

    private static Play play(Game game, String... names) {
        Play play = new Play();
        play.gameId = game.id;
        play.players = Play.format(List.of(names));
        return play;
    }

    private static Game game(String title, Category... categories) {
        Game game = new Game();
        game.title = title;
        game.categories = Category.format(List.of(categories).stream().collect(Collectors.toSet()));
        return game;
    }
}
