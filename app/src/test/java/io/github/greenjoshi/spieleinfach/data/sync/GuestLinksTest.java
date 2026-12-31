package io.github.greenjoshi.spieleinfach.data.sync;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import com.google.gson.JsonParseException;

import org.junit.Test;

import java.util.Map;

public class GuestLinksTest {
    private static final String KEY = "abcdefghijklmnop-_";

    @Test
    public void buildsLinksForTheConnectedServer() {
        assertEquals("https://spiele.example.org/gast#" + KEY, GuestLinks.url("https://spiele.example.org/", KEY));
        assertEquals("https://example.org/spiele/gast#" + KEY, GuestLinks.url("example.org/spiele", KEY));
        assertNull(GuestLinks.url("https://spiele.example.org/", null));
        assertNull(GuestLinks.url("", KEY));
    }

    @Test
    public void readsTheServersAnswers() {
        assertEquals(Map.of("Anna", 5000L), GuestLinks.parseList("{\"guests\":[{\"name\":\"Anna\",\"expires\":5}]}"));
        assertEquals(new GuestLinks.Created(KEY, 7000),
                GuestLinks.parseCreated("{\"key\":\"" + KEY + "\",\"expires\":7}"));
        for (String json : new String[]{"", "[]", "{}", "{\"guests\":[{}]}", "{\"guests\":3}", "{\"key\":\"kurz\",\"expires\":7}"}) {
            assertThrows(json, JsonParseException.class, () -> GuestLinks.parseList(json));
            assertThrows(json, JsonParseException.class, () -> GuestLinks.parseCreated(json));
        }
    }
}
