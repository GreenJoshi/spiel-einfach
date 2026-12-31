package io.github.greenjoshi.spieleinfach.data.remote;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.List;
import java.util.stream.Collectors;

import io.github.greenjoshi.spieleinfach.domain.Game;
import io.github.greenjoshi.spieleinfach.domain.GameCandidate;

/** Die Beispiele sind nach dem bekannten XML-Format gebaut, keine echten BGG-Antworten. */
public class BggParserTest {
    @Test
    public void readsAllFields() throws Exception {
        Game game = BggParser.parseGames("""
                <items><item type="boardgame" id="30549"><image>https://x/p.jpg</image>
                <name type="alternate" value="Pandemie"/><name type="primary" value="Pandemic"/>
                <poll-summary name="suggested_numplayers"><result name="bestwith" value="Best with 3, 4 players"/>
                <result name="recommmendedwith" value="Recommended with 1–4 players"/></poll-summary>
                <minplayers value="2"/><maxplayers value="4"/><playingtime value="45"/>
                <minplaytime value="30"/><maxplaytime value="45"/><minage value="8"/>
                <link type="boardgamemechanic" id="2023" value="Cooperative Game"/>
                <statistics><ratings><averageweight value="2.4"/></ratings></statistics></item></items>""").get(0);
        assertEquals("Pandemic", game.title);
        assertEquals(Integer.valueOf(30549), game.bggId);
        assertEquals("https://x/p.jpg", game.coverUrl);
        assertEquals(Integer.valueOf(2), game.minPlayers);
        assertEquals(Integer.valueOf(4), game.maxPlayers);
        assertEquals("3, 4", game.bestPlayers);
        assertEquals(Integer.valueOf(30), game.minMinutes);
        assertEquals(Integer.valueOf(45), game.maxMinutes);
        assertEquals(Integer.valueOf(8), game.minAge);
        assertEquals(2.4, game.complexity, 0.001);
        assertTrue(game.cooperative);
    }

    @Test
    public void translatesCategories() throws Exception {
        assertEquals("PARTY,WORDS", categories("boardgamecategory", "Card Game", "Party Game", "Word Game"));
        assertEquals("BOARD", categories("boardgamemechanic", "Dice Rolling"));
        assertEquals("TILES,STRATEGY", categories("boardgamecategory", "Tile Placement", "Abstract Strategy"));
        assertNull(categories("boardgamedesigner", "Fantasy"));
    }

    private static String categories(String type, String... names) throws Exception {
        StringBuilder links = new StringBuilder();
        for (String name : names) {
            links.append("<link type=\"").append(type).append("\" value=\"").append(name).append("\"/>");
        }
        return BggParser.parseGames("<items><item id=\"1\">" + links + "</item></items>").get(0).categories;
    }

    @Test
    public void zeroMeansUnknown() throws Exception {
        Game game = BggParser.parseGames("<items><item id=\"1\"><minage value=\"0\"/></item></items>").get(0);
        assertNull(game.minAge);
        assertNull(game.minPlayers);
        assertFalse(game.cooperative);
    }

    @Test
    public void readsSearchResults() throws Exception {
        assertEquals(new GameCandidate(13, "CATAN", "1995", null, null), BggParser.parseSearch("""
                <items total="1"><item type="boardgame" id="13"><name type="primary" value="CATAN"/>
                <yearpublished value="1995"/></item></items>""", "catan").get(0));
    }

    @Test
    public void bestSearchResultsComeFirstWithImages() throws Exception {
        StringBuilder xml = new StringBuilder("<items>");
        for (int id = 1; id <= 30; id++) {
            xml.append("<item id=\"").append(id).append("\"><name value=\"Tabula ").append(id).append("\"/></item>");
        }
        xml.append("<item id=\"98\"><name value=\"Party Tabu!\"/></item><item id=\"99\"><name value=\"Tabu XXL\"/></item>")
                .append("<item id=\"100\"><name value=\"TABU\"/></item></items>");
        List<GameCandidate> found = BggParser.parseSearch(xml.toString(), "Tabu");
        assertEquals(List.of(100, 99, 98, 1), found.stream().map(GameCandidate::bggId).limit(4)
                .collect(Collectors.toList()));
        assertEquals(20, found.size());
        found = BggParser.addImages(found, """
                <items><item id="99"><thumbnail>https://x/s.jpg</thumbnail><image>https://x/b.jpg</image></item>
                <item id="100"><image>http://x/unsicher.jpg</image></item></items>""");
        assertNull(found.get(0).coverUrl());
        assertEquals("https://x/s.jpg", found.get(1).thumbnailUrl());
        assertEquals("https://x/b.jpg", found.get(1).coverUrl());
    }

    @Test
    public void keepsSeveralGamesApart() throws Exception {
        List<Game> games = BggParser.parseGames("""
                <items><item id="1"><minplayers value="2"/></item><item id="2"><minplayers value="3"/></item></items>""");
        assertEquals(List.of(1, 2), games.stream().map(game -> game.bggId).collect(Collectors.toList()));
        assertEquals(Integer.valueOf(3), games.get(1).minPlayers);
        assertTrue(BggParser.parseGames("<items/>").isEmpty());
    }

    @Test
    public void rejectsBrokenXmlAndDoctype() {
        assertThrows(LookupException.class, () -> BggParser.parseGames("kaputt"));
        assertThrows(LookupException.class, () -> BggParser.parseGames("<!DOCTYPE a><items/>"));
    }

    @Test
    public void readsTheDescriptionUnchanged() throws Exception {
        Game game = BggParser.parseGames("""
                <items><item type="boardgame" id="13"><description>Build &amp;amp; trade&amp;#10;&amp;#10;&amp;#10;on &amp;ldquo;Catan&amp;rdquo; &amp;ndash; f&amp;uuml;r 3 &lt;b&gt; &amp;unknown;</description>
                </item></items>""").get(0);
        assertEquals("Build & trade\n\non “Catan” – für 3 <b> &unknown;", game.description);
        assertEquals(Game.BGG + 13, game.descriptionUrl);
        assertTrue(game.hasBggDescription());
        assertNull(BggParser.parseGames("<items><item id='13'><description/></item></items>").get(0).descriptionUrl);
        assertEquals("", BggParser.plainText("&#9999999;"));
    }
}
