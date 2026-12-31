package io.github.greenjoshi.spieleinfach.data.sync;

import android.net.Uri;

import androidx.annotation.Nullable;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import javax.inject.Inject;
import javax.inject.Singleton;

import io.github.greenjoshi.spieleinfach.data.remote.HttpFetcher;
import io.github.greenjoshi.spieleinfach.data.remote.LookupException;
import okhttp3.HttpUrl;

/** Legt auf dem Familienserver Links an, mit denen Freunde die Spiele im Browser ansehen. */
@Singleton
public class GuestLinks {
    private final HttpFetcher http;
    private final FamilyServer server;
    private final SyncSettings settings;
    private final ExecutorService executor;

    /** Der frisch angelegte Zugang. */
    record Created(String key, long expiresAt) {
    }

    @Inject
    public GuestLinks(HttpFetcher http, FamilyServer server, SyncSettings settings, ExecutorService executor) {
        this.http = http;
        this.server = server;
        this.settings = settings;
        this.executor = executor;
    }

    /** Die Rückmeldungen kommen nicht im Hauptthread. */
    public void load(Consumer<List<GuestLink>> onLoaded, Consumer<String> onError) {
        run(() -> onLoaded.accept(fetch()), onError);
    }

    public void add(String name, int days, Consumer<GuestLink> onCreated, Consumer<String> onError) {
        run(() -> {
            Created created = parseCreated(http.fetch(
                    server.post("v1/guests/add", "name=" + Uri.encode(name) + "&days=" + days), FamilyServer.NAME));
            settings.saveGuestKey(name, created.key());
            onCreated.accept(new GuestLink(name, created.expiresAt(), url(settings.address(), created.key())));
        }, onError);
    }

    public void remove(String name, Runnable onRemoved, Consumer<String> onError) {
        run(() -> {
            http.fetch(server.post("v1/guests/remove", "name=" + Uri.encode(name)), FamilyServer.NAME);
            settings.forgetGuestKey(name);
            onRemoved.run();
        }, onError);
    }

    private List<GuestLink> fetch() throws LookupException {
        return parseList(http.fetch(server.get("v1/guests", null), FamilyServer.NAME)).entrySet().stream()
                .map(guest -> new GuestLink(guest.getKey(), guest.getValue(),
                        url(settings.address(), settings.guestKey(guest.getKey())))).collect(Collectors.toList());
    }

    private interface Task {
        void run() throws LookupException;
    }

    private void run(Task task, Consumer<String> onError) {
        executor.execute(() -> {
            try {
                task.run();
            } catch (LookupException e) {
                onError.accept(e.getMessage());
            } catch (JsonParseException e) {
                onError.accept("Der Familienserver antwortet anders als erwartet.");
            }
        });
    }

    /** Hinter dem # bleibt der Schlüssel im Browser und taucht in keinem Serverprotokoll auf. */
    @Nullable
    static String url(String address, @Nullable String key) {
        HttpUrl server = SyncClient.parseAddress(address);
        return server == null || key == null ? null : SyncClient.endpoint(server, "gast").fragment(key).build().toString();
    }

    /** Name und Ablauf in Millisekunden. */
    static Map<String, Long> parseList(String json) throws JsonParseException {
        try {
            Map<String, Long> guests = new LinkedHashMap<>();
            for (JsonElement element : JsonParser.parseString(json).getAsJsonObject().getAsJsonArray("guests")) {
                JsonObject guest = element.getAsJsonObject();
                guests.put(guest.get("name").getAsString(), guest.get("expires").getAsLong() * 1000);
            }
            return guests;
        } catch (IllegalStateException | NullPointerException | NumberFormatException
                 | UnsupportedOperationException | ClassCastException e) {
            throw new JsonParseException(e);
        }
    }

    static Created parseCreated(String json) throws JsonParseException {
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            String key = root.get("key").getAsString();
            if (!SyncClient.isValidKey(key)) {
                throw new JsonParseException("Ungültiger Schlüssel");
            }
            return new Created(key, root.get("expires").getAsLong() * 1000);
        } catch (IllegalStateException | NullPointerException | NumberFormatException
                 | UnsupportedOperationException | ClassCastException e) {
            throw new JsonParseException(e);
        }
    }
}
