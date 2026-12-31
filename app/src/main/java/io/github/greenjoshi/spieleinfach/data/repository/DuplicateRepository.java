package io.github.greenjoshi.spieleinfach.data.repository;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MediatorLiveData;
import androidx.lifecycle.MutableLiveData;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import javax.inject.Inject;
import javax.inject.Singleton;

import dagger.hilt.android.qualifiers.ApplicationContext;
import io.github.greenjoshi.spieleinfach.data.local.AppDatabase;
import io.github.greenjoshi.spieleinfach.data.local.GameDao;
import io.github.greenjoshi.spieleinfach.domain.Duplicates;
import io.github.greenjoshi.spieleinfach.domain.Game;

/** Findet doppelte Spiele und legt sie auf Wunsch zusammen. Von selbst ändert sich nichts. */
@Singleton
public class DuplicateRepository {
    private static final String KEPT = "kept";
    private final AppDatabase database;
    private final GameDao dao;
    private final LoanRepository loans;
    private final ExecutorService executor;
    private final SharedPreferences preferences;
    private final MediatorLiveData<List<List<Game>>> duplicates = new MediatorLiveData<>();
    private final MutableLiveData<Boolean> noticeClosed = new MutableLiveData<>(false);
    private final MutableLiveData<Set<String>> kept;

    @Inject
    public DuplicateRepository(@ApplicationContext Context context, AppDatabase database, GameDao dao,
                               LoanRepository loans, ExecutorService executor) {
        this.database = database;
        this.dao = dao;
        this.loans = loans;
        this.executor = executor;
        preferences = context.getSharedPreferences("duplicates", Context.MODE_PRIVATE);
        kept = new MutableLiveData<>(preferences.getStringSet(KEPT, Set.of()));
        LiveData<List<Game>> games = dao.observeAll();
        duplicates.addSource(games, all -> show(all, kept.getValue()));
        duplicates.addSource(kept, keys -> show(games.getValue(), keys));
    }

    private void show(List<Game> games, Set<String> keys) {
        if (games != null) {
            duplicates.setValue(Duplicates.find(games.stream().filter(game -> !SampleGames.isSample(game))
                            .collect(Collectors.toList())).stream()
                    .filter(group -> !keys.contains(Duplicates.key(group))).collect(Collectors.toList()));
        }
    }

    /** Gruppen gleicher Spiele, ohne die absichtlich mehrfachen. */
    public LiveData<List<List<Game>>> getDuplicates() {
        return duplicates;
    }

    /** Der Hinweis wurde geschlossen; beim nächsten Start der App kommt er wieder. */
    public LiveData<Boolean> isNoticeClosed() {
        return noticeClosed;
    }

    public void closeNotice() {
        noticeClosed.setValue(true);
    }

    /** Das Spiel ist wirklich mehrfach da; dieses Handy fragt nicht mehr nach. */
    public void keepAll(List<Game> group) {
        Set<String> keys = new HashSet<>(kept.getValue());
        keys.add(Duplicates.key(group));
        preferences.edit().putStringSet(KEPT, keys).apply();
        kept.setValue(keys);
    }

    /** onDone bekommt false, wenn mehrere Exemplare verliehen sind; dann bleibt alles, wie es ist. */
    public void merge(List<Game> group, Consumer<Boolean> onDone) {
        List<String> ids = group.stream().map(game -> game.id).collect(Collectors.toList());
        executor.execute(() -> {
            boolean merged = database.runInTransaction(() -> mergeNow(ids));
            if (merged) {
                loans.planReminders();
            }
            onDone.accept(merged);
        });
    }

    private boolean mergeNow(List<String> ids) {
        if (dao.countLent(ids) > 1) {
            return false;
        }
        // Frisch gelesen: Der Abgleich kann inzwischen etwas geändert haben.
        List<Game> current = new ArrayList<>(ids.stream().map(dao::find).filter(Objects::nonNull)
                .filter(game -> game.givenAwayAt == null).collect(Collectors.toList()));
        if (current.size() < 2) {
            return true;
        }
        current = Duplicates.sort(current);
        Game game = current.get(0);
        for (Game other : current.subList(1, current.size())) {
            Duplicates.combine(game, other);
            dao.copyLabels(other.id, game.id);
            dao.copyFavorite(other.id, game.id);
            dao.movePlays(other.id, game.id);
            dao.moveLoan(other.id, game.id);
            dao.delete(other);
        }
        dao.save(game);
        return true;
    }
}
