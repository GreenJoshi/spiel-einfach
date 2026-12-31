package io.github.greenjoshi.spieleinfach.domain;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class CategoryOrderTest {
    @Test
    public void sortsByTheCategoryShownFirst() {
        List<Game> games = new ArrayList<>(List.of(game("A", null), game("B", "BOARD,WORDS"), game("D", "BOARD"),
                game("C", "BOARD"), game("E", "CARDS,ESCAPE")));
        games.sort(SortField.CATEGORY.comparator);
        assertEquals(List.of("C", "D", "E", "B", "A"),
                games.stream().map(game -> game.title).collect(Collectors.toList()));
    }

    private static Game game(String title, String categories) {
        Game game = new Game();
        game.title = title;
        game.categories = categories;
        return game;
    }

    @Test
    public void genericKindsComeLast() {
        Game game = new Game();
        game.categories = "BOARD,CARDS,ESCAPE,STRATEGY";
        assertEquals("Escape-Spiel · Strategie · Brettspiel · Kartenspiel", Category.describe(game));
        game.categories = "CARDS,TRICK_TAKING";
        assertEquals("Stichspiel · Kartenspiel", Category.describe(game));
        game.categories = "BOARD";
        assertEquals("Brettspiel", Category.describe(game));
    }
}
