package io.github.greenjoshi.spieleinfach.data.sync;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonParseException;

import org.junit.Test;

import java.util.List;

import io.github.greenjoshi.spieleinfach.domain.Game;
import io.github.greenjoshi.spieleinfach.domain.Loan;
import io.github.greenjoshi.spieleinfach.domain.Play;

public class SyncTest {
    private static SyncRecord game(String id, String data, long updatedAt) {
        return SyncRecord.of(SyncRecord.Type.game, id, data, updatedAt, false);
    }

    private static List<SyncRecord> parse(String... changes) {
        return SyncCodec.parseResponse("{\"library\":\"a\",\"revision\":3,\"changes\":["
                + String.join(",", changes) + "]}").changes();
    }

    @Test
    public void findsNewChangedAndDeletedRows() {
        List<SyncRecord> known = List.of(game("same", "{\"a\":1,\"b\":2}", 5), game("edited", "{\"a\":1}", 5),
                game("deleted", "{}", 5), game("longGone", null, 5));
        List<SyncRecord> changes = SyncDiff.changes(known, List.of(game("same", "{\"b\":2,\"a\":1}", 0),
                game("edited", "{\"a\":2}", 0), game("new", "{}", 0)), 100);
        assertEquals(List.of("game/edited", "game/new", "game/deleted"),
                changes.stream().map(SyncRecord::key).toList());
        assertTrue(changes.stream().allMatch(change -> change.pending && change.updatedAt == 100));
        assertNull(changes.get(2).data);
    }

    @Test
    public void ownChangeWinsEvenIfAnotherClockIsAhead() {
        SyncRecord change = SyncDiff.changes(List.of(game("g", "{}", 5000)),
                List.of(game("g", "{\"a\":1}", 0)), 100).get(0);
        assertEquals(5001, change.updatedAt);
    }

    @Test
    public void unknownCategoriesAreDropped() {
        assertEquals("CARDS,FANTASY", SyncCodec.game("g", "{\"categories\":\"FANTASY,Unsinn,CARDS\"}").categories);
        assertNull(SyncCodec.game("g", "{\"categories\":\"Unsinn\"}").categories);
    }

    @Test
    public void gameSurvivesTheRoundTrip() {
        Game game = new Game();
        game.title = "Äpfel & \"Birnen\"";
        game.minPlayers = 2;
        game.complexity = 2.3;
        game.coverUrl = "https://example.org/a.jpg";
        String json = SyncCodec.toJson(game);
        assertFalse(json.contains(game.id));
        assertTrue(SyncCodec.sameData(json, SyncCodec.toJson(SyncCodec.game(game.id, json))));
        assertEquals(game.title, SyncCodec.game(game.id, json).title);
    }

    @Test
    public void onlyTheLendingPhoneReminds() {
        Loan loan = new Loan();
        loan.borrower = "Anna";
        assertFalse(SyncCodec.toJson(loan).contains("reminded"));
        assertTrue(SyncCodec.loan("g", SyncCodec.toJson(loan)).reminded);
    }

    @Test
    public void descriptionLinksOnlyLeadToKnownPages() {
        String json = "{\"title\":\"A\",\"description\":\"Text\",\"descriptionUrl\":\"URL\"}";
        assertEquals(Game.WIKIPEDIA + "Catan",
                SyncCodec.game("g", json.replace("URL", Game.WIKIPEDIA + "Catan")).descriptionUrl);
        assertTrue(SyncCodec.game("g", json.replace("URL", Game.BGG + 13)).hasBggDescription());
        assertNull(SyncCodec.game("g", json.replace("URL", Game.BGG + "13/../../x")).descriptionUrl);
        for (String bad : List.of("javascript:alert(1)", "https://de.wikipedia.org.example.org/wiki/", "http://x")) {
            Game game = SyncCodec.game("g", json.replace("URL", bad));
            assertEquals("Text", game.description);
            assertNull(game.descriptionUrl);
        }
    }

    @Test
    public void ownPhotosAreKeptButOnlyAsJpegData() {
        String json = "{\"title\":\"A\",\"coverUrl\":\"URL\"}";
        String photo = Game.PHOTO + "/9j/4AAQ+x==";
        assertEquals(photo, SyncCodec.game("g", json.replace("URL", photo)).coverUrl);
        for (String bad : List.of(Game.PHOTO, Game.PHOTO + "<svg>", "data:image/svg+xml;base64,AAAA",
                Game.PHOTO + "A".repeat(150_000))) {
            assertNull(SyncCodec.game("g", json.replace("URL", bad)).coverUrl);
        }
    }

    @Test
    public void newGameFieldsDoNotChangeOldEntries() {
        String json = SyncCodec.toJson(new Game());
        assertFalse(json.contains("playOnce"));
        assertFalse(json.contains("givenAwayAt"));
    }

