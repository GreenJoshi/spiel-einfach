package io.github.greenjoshi.spieleinfach.data.remote;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import io.github.greenjoshi.spieleinfach.domain.Game;

public class WikidataParserTest {
    private static String claim(String property, String rank, String... values) {
        return "\"" + property + "\":" + Arrays.stream(values).map(value -> "{\"rank\":\"" + rank
                + "\",\"mainsnak\":{\"datavalue\":{\"value\":" + value + "}}}").collect(Collectors.toList());
    }

    private static String amount(String number, String unit) {
        return "{\"amount\":\"" + number + "\",\"unit\":\"http://www.wikidata.org/entity/" + unit + "\"}";
    }

    private static List<WikidataParser.Item> items(String... claims) throws LookupException {
        return WikidataParser.parseItems("{\"entities\":{\"Q1\":{\"claims\":{" + String.join(",", claims)
                + "},\"sitelinks\":{\"dewiki\":{\"title\":\"Zug um Zug\"}}}}}");
    }

    @Test
    public void readsKnownValues() throws Exception {
        Game game = items(claim("P2339", "normal", "\"14996\""), claim("P1872", "normal", amount("+2", "1")),
                claim("P1873", "normal", amount("+6", "1"), amount("+5", "1")),
                claim("P2047", "normal", amount("+30", "Q7727"), amount("+60", "Q7727"), amount("+2", "Q25235")),
                claim("P2899", "normal", amount("+8", "Q24564698")),
                claim("P31", "normal", "{\"id\":\"Q131436\"}", "{\"id\":\"Q142714\"}"),
                claim("P136", "normal", "{\"id\":\"Q1783817\"}")).get(0).game();
        assertEquals(Integer.valueOf(14996), game.bggId);
        assertEquals(Integer.valueOf(2), game.minPlayers);
        assertEquals(Integer.valueOf(5), game.maxPlayers);
        assertEquals(Integer.valueOf(30), game.minMinutes);
        assertEquals(Integer.valueOf(60), game.maxMinutes);
        assertEquals(Integer.valueOf(8), game.minAge);
        assertEquals("CARDS", game.categories);
        assertTrue(game.cooperative);
    }

    @Test
    public void missingOrdinaryAndOutdatedValues() throws Exception {
        List<WikidataParser.Item> found = items(claim("P2339", "normal", "\"1\"", "\"2\"", "\"x\""),
                claim("P1872", "deprecated", amount("+2", "1")), claim("P2899", "normal", amount("+99999999999", "1")),
                "\"P1873\":[{\"rank\":\"normal\",\"mainsnak\":{\"snaktype\":\"somevalue\"}}]");
        assertEquals(2, found.size());
        Game game = found.get(0).game();
        assertNull(game.minPlayers);
        assertNull(game.maxPlayers);
        assertNull(game.minAge);
        assertNull(game.categories);
        assertFalse(game.cooperative);
    }

    @Test
    public void addsDescriptionWithSourceEvenAfterRedirect() throws Exception {
        List<WikidataParser.Item> found = items(claim("P2339", "normal", "\"1\""));
        WikidataParser.addDescriptions(found, "{\"query\":{\"redirects\":[{\"from\":\"Zug um Zug\","
                + "\"to\":\"Zug um Zug (Spiel)\"}],\"pages\":[{\"title\":\"Zug um Zug (Spiel)\","
                + "\"extract\":\"Ein Spiel.\\n\\nMit Zügen.\"}]}}");
        assertEquals("Ein Spiel. Mit Zügen.", found.get(0).game().description);
        assertEquals(Game.WIKIPEDIA + "Zug_um_Zug_(Spiel)", found.get(0).game().descriptionUrl);
    }

    @Test
    public void shortensAtTheEndOfASentence() {
        String start = "Das Spiel erschien zum 20. Geburtstag, z. B. In Berlin. ";
        String text = start + "Danach " + "folgt noch sehr viel ".repeat(20) + "Text. Ende.";
        assertEquals(start.trim(), WikidataParser.shorten(text));
        String endless = WikidataParser.shorten("wort ".repeat(200));
        assertTrue(endless.endsWith("wort …") && endless.length() <= 402);
    }

    @Test
    public void brokenAnswerGivesReadableError() {
        for (String json : new String[]{"", "<html>", "{}", "{\"error\":{\"code\":\"ratelimited\"}}"}) {
            assertThrows(LookupException.class, () -> WikidataParser.parseSearch(json));
            assertThrows(LookupException.class, () -> WikidataParser.parseItems(json));
        }
    }
}
