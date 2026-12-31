package io.github.greenjoshi.spieleinfach.ui;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import java.util.concurrent.ExecutorService;

import javax.inject.Inject;

import dagger.hilt.android.lifecycle.HiltViewModel;
import io.github.greenjoshi.spieleinfach.data.remote.BggClient;
import io.github.greenjoshi.spieleinfach.data.remote.BggToken;
import io.github.greenjoshi.spieleinfach.data.remote.GameUpcClient;
import io.github.greenjoshi.spieleinfach.data.remote.GameUpcKey;
import io.github.greenjoshi.spieleinfach.data.remote.LookupException;
import io.github.greenjoshi.spieleinfach.data.remote.StoredKey;
import io.github.greenjoshi.spieleinfach.data.repository.LookupRepository;

/** Trägt Zugangsdaten ein; gespeichert werden sie erst, wenn sie nachweislich funktionieren. */
@HiltViewModel
public class SourcesViewModel extends ViewModel {
    /** byServer: Der Familienserver fragt BoardGameGeek, ein eigener Token ist nicht nötig. */
    record Access(boolean configured, boolean byServer, boolean removable, boolean checking, @Nullable String error) {
    }

    private interface Check {
        void run(String key) throws LookupException;
    }

    private interface Publisher {
        void publish(boolean checking, @Nullable String error);
    }

    private final BggClient bgg;
    private final BggToken token;
    private final GameUpcClient gameUpc;
    private final GameUpcKey gameUpcKey;
    private final LookupRepository lookup;
    private final ExecutorService executor;
    private final MutableLiveData<Access> bggAccess = new MutableLiveData<>();
    private final MutableLiveData<Access> gameUpcAccess = new MutableLiveData<>();

    @Inject
    public SourcesViewModel(BggClient bgg, BggToken token, GameUpcClient gameUpc, GameUpcKey gameUpcKey,
                            LookupRepository lookup, ExecutorService executor) {
        this.bgg = bgg;
        this.token = token;
        this.gameUpc = gameUpc;
        this.gameUpcKey = gameUpcKey;
        this.lookup = lookup;
        this.executor = executor;
        publishBgg(false, null);
        publishGameUpc(false, null);
    }

    LiveData<Access> getBgg() {
        return bggAccess;
    }

    LiveData<Access> getGameUpc() {
        return gameUpcAccess;
    }

    void saveToken(String input) {
        save(input, token, bgg::check, this::publishBgg, lookup::completeSavedGames);
    }

    void removeToken() {
        token.remove();
        publishBgg(false, null);
    }

    void saveGameUpcKey(String input) {
        save(input, gameUpcKey, gameUpc::check, this::publishGameUpc, () -> { });
    }

    void removeGameUpcKey() {
        gameUpcKey.remove();
        publishGameUpc(false, null);
    }

    private void save(String input, StoredKey store, Check check, Publisher publisher, Runnable onSaved) {
        String candidate = input.trim();
        if (!StoredKey.isValid(candidate)) {
            publisher.publish(false, "Das sieht unvollständig aus. Bitte noch einmal ganz einfügen.");
            return;
        }
        publisher.publish(true, null);
        executor.execute(() -> {
            String error = null;
            try {
                check.run(candidate);
                if (!store.save(candidate)) {
                    error = "Das ließ sich auf diesem Handy nicht sicher speichern.";
                }
            } catch (LookupException e) {
                error = e.getMessage();
            }
            publisher.publish(false, error);
            if (error == null) {
                onSaved.run();
            }
        });
    }

    private void publishBgg(boolean checking, @Nullable String error) {
        bggAccess.postValue(new Access(bgg.isConfigured(), bgg.isConfigured() && !token.isPresent(),
                token.isEntered(), checking, error));
    }

    private void publishGameUpc(boolean checking, @Nullable String error) {
        gameUpcAccess.postValue(new Access(gameUpc.isConfigured(), gameUpc.isByServer(),
                gameUpcKey.isEntered(), checking, error));
    }
}
