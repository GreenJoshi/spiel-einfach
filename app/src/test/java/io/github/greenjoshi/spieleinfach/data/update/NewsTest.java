package io.github.greenjoshi.spieleinfach.data.update;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;

import io.github.greenjoshi.spieleinfach.BuildConfig;

public class NewsTest {
    private static final String TWO = "[{\"versionCode\":3,\"versionName\":\"0.3\",\"changes\":[\"C\",\"D\"]},"
            + "{\"versionCode\":2,\"versionName\":\"0.2\",\"changes\":[\"B\"]}]";

    /** Schlägt fehl, wenn bei einer neuen Version die Neuigkeiten vergessen wurden. */
    @Test
    public void thisVersionHasNews() throws IOException {
        String json = new String(Files.readAllBytes(Paths.get("src/main/assets", News.FILE)), StandardCharsets.UTF_8);
        assertTrue(json.length() < News.MAX_LENGTH);
        List<News> all = News.parse(json, 0);
        assertEquals("Bitte app/src/main/assets/neuigkeiten.json ergänzen",
                BuildConfig.VERSION_CODE, all.get(0).versionCode());
        assertEquals(BuildConfig.VERSION_NAME, all.get(0).versionName());
        for (News news : all) {
            assertFalse(news.versionName(), news.changes().isEmpty());
        }
    }

    @Test
    public void showsEverythingSinceTheInstalledVersion() {
        assertEquals("Version 0.3\n• C\n• D\n\nVersion 0.2\n• B", News.describe(News.parse(TWO, 1)));
        assertEquals("• C\n• D", News.describe(News.parse(TWO, 2)));
        assertEquals("", News.describe(News.parse(TWO, 3)));
    }

    @Test
    public void ignoresUnusableNews() {
        for (String json : new String[]{"", "{}", "3", "[3]", "[{}]", "[{\"versionCode\":\"x\"}]"}) {
            assertTrue(json, News.parse(json, 0).isEmpty());
        }
    }
}
