package io.github.greenjoshi.spieleinfach.domain;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import java.util.List;

public class GameFormatTest {
    @Test
    public void joinsOnlyKnownParts() {
        Game game = new Game();
        assertEquals("", GameFormat.summary(game));
        game.minPlayers = 2;
        game.maxPlayers = 4;
        game.minMinutes = 45;
        game.maxMinutes = 45;
        game.minAge = 8;
        assertEquals("2–4\u00A0Pers. · 45\u00A0Min. · ab\u00A08", GameFormat.summary(game));
    }

    @Test
    public void factsShowOnlyWhatIsKnown() {
        Game game = new Game();
        assertEquals(List.of(), GameFormat.facts(game));
        game.maxPlayers = 1;
        game.complexity = 2.34;
        assertEquals(List.of(
                new GameFormat.Fact(GameFormat.FactKind.PLAYERS, "1", "Person"),
                new GameFormat.Fact(GameFormat.FactKind.COMPLEXITY, "Mittel", "Anspruch 2,3 von 5")),
                GameFormat.facts(game));
        game.maxPlayers = 4;
        game.bestPlayers = "2, 3";
        assertEquals("Personen, ideal 2, 3", GameFormat.facts(game).get(0).label());
    }
}
