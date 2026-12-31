package io.github.greenjoshi.spieleinfach.data.update;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class AppUpdateTest {
    private static final String HASH = "ab".repeat(32);

    private static String json(String code, String name, String size, String hash, String news) {
        return "{\"versionCode\":" + code + ",\"versionName\":\"" + name + "\",\"size\":" + size + ",\"sha256\":\""
                + hash + "\"" + news + "}";
    }

    @Test
    public void readsAPublishedVersion() {
        assertEquals(new AppUpdate(7, "0.7.0", 10, HASH, ""), AppUpdate.parse(json("7", "0.7.0", "10", HASH, "")));
        assertEquals("[1]", AppUpdate.parse(json("7", "0.7.0", "10", HASH, ",\"news\":[1]")).news());
        assertEquals("", AppUpdate.parse(json("7", "0.7.0", "10", HASH,
                ",\"news\":\"" + "x".repeat(News.MAX_LENGTH) + "\"")).news());
    }

    @Test
    public void refusesUnusableAnswers() {
        for (String text : new String[]{"", "7", "null", "{}", "<html>", json("0", "1", "10", HASH, ""),
                json("7", "<b>", "10", HASH, ""), json("7", "1", "-1", HASH, ""),
                json("7", "1", "999999999", HASH, ""), json("7", "1", "10", "../x", "")}) {
            assertNull(text, AppUpdate.parse(text));
        }
    }
}
