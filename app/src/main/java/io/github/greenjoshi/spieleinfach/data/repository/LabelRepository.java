package io.github.greenjoshi.spieleinfach.data.repository;

import android.os.Handler;
import android.os.Looper;

import androidx.lifecycle.LiveData;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;

import javax.inject.Inject;
import javax.inject.Singleton;

import io.github.greenjoshi.spieleinfach.data.local.LabelDao;
import io.github.greenjoshi.spieleinfach.data.local.OneTimeTasks;
import io.github.greenjoshi.spieleinfach.data.sync.SyncStore;
import io.github.greenjoshi.spieleinfach.domain.GameLabel;
import io.github.greenjoshi.spieleinfach.domain.Label;
import io.github.greenjoshi.spieleinfach.domain.LabelWithCount;
import io.github.greenjoshi.spieleinfach.domain.Shelf;

/** Tags, Listen und Fächer. Rückmeldungen kommen im Hauptthread an. */
@Singleton
public class LabelRepository {
    private final LabelDao dao;
    private final SyncStore store;
    private final OneTimeTasks tasks;
    private final ExecutorService executor;
    private final Handler mainThread = new Handler(Looper.getMainLooper());

    @Inject
    public LabelRepository(LabelDao dao, SyncStore store, OneTimeTasks tasks, ExecutorService executor) {
        this.store = store;
        this.tasks = tasks;
        this.dao = dao;
        this.executor = executor;
    }

    /** Nur beim ersten Mal; gelöschte Fächer kommen nicht wieder. */
    public void createDefaultShelves() {
        executor.execute(() -> tasks.run("shelves", () -> store.addDefaults(Shelf.defaults())));
    }

    public LiveData<List<LabelWithCount>> observeAll() {
        return dao.observeAll();
    }

    public LiveData<List<GameLabel>> observeLinks() {
        return dao.observeLinks();
    }

    /** Tags vor Listen, jeweils nach Namen. */
    public LiveData<List<Label>> observeLabelsOf(String gameId) {
        return dao.observeLabelsOf(gameId);
    }

    public void loadLabelIds(String gameId, Consumer<Set<String>> onLoaded) {
        executor.execute(() -> {
            Set<String> ids = new HashSet<>(dao.labelIdsOf(gameId));
            mainThread.post(() -> onLoaded.accept(ids));
        });
    }

    public void create(Label.Kind kind, String name, Consumer<String> onCreated) {
        Label label = new Label();
        label.kind = kind;
        label.name = name;
        executor.execute(() -> {
            String id = dao.createOrFind(label);
            mainThread.post(() -> onCreated.accept(id));
        });
    }

    public void rename(String id, String name, Consumer<Boolean> onDone) {
        executor.execute(() -> {
            boolean renamed = dao.rename(id, name) > 0;
            mainThread.post(() -> onDone.accept(renamed));
        });
    }

    public void delete(String id) {
        executor.execute(() -> dao.delete(id));
    }

    public void setGames(String labelId, Collection<String> gameIds) {
        executor.execute(() -> dao.setGamesOfLabel(labelId, gameIds));
    }
}
