package io.github.greenjoshi.spieleinfach.data.remote;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;

import io.github.greenjoshi.spieleinfach.domain.GameCandidate;

public class GameUpcParserTest {
    @Test
    public void prefersGermanVersionWithHighestConfidence() throws Exception {
        GameCandidate game = GameUpcParser.parse("""
                {"bgg_info":[{"id":13,"name":"Catan","published":"1995","image_url":"https://x/en.png","versions":[
                {"version_id":7,"name":"Catan (Colonos)","language":"Spanish","image_url":"https://x/es.png","confidence":99},
                {"version_id":8,"name":"Catan (Alt)","language":"German","image_url":"https://x/alt.png","confidence":1},
                {"version_id":9,"name":"Catan (Catan: Das Spiel)","language":"German","image_url":"https://x/de.png","confidence":7}]}]}
                """).get(0);
        assertEquals("Catan: Das Spiel", game.name());
        assertEquals("https://x/de.png", game.coverUrl());
        assertEquals(2, game.editions().size());
    }

    @Test
    public void worksWithoutVersionsAndRejectsInsecureImages() throws Exception {
        GameCandidate game = GameUpcParser.parse(
                "{\"bgg_info\":[{\"id\":1,\"name\":\"A\",\"image_url\":\"http://x/a.png\"}]}").get(0);
        assertEquals("A", game.name());
        assertNull(game.coverUrl());
    }

    @Test
    public void hidesUnlikelyGames() throws Exception {
        String json = "{\"bgg_info\":[{\"id\":1,\"name\":\"A\",\"confidence\":66},"
                + "{\"id\":2,\"name\":\"B\",\"confidence\":2},{\"id\":3,\"name\":\"C\",\"confidence\":10}]}";
        assertEquals(2, GameUpcParser.parse(json).size());
        assertEquals(3, GameUpcParser.parse(json.replace("66", "3").replace(":10", ":1")).size());
    }

    private static final String TWO_GERMAN_EDITIONS = """
            {"bgg_info":[{"id":13,"name":"Catan","published":"1995","version_status":"choose_from_versions","versions":[
            {"version_id":1,"name":"Catan (German first edition)","published":"1995","language":"German","confidence":5},
            {"version_id":2,"name":"Catan (Catan: Das Spiel)","published":"2015","language":"German","confidence":5},
            {"version_id":3,"name":"Catan (Colonos)","published":"2020","language":"Spanish","confidence":5}]}]}
            """;

    @Test
    public void offersGermanEditionsNewestFirst() throws Exception {
        GameCandidate game = GameUpcParser.parse(TWO_GERMAN_EDITIONS).get(0);
        assertEquals("Catan: Das Spiel", game.name());
        assertNull(game.editionId());
        assertEquals(List.of(new GameCandidate(13, "Catan: Das Spiel", "2015", null, null, 2, List.of()),
                new GameCandidate(13, "Catan", "1995 · German first edition", null, null, 1, List.of())),
                game.editions());
    }

    @Test
    public void asksForTheEditionOnlyWhenNeeded() throws Exception {
        assertTrue(GameUpcParser.parse(TWO_GERMAN_EDITIONS.replace("choose_from_versions", "verified"))
                .get(0).editions().isEmpty());
        assertTrue(GameUpcParser.parse(TWO_GERMAN_EDITIONS.replaceFirst("German\"", "French\""))
                .get(0).editions().isEmpty());
    }

    @Test
    public void editionNamesAreNoTitles() {
        assertEquals("Azul", GameUpcParser.localizedName("Azul", "Azul (Deutsche Ausgabe 2018)"));
        assertEquals("Azul", GameUpcParser.localizedName("Azul", "Azul (German edition)"));
        assertEquals("Catan: Jubiläums-Edition", GameUpcParser.localizedName("Catan", "Catan (Catan: Jubiläums-Edition)"));
    }

    @Test
    public void onlyVerifiedAnswersNeedNoFeedback() {
        assertTrue(GameUpcParser.isVerified("{\"bgg_info_status\":\"verified\"}"));
        assertFalse(GameUpcParser.isVerified("{\"bgg_info_status\":\"choose_from_bgg_info_or_search\"}"));
        assertFalse(GameUpcParser.isVerified("{}"));
    }

    @Test
    public void unknownBarcodeGivesEmptyList() throws Exception {
        assertTrue(GameUpcParser.parse("{\"name\":\"\",\"bgg_info\":[]}").isEmpty());
    }

    @Test
    public void brokenAnswerGivesReadableError() {
        assertThrows(LookupException.class, () -> GameUpcParser.parse("<html>"));
    }
}
