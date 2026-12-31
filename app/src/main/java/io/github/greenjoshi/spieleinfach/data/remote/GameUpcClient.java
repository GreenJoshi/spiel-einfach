package io.github.greenjoshi.spieleinfach.data.remote;

import android.util.Log;

import androidx.annotation.Nullable;

import com.google.gson.JsonObject;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import javax.inject.Inject;
import javax.inject.Singleton;

import io.github.greenjoshi.spieleinfach.data.sync.FamilyServer;
import io.github.greenjoshi.spieleinfach.domain.GameCandidate;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;

/** Findet zu einem Barcode passende Spiele (gameupc.com) und meldet zurück, welches es war. */
@Singleton
public class GameUpcClient {
    /** Öffentlicher Schlüssel des Testservers, so in der GameUPC-Dokumentation veröffentlicht. */
    private static final String PUBLIC_TEST_KEY = "test_test_test_test_test";
    private static final String NAME = "GameUPC";
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private final HttpFetcher http;
    private final GameUpcKey key;
    private final FamilyServer server;
    /** Gescannt, aber bei GameUPC noch nicht bestätigt. */
    private final Set<String> unconfirmed = ConcurrentHashMap.newKeySet();
    /** Die von Hand gewählte Ausgabe je Barcode. */
    private final Map<String, Integer> editions = new ConcurrentHashMap<>();

    @Inject
    public GameUpcClient(HttpFetcher http, GameUpcKey key, FamilyServer server) {
        this.server = server;
        this.http = http;
        this.key = key;
    }

    /** Mit eigenem Schlüssel oder über den Familienserver; sonst bleiben nur die Testdaten. */
    public boolean isConfigured() {
        return key.isPresent() || isByServer();
    }

    public boolean isByServer() {
        return !key.isPresent() && server.offersGameUpc();
    }

    public List<GameCandidate> findByEan(String ean) throws LookupException {
        String json = isByServer() ? askServer("find", "ean=" + ean)
                : http.fetch(own("upc", ean).build(), NAME);
        editions.remove(ean);
        List<GameCandidate> found = GameUpcParser.parse(json);
        if (GameUpcParser.isVerified(json)) {
            unconfirmed.remove(ean);
        } else {
            unconfirmed.add(ean);
        }
        return found;
    }

    /** editionId null = keine bestimmte Ausgabe. */
    public void chooseEdition(String ean, @Nullable Integer editionId) {
        if (editionId == null) {
            editions.remove(ean);
        } else {
            editions.put(ean, editionId);
        }
    }

    /** Hilft anderen beim Scannen. Nur für eben gescannte Barcodes, ein Tippfehler würde sonst alle stören. */
    public void confirm(String ean, int bggId) throws LookupException {
        Integer edition = editions.remove(ean);
        if (!unconfirmed.remove(ean) && edition == null) {
            return;
        }
        if (isByServer()) {
            String query = "ean=" + ean + "&game=" + bggId + (edition == null ? "" : "&edition=" + edition);
            http.fetch(server.post("v1/gameupc/confirm", query), FamilyServer.NAME);
        } else {
            confirmDirectly(ean, String.valueOf(bggId), edition);
        }
        Log.i("GameUpcClient", edition == null ? "Spiel bestätigt" : "Ausgabe bestätigt");
    }

    private void confirmDirectly(String ean, String game, @Nullable Integer edition) throws LookupException {
        JsonObject body = new JsonObject();
        body.addProperty("user_id", key.userId());
        // Mit der Ausgabe gilt auch das Spiel als bestätigt.
        http.fetch((edition == null ? own("upc", ean, "bgg_id", game)
                : own("upc", ean, "bgg_id", game, "version", edition.toString()))
                .post(RequestBody.create(body.toString(), JSON)).build(), NAME);
    }

    /** Der Dienst schläft, wenn ihn niemand nutzt; geweckt antwortet er auf den ersten Barcode schneller. */
    public void warmUp() throws LookupException {
        if (isByServer()) {
            askServer("warmup", null);
        } else {
            http.fetch(own("warmup").build(), NAME);
        }
    }

    /** Wirft eine Ausnahme, wenn GameUPC den Schlüssel nicht annimmt. */
    public void check(String candidate) throws LookupException {
        http.fetch(request("v1", candidate, "warmup").build(), NAME);
    }

    private String askServer(String action, @Nullable String query) throws LookupException {
        return http.fetch(server.get("v1/gameupc/" + action, query), FamilyServer.NAME);
    }

    private Request.Builder own(String... path) {
        return key.isPresent() ? request("v1", key.get(), path) : request("test", PUBLIC_TEST_KEY, path);
    }

    static Request.Builder request(String stage, String apiKey, String... path) {
        HttpUrl.Builder url = new HttpUrl.Builder().scheme("https").host("api.gameupc.com").addPathSegment(stage);
        for (String segment : path) {
            url.addPathSegment(segment);
        }
        return new Request.Builder().url(url.build()).header("x-api-key", apiKey);
    }
}
