package io.github.greenjoshi.spieleinfach.data.sync;

import java.util.List;
import java.util.concurrent.ExecutorService;

import javax.inject.Inject;
import javax.inject.Singleton;

import io.github.greenjoshi.spieleinfach.data.remote.LookupException;
import io.github.greenjoshi.spieleinfach.reminder.LoanReminders;
import okhttp3.HttpUrl;

/** Ablauf des Abgleichs mit dem Familienserver. */
@Singleton
public class SyncRepository {
    /** Ein Durchlauf kann neue Änderungen auslösen, etwa durch zusammengelegte Tags. */
    private static final int MAX_ROUNDS = 4;
    private final SyncStore store;
    private final SyncClient client;
    private final SyncSettings settings;
    private final LoanReminders reminders;
    private final ExecutorService executor;

    @Inject
    public SyncRepository(SyncStore store, SyncClient client, SyncSettings settings, LoanReminders reminders,
                          ExecutorService executor) {
        this.store = store;
        this.client = client;
        this.settings = settings;
        this.reminders = reminders;
        this.executor = executor;
    }

    /** Liefert false, wenn Adresse oder Schlüssel nicht brauchbar sind. */
    public boolean connect(String address, String key) {
        HttpUrl url = SyncClient.parseAddress(address);
        if (url == null || !SyncClient.isValidKey(key.trim())) {
            return false;
        }
        settings.connect(url.toString(), key.trim());
        syncNow();
        return true;
    }

    /** Die Spiele bleiben auf dem Handy und auf dem Server. */
    public void disconnect() {
        settings.disconnect();
    }

    public void syncNow() {
        executor.execute(this::sync);
    }

    /** Hält eigene Änderungen mit ihrer Uhrzeit fest. Liefert true, wenn etwas zum Server muss. */
    boolean captureChanges() {
        return settings.isConnected() && !store.capture().isEmpty();
    }

    /** Liefert false, wenn ein späterer Versuch sinnvoll ist. */
    synchronized boolean sync() {
        HttpUrl address = SyncClient.parseAddress(settings.address());
        String key = settings.key();
        if (address == null) {
            return true;
        }
        settings.started();
        String error = null;
        try {
            for (int round = 0; round < MAX_ROUNDS; round++) {
                if (syncOnce(address, key)) {
                    break;
                }
            }
        } catch (LookupException e) {
            error = e.getMessage();
        }
        if (address.equals(SyncClient.parseAddress(settings.address())) && key.equals(settings.key())) {
            settings.finished(error);
        }
        return error == null;
    }

    /** Liefert true, wenn beide Seiten auf demselben Stand sind. */
    private boolean syncOnce(HttpUrl address, String key) throws LookupException {
        String library = settings.library();
        long since = settings.revision();
        List<SyncRecord> pending = store.capture();
        if (library.isEmpty()) {
            store.markAllPending();
            pending = store.capture();
        }
        SyncCodec.Response response = client.sync(address, key, since, pending);
        if (!settings.isConnected()) {
            return true; // Inzwischen getrennt
        }
        if (!library.isEmpty() && !library.equals(response.library()) || response.revision() < since) {
            // Anderer oder zurückgesetzter Server: noch mal von vorn zusammenführen.
            settings.savePosition("", 0);
            return false;
        }
        store.apply(pending, response.changes()).forEach(reminders::dismiss);
        settings.savePosition(response.library(), response.revision());
        settings.saveOffers(response.bgg(), response.gameUpc(), response.invites());
        reminders.planNext();
        return store.capture().isEmpty();
    }
}
