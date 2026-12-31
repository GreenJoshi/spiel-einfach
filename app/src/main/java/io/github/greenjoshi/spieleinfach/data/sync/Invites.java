package io.github.greenjoshi.spieleinfach.data.sync;

import android.net.Uri;

import androidx.annotation.Nullable;

import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.inject.Inject;
import javax.inject.Singleton;

import io.github.greenjoshi.spieleinfach.data.remote.HttpFetcher;
import io.github.greenjoshi.spieleinfach.data.remote.LookupException;
import okhttp3.HttpUrl;
import okhttp3.Request;
import okhttp3.RequestBody;

/**
 * Lädt ein weiteres Handy in die gemeinsame Bibliothek ein. Verschickt wird nie ein Zugangsschlüssel, sondern ein
 * Code, der einmal gilt; das neue Handy tauscht ihn beim Server gegen einen eigenen Schlüssel.
 */
@Singleton
public class Invites {
    private static final String PAGE = "einladung";
    private static final Pattern LINK = Pattern.compile("https?://[^\\s#]+#[A-Za-z0-9_-]+");
    private static final int NAME_TAKEN = 409;
    private static final int INVALID = 410;
    private final HttpFetcher http;
    private final FamilyServer server;
    private final SyncSettings settings;
    private final SyncRepository sync;
    private final ExecutorService executor;

    /** Was in einer Einladung steht. */
    public record Target(String address, String code) {
        /** Zum Prüfen, bevor die eigenen Spiele dorthin gehen. */
        public String host() {
            return HttpUrl.get(address).host();
        }
    }

    @Inject
    public Invites(HttpFetcher http, FamilyServer server, SyncSettings settings, SyncRepository sync,
                   ExecutorService executor) {
        this.http = http;
        this.server = server;
        this.settings = settings;
        this.sync = sync;
        this.executor = executor;
    }

    /** Die Rückmeldungen kommen nicht im Hauptthread. Eine neue Einladung ersetzt die alte mit demselben Namen. */
    public void create(String name, Consumer<Invite> onCreated, Consumer<String> onError) {
        run(() -> {
            Request request = server.post("v1/invites/add", "name=" + Uri.encode(name));
            GuestLinks.Created created = GuestLinks.parseCreated(http.fetch(request, FamilyServer.NAME));
            onCreated.accept(new Invite(name, created.expiresAt(), url(settings.address(), created.key())));
        }, onError);
    }

    public void withdraw(Invite invite, Runnable onDone, Consumer<String> onError) {
        run(() -> {
            http.fetch(server.post("v1/invites/remove", "name=" + Uri.encode(invite.name())), FamilyServer.NAME);
            onDone.run();
        }, onError);
    }

    /** Nimmt eine Einladung an und gleicht gleich ab. */
    public void join(Target target, Runnable onDone, Consumer<String> onError) {
        run(() -> {
            HttpUrl address = SyncClient.parseAddress(target.address());
            if (address == null || settings.isConnected()) {
                throw new LookupException("Dieses Handy ist schon verbunden.");
            }
            Request request = new Request.Builder().url(SyncClient.endpoint(address, "v1/join").build())
                    .header("Authorization", "Bearer " + target.code()).post(RequestBody.create(new byte[0])).build();
            if (!sync.connect(target.address(), parseKey(http.fetch(request, FamilyServer.NAME)))) {
                throw new JsonParseException("Ungültiger Schlüssel");
            }
            onDone.run();
        }, onError);
    }

    /** Findet die Einladung auch in einer ganzen Nachricht; null, wenn keine brauchbare darin steht. */
    @Nullable
    public static Target parse(@Nullable String text) {
        Matcher link = LINK.matcher(text == null ? "" : text);
        while (link.find()) {
            String[] parts = link.group().split("#");
            HttpUrl page = SyncClient.parseAddress(parts[0]);
            if (page != null && page.pathSegments().get(page.pathSize() - 1).equals(PAGE)
                    && SyncClient.isValidKey(parts[1])) {
                return new Target(page.newBuilder().removePathSegment(page.pathSize() - 1).build().toString(), parts[1]);
            }
        }
        return null;
    }

    /** Hinter dem # taucht der Code in keinem Serverprotokoll auf, falls jemand den Link im Browser öffnet. */
    static String url(String address, String code) throws LookupException {
        HttpUrl server = SyncClient.parseAddress(address);
        if (server == null) {
            throw new LookupException("Dieses Handy ist nicht mit dem Familienserver verbunden.");
        }
        return SyncClient.endpoint(server, PAGE).fragment(code).build().toString();
    }

    static String parseKey(String json) throws JsonParseException {
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            return root.get("key").getAsString();
        } catch (IllegalStateException | NullPointerException | UnsupportedOperationException | ClassCastException e) {
            throw new JsonParseException(e);
        }
    }

    private interface Task {
        void run() throws LookupException;
    }

    private void run(Task task, Consumer<String> onError) {
        executor.execute(() -> {
            try {
                task.run();
            } catch (LookupException e) {
                onError.accept(describe(e));
            } catch (JsonParseException e) {
                onError.accept("Der Familienserver antwortet anders als erwartet.");
            }
        });
    }

    private static String describe(LookupException e) {
        return switch (e.status()) {
            case NAME_TAKEN -> "Ein Handy mit diesem Namen gibt es schon.";
            case INVALID -> "Die Einladung ist abgelaufen oder schon benutzt. Lass dir eine neue schicken.";
            default -> e.getMessage();
        };
    }
}