    @Test
    public void playsAndPeopleAreChecked() {
        String person = "{\"type\":\"person\",\"id\":\"örs\",\"updatedAt\":1,\"deleted\":false,\"data\":{\"name\":\"Örs\"}}";
        String play = "{\"type\":\"play\",\"id\":\"p\",\"updatedAt\":1,\"deleted\":false,\"data\":{\"gameId\":\"g\"}}";
        assertEquals(List.of("person/örs", "play/p"), parse(person, person.replace("\"Örs\"", "\"Anna\""),
                person.replace("\"Örs\"", "null"), play, play.replace("\"g\"", "\"\""),
                play.replace("\"g\"", "null")).stream().map(SyncRecord::key).toList());
        Play cleaned = SyncCodec.play("p", "{\"gameId\":\"g\",\"players\":\" Anna \\n\\nAnna\\n" + "x".repeat(41)
                + "\",\"playedOn\":-4,\"note\":\"" + "n".repeat(301) + "\"}");
        assertEquals("Anna", cleaned.players);
        assertNull(cleaned.playedOn);
        assertNull(cleaned.note);
        assertEquals("", SyncCodec.play("p", "{\"gameId\":\"g\",\"players\":null}").players);
    }

    @Test
    public void unusableEntriesAreSkipped() {
        String valid = "{\"type\":\"game\",\"id\":\"ok\",\"updatedAt\":1,\"deleted\":false,\"data\":{\"title\":\"Catan\"}}";
        assertEquals(List.of("game/ok"), parse(valid, "7", "{}",
                valid.replace("\"game\"", "\"unknown\""),
                valid.replace("Catan", " "),
                valid.replace("\"updatedAt\":1", "\"updatedAt\":9223372036854775807"),
                valid.replace("{\"title\":\"Catan\"}", "null"),
                "{\"type\":\"gameLabel\",\"id\":\"a:b\",\"updatedAt\":1,\"deleted\":false,"
                        + "\"data\":{\"gameId\":\"x\",\"labelId\":\"b\"}}")
                .stream().map(SyncRecord::key).toList());
    }

    @Test
    public void dangerousOrAbsurdValuesAreDropped() {
        Game game = SyncCodec.game("g", "{\"title\":\"X\",\"coverUrl\":\"file:///data/secret\",\"minPlayers\":-1,"
                + "\"complexity\":99,\"bggId\":-5,\"ean\":\"abc\"}");
        assertNull(game.coverUrl);
        assertNull(game.minPlayers);
        assertNull(game.complexity);
        assertNull(game.bggId);
        assertNull(game.ean);
    }

    @Test
    public void brokenResponsesAreRejected() {
        for (String json : new String[]{"", "[]", "<html>", "{}", "{\"library\":\"\",\"revision\":1,\"changes\":[]}",
                "{\"library\":\"a\",\"revision\":-1,\"changes\":[]}", "{\"library\":\"a\",\"revision\":1}"}) {
            assertThrows(json, JsonParseException.class, () -> SyncCodec.parseResponse(json));
        }
    }

    @Test
    public void addressNeedsHttps() {
        assertEquals("https://spiele.example.org/", SyncClient.parseAddress(" spiele.example.org ").toString());
        assertNotNull(SyncClient.parseAddress("https://example.org/spiele/"));
        for (String address : new String[]{"", "http://example.org", "https://user:pw@example.org",
                "https://example.org/?a=b", "file:///etc"}) {
            assertNull(address, SyncClient.parseAddress(address));
        }
        assertTrue(SyncClient.isValidKey("0123456789abcdef"));
        assertFalse(SyncClient.isValidKey("zu kurz"));
        assertFalse(SyncClient.isValidKey("0123456789abcdefä"));
    }

    @Test
    public void readsWhatTheServerOffers() {
        String start = "{\"library\":\"a\",\"revision\":3,\"changes\":[]";
        SyncCodec.Response old = SyncCodec.parseResponse(start + "}");
        assertFalse(old.bgg());
        assertFalse(old.gameUpc());
        assertFalse(old.invites());
        // Ältere Server nennen noch App-Versionen; das stört nicht.
        SyncCodec.Response offers = SyncCodec.parseResponse(start + ",\"bgg\":true,\"gameupc\":true,\"invites\":true,\"update\":{}}");
        assertTrue(offers.bgg());
        assertTrue(offers.gameUpc());
        assertTrue(offers.invites());
    }

    @Test
    public void buildsServerAddresses() {
        for (String address : new String[]{"https://example.org/spiele", "https://example.org/spiele/"}) {
            assertEquals("https://example.org/spiele/v1/update",
                    SyncClient.endpoint(SyncClient.parseAddress(address), "v1/update").build().toString());
        }
    }
}
