package io.github.greenjoshi.spieleinfach.data.update;

import androidx.annotation.Nullable;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** Eine veröffentlichte App-Version; news ist JSON, siehe {@link News}, oder leer. */
public record AppUpdate(int versionCode, String versionName, long size, String sha256, String news) {
    private static final long MAX_SIZE = 200L * 1024 * 1024;

    /** Die Angaben kommen aus dem Netz; null, wenn sie unbrauchbar sind. */
    @Nullable
    static AppUpdate parse(String text) {
        try {
            JsonObject json = JsonParser.parseString(text).getAsJsonObject();
            JsonElement news = json.get("news");
            AppUpdate update = new AppUpdate(json.get("versionCode").getAsInt(), json.get("versionName").getAsString(),
                    json.get("size").getAsLong(), json.get("sha256").getAsString(),
                    news == null || news.toString().length() > News.MAX_LENGTH ? "" : news.toString());
            return update.isValid() ? update : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private boolean isValid() {
        return versionCode > 0 && versionName.matches("[0-9A-Za-z.-]{1,30}")
                && size > 0 && size <= MAX_SIZE && sha256.matches("[0-9a-f]{64}");
    }
}
