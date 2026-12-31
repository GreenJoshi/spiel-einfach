package io.github.greenjoshi.spieleinfach.data.update;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.List;

/** Was eine App-Version Neues bringt; steht in assets/neuigkeiten.json, die neueste zuerst. */
public record News(int versionCode, String versionName, List<String> changes) {
    public static final String FILE = "neuigkeiten.json";
    /** So viel nimmt die App höchstens vom Server an. */
    static final int MAX_LENGTH = 20_000;

    /** Liefert die Versionen nach der angegebenen. Neuigkeiten sind Beiwerk: Unbrauchbares wird übergangen. */
    public static List<News> parse(String json, int after) {
        List<News> all = new ArrayList<>();
        try {
            for (JsonElement element : JsonParser.parseString(json).getAsJsonArray()) {
                JsonObject entry = element.getAsJsonObject();
                List<String> changes = new ArrayList<>();
                for (JsonElement change : entry.getAsJsonArray("changes")) {
                    changes.add(change.getAsString());
                }
                News news = new News(entry.get("versionCode").getAsInt(), entry.get("versionName").getAsString(), changes);
                if (news.versionCode > after) {
                    all.add(news);
                }
            }
        } catch (RuntimeException e) {
            return all;
        }
        return all;
    }

    /** Mit Überschrift je Version, sobald es mehrere sind. */
    public static String describe(List<News> all) {
        StringBuilder text = new StringBuilder();
        for (News news : all) {
            if (text.length() > 0) {
                text.append("\n\n");
            }
            if (all.size() > 1) {
                text.append("Version ").append(news.versionName).append('\n');
            }
            text.append("• ").append(String.join("\n• ", news.changes));
        }
        return text.toString();
    }
}
