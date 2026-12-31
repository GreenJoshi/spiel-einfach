package io.github.greenjoshi.spieleinfach.data.remote;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.inject.Inject;
import javax.inject.Singleton;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/** Schickt Anfragen per HTTPS, begrenzt die Größe und übersetzt Fehler ins Deutsche. */
@Singleton
public class HttpFetcher {
    private static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final long RETRY_AFTER_MS = 2000;
    private static final long BLOCK_PAUSE_MS = 60 * 60 * 1000;
    private final OkHttpClient client;
    /** Wer eine Anfrage ohne Zugangsdaten verbietet, wird eine Stunde lang nicht mehr gefragt. */
    private final Map<String, Long> blockedUntil = new ConcurrentHashMap<>();

    @Inject
    public HttpFetcher(OkHttpClient client) {
        this.client = client;
    }

    /** Kostenlose Dienste lehnen gelegentlich kurz ab; meist klappt es beim zweiten Mal. */
    private Response execute(Request request) throws IOException {
        Response response = client.newCall(request).execute();
        if (response.code() != 429) {
            return response;
        }
        response.close();
        try {
            Thread.sleep(RETRY_AFTER_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException(e);
        }
        return client.newCall(request).execute();
    }

    private static LookupException blocked(String sourceName) {
        return new LookupException(sourceName + " lässt die App gerade nicht zu.");
    }

    public String fetch(Request request, String sourceName) throws LookupException {
        return fetch(request, sourceName, MAX_BYTES);
    }

    public String fetch(Request request, String sourceName, long maxBytes) throws LookupException {
        if (blockedUntil.getOrDefault(request.url().host(), 0L) > System.currentTimeMillis()) {
            throw blocked(sourceName);
        }
        try (Response response = execute(request)) {
            switch (response.code()) {
                case 200:
                    break;
                case 401:
                case 403:
                    if (response.code() == 403 && request.header("Authorization") == null
                            && request.header("x-api-key") == null) {
                        blockedUntil.put(request.url().host(), System.currentTimeMillis() + BLOCK_PAUSE_MS);
                        throw blocked(sourceName);
                    }
                    throw new LookupException(sourceName + " lehnt den Zugang ab. Bitte Zugangsdaten prüfen.");
                case 429:
                    throw new LookupException(sourceName + " ist gerade überlastet. Bitte gleich noch mal versuchen.");
                default:
                    throw new LookupException(sourceName + " antwortet nicht richtig (Fehler " + response.code() + ").",
                            response.code());
            }
            if (response.body().source().request(maxBytes + 1)) {
                throw new LookupException("Die Antwort von " + sourceName + " ist zu groß.");
            }
            return response.body().string();
        } catch (LookupException e) {
            throw e;
        } catch (IOException e) {
            throw new LookupException(sourceName + " ist nicht erreichbar. Besteht eine Internetverbindung?");
        }
    }
}
