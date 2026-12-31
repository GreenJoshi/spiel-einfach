package io.github.greenjoshi.spieleinfach.data.sync;

import androidx.annotation.Nullable;

import javax.inject.Inject;
import javax.inject.Singleton;

import io.github.greenjoshi.spieleinfach.data.remote.LookupException;
import okhttp3.HttpUrl;
import okhttp3.Request;
import okhttp3.RequestBody;

/** Was der Familienserver außer dem Abgleich anbietet; der Schlüssel des Handys gilt auch dafür. */
@Singleton
public class FamilyServer {
    public static final String NAME = "Der Familienserver";
    private final SyncSettings settings;

    @Inject
    public FamilyServer(SyncSettings settings) {
        this.settings = settings;
    }

    /** Der Server hat einen Token für BoardGameGeek und fragt im Auftrag der Handys. */
    public boolean offersBgg() {
        return settings.offersBgg();
    }

    /** Der Server hat einen Schlüssel für GameUPC. */
    public boolean offersGameUpc() {
        return settings.offersGameUpc();
    }

    /** query ist schon kodiert. */
    public Request get(String path, @Nullable String query) throws LookupException {
        HttpUrl address = SyncClient.parseAddress(settings.address());
        if (address == null) {
            throw new LookupException("Dieses Handy ist nicht mit dem Familienserver verbunden.");
        }
        return new Request.Builder().url(SyncClient.endpoint(address, path).encodedQuery(query).build())
                .header("Authorization", "Bearer " + settings.key()).build();
    }

    /** Alle Angaben stehen in query, schon kodiert. */
    public Request post(String path, String query) throws LookupException {
        return get(path, query).newBuilder().post(RequestBody.create(new byte[0])).build();
    }
}
