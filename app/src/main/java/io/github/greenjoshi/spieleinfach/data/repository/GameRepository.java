package io.github.greenjoshi.spieleinfach.data.repository;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.function.Consumer;

import javax.inject.Inject;
import javax.inject.Singleton;

import io.github.greenjoshi.spieleinfach.data.local.AppDatabase;
import io.github.greenjoshi.spieleinfach.data.local.GameDao;
import io.github.greenjoshi.spieleinfach.domain.Category;
import io.github.greenjoshi.spieleinfach.domain.Game;

@Singleton
public class GameRepository {
    private final AppDatabase database;
    private final GameDao dao;
    private final ExecutorService executor;

    @Inject
    public GameRepository(AppDatabase database, GameDao dao, ExecutorService executor) {
        this.database = database;
        this.dao = dao;
        this.executor = executor;
    }

    public LiveData<List<Game>> observeAll() {
        return dao.observeAll();
    }

    public LiveData<List<Game>> observeGivenAway() {
        return dao.observeGivenAway();
    }

    /** givenAway false holt das Spiel zurück in die Sammlung. */
    public void setGivenAway(String gameId, boolean givenAway) {
        executor.execute(() -> dao.setGivenAway(gameId, givenAway ? System.currentTimeMillis() : null));
    }

    /** Liefert null, sobald das Spiel gelöscht ist. */
    public LiveData<Game> observe(String id) {
        return dao.observe(id);
    }

    /** Speichert Spiel und Zuordnungen gemeinsam; labelIds null lässt die Zuordnungen unverändert. */
    public void save(Game game, @Nullable Set<String> labelIds) {
        executor.execute(() -> database.runInTransaction(() -> {
            dao.save(game);
            if (labelIds != null) {
                database.labelDao().setLabelsOfGame(game.id, labelIds);
            }
        }));
    }

    /** Ändert den aktuellen Stand; so gehen Änderungen nicht verloren, die inzwischen dazukamen. */
    public void change(String gameId, Consumer<Game> change) {
        executor.execute(() -> database.runInTransaction(() -> {
            Game game = dao.find(gameId);
            if (game != null) {
                change.accept(game);
                dao.save(game);
            }
        }));
    }

    /** Weist mehreren Spielen dasselbe zu oder nimmt es ihnen; alles andere bleibt, wie es ist. */
    public void assign(Set<String> gameIds, Set<Category> added, Set<Category> removed,
                       Set<String> addedLabels, Set<String> removedLabels) {
        executor.execute(() -> database.runInTransaction(() -> {
            for (String gameId : gameIds) {
                Game game = dao.find(gameId);
                if (game == null) {
                    continue;
                }
                Set<Category> categories = new TreeSet<>(Category.parse(game.categories));
                if (categories.addAll(added) | categories.removeAll(removed)) {
                    dao.setCategories(gameId, Category.format(categories));
                }
                database.labelDao().changeLabelsOfGame(gameId, addedLabels, removedLabels);
            }
        }));
    }

    public void delete(Set<String> gameIds) {
        executor.execute(() -> database.runInTransaction(() -> gameIds.stream().map(dao::find)
                .filter(Objects::nonNull).forEach(dao::delete)));
    }

    /** IDs der Lieblingsspiele auf diesem Handy. */
    public LiveData<List<String>> observeFavorites() {
        return dao.observeFavorites();
    }

    public void setFavorite(String gameId, boolean favorite) {
        executor.execute(() -> {
            if (favorite) {
                dao.addFavorite(gameId);
            } else {
                dao.removeFavorite(gameId);
            }
        });
    }

    public void delete(Game game) {
        executor.execute(() -> dao.delete(game));
    }
}
