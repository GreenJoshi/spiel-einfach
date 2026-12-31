package io.github.greenjoshi.spieleinfach.data.sync;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;

import com.google.gson.JsonParseException;

import org.junit.Test;

public class InvitesTest {
    private static final String CODE = "abcdefghijklmnop-_";

    @Test
    public void findsTheInvitationItCreated() throws Exception {
        for (String address : new String[]{"https://spiele.example.org/", "https://example.org/spiele", "https://example.org:8443/a/"}) {
            Invites.Target target = Invites.parse("Komm dazu! So geht es: " + Invites.url(address, CODE) + "\nBis bald.");
            assertEquals(CODE, target.code());
            assertEquals(SyncClient.endpoint(SyncClient.parseAddress(address), "v1/join").build(),
                    SyncClient.endpoint(SyncClient.parseAddress(target.address()), "v1/join").build());
        }
    }

    @Test
    public void rejectsEverythingElse() {
        for (String text : new String[]{null, "", "Hallo", "https://example.org/einladung", "https://example.org/einladung#kurz",
                "https://example.org/gast#" + CODE, "http://example.org/einladung#" + CODE,
                "https://bank.example@boese.example/einladung#" + CODE, "https://example.org/einladung?a=b#" + CODE}) {
            assertNull(text, Invites.parse(text));
        }
    }

    @Test
    public void showsTheRealHost() {
        assertEquals("example.org", Invites.parse("https://example.org/einladung#" + CODE).host());
    }

    @Test
    public void readsTheKey() {
        assertEquals("k", Invites.parseKey("{\"key\":\"k\"}"));
        for (String json : new String[]{"", "[]", "{}", "{\"key\":{}}"}) {
            assertThrows(json, JsonParseException.class, () -> Invites.parseKey(json));
        }
    }
}
