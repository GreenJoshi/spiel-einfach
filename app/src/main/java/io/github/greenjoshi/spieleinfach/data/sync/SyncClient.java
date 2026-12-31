package io.github.greenjoshi.spieleinfach.data.sync;

import androidx.annotation.Nullable;

import com.google.gson.JsonParseException;

import java.util.List;

import javax.inject.Inject;
import javax.inject.Singleton;

import io.github.greenjoshi.spieleinfach.BuildConfig;
import io.github.greenjoshi.spieleinfach.data.remote.HttpFetcher;
import io.github.greenjoshi.spieleinfach.data.remote.LookupException;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;

/** Spricht mit dem Familienserver, siehe docs/sync-api.md. */
@Singleton
public class SyncClient {
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    /** So erreicht der Android-Emulator den Entwicklungsrechner; nur dort geht es ohne HTTPS. */
    private static final String EMULATOR_HOST = "10.0.2.2";
    private final HttpFetcher http;

    @Inject
    public SyncClient(HttpFetcher http) {
        this.http = http;
    }

    /** Eigene Fotos machen die Antwort groß. */
    private static final long MAX_BYTES = 20L * 1024 * 1024;

    /** Ergänzt https:// und liefert null, wenn die Adresse nicht sicher benutzbar ist. */
    @Nullable
    static HttpUrl parseAddress(String input) {
        String text = input.trim();
        HttpUrl url = HttpUrl.parse(text.contains("://") ? text : "https://" + text);
        if (url == null || !url.username().isEmpty() || url.query() != null || url.fragment() != null) {
            return null;
        }
        return url.isHttps() || BuildConfig.DEBUG && url.host().equals(EMULATOR_HOST) ? url : null;
    }

    static HttpUrl.Builder endpoint(HttpUrl address, String path) {
        HttpUrl.Builder url = address.newBuilder();
        if (address.pathSegments().get(address.pathSize() - 1).isEmpty()) {
            url.removePathSegment(address.pathSize() - 1);
        }
        return url.addPathSegments(path);
    }

    static boolean isValidKey(String key) {
        return key.matches("[\\x21-\\x7E]{16,200}");
    }

    SyncCodec.Response sync(HttpUrl address, String key, long since, List<SyncRecord> pending)
            throws LookupException {
        Request request = new Request.Builder().url(endpoint(address, "v1/sync").build())
                .header("Authorization", "Bearer " + key)
                .post(RequestBody.create(SyncCodec.request(since, pending), JSON)).build();
        try {
            return SyncCodec.parseResponse(http.fetch(request, FamilyServer.NAME, MAX_BYTES));
        } catch (JsonParseException e) {
            throw new LookupException("Der Familienserver antwortet anders als erwartet.");
        }
    }
}
