package io.github.greenjoshi.spieleinfach.data.local;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Query;
import androidx.room.Upsert;

import java.util.List;

import io.github.greenjoshi.spieleinfach.domain.Game;

@Dao
public interface GameDao {
    /** Upsert statt REPLACE: REPLACE würde später verknüpfte Tags, Listen und Verleihe löschen. */
    @Upsert
    void save(Game game);

    @Delete
    void delete(Game game);

    @Query("DELETE FROM games WHERE id LIKE :prefix || '%'")
    void deleteByIdPrefix(String prefix);

    /** Die Sammlung, ohne weitergegebene Spiele. */
    @Query("SELECT * FROM games WHERE givenAwayAt IS NULL ORDER BY title COLLATE LOCALIZED")
    LiveData<List<Game>> observeAll();

    @Query("SELECT * FROM games WHERE givenAwayAt IS NOT NULL ORDER BY title COLLATE LOCALIZED")
    LiveData<List<Game>> observeGivenAway();

    @Query("UPDATE games SET givenAwayAt = :time WHERE id = :id")
    void setGivenAway(String id, @Nullable Long time);

    @Query("SELECT * FROM games WHERE id = :id")
    LiveData<Game> observe(String id);

    @Nullable
    @Query("SELECT * FROM games WHERE id = :id")
    Game find(String id);

    /** Für die Aktualisierung, ohne weitergegebene Spiele und Beispiele. */
    @Query("SELECT * FROM games WHERE givenAwayAt IS NULL AND id NOT LIKE 'sample-%' ORDER BY title COLLATE LOCALIZED")
    List<Game> findOwn();

    @Query("SELECT gameId FROM favorites JOIN games ON games.id = gameId WHERE givenAwayAt IS NULL")
    LiveData<List<String>> observeFavorites();

    /** Ohne Wirkung, falls das Spiel inzwischen gelöscht ist. */
    @Query("INSERT OR IGNORE INTO favorites (gameId) SELECT id FROM games WHERE id = :gameId")
    void addFavorite(String gameId);

    @Query("DELETE FROM favorites WHERE gameId = :gameId")
    void removeFavorite(String gameId);

    /** Bevorzugt ein Spiel, das noch da ist. */
    @Nullable
    @Query("SELECT * FROM games WHERE ean = :ean ORDER BY givenAwayAt IS NOT NULL LIMIT 1")
    Game findByEan(String ean);

    @Nullable
    @Query("SELECT * FROM games WHERE bggId = :bggId ORDER BY givenAwayAt IS NOT NULL LIMIT 1")
    Game findByBggId(int bggId);

    @Query("SELECT COUNT(*) FROM loans WHERE gameId IN (:gameIds)")
    int countLent(List<String> gameIds);

    /** Tags und Listen kommen dazu; ein Fach nur, wenn das Spiel noch in keinem steht. */
    @Query("INSERT OR IGNORE INTO game_labels (gameId, labelId) SELECT :to, labelId FROM game_labels "
            + "JOIN labels ON labels.id = labelId WHERE gameId = :from AND (kind != 'SHELF' OR NOT EXISTS ("
            + "SELECT 1 FROM game_labels own JOIN labels shelf ON shelf.id = own.labelId "
            + "WHERE own.gameId = :to AND shelf.kind = 'SHELF'))")
    void copyLabels(String from, String to);

    @Query("INSERT OR IGNORE INTO favorites (gameId) SELECT :to FROM favorites WHERE gameId = :from")
    void copyFavorite(String from, String to);

    @Query("UPDATE plays SET gameId = :to WHERE gameId = :from")
    void movePlays(String from, String to);

    @Query("UPDATE loans SET gameId = :to WHERE gameId = :from")
    void moveLoan(String from, String to);

    @Query("UPDATE games SET categories = :categories WHERE id = :id")
    void setCategories(String id, String categories);

    /** Spiele mit fehlenden Eckdaten oder, auf Wunsch, ohne Beschreibung, für die BGG noch nie gefragt wurde. */
    @Query("SELECT * FROM games WHERE bggId IS NOT NULL AND detailsCheckedAt IS NULL "
            + "AND (minPlayers IS NULL OR minMinutes IS NULL OR minAge IS NULL OR categories IS NULL "
            + "OR :withDescription AND description IS NULL)")
    List<Game> findUnchecked(boolean withDescription);

    /** Früher wurde die Beschreibung nicht mitgelesen; diese Spiele sind noch einmal dran. */
    @Query("UPDATE games SET detailsCheckedAt = NULL WHERE bggId IS NOT NULL AND description IS NULL")
    void askAgainForDescriptions();

    @Query("UPDATE games SET detailsCheckedAt = :now WHERE bggId IN (:bggIds)")
    void markChecked(List<Integer> bggIds, long now);

    /** Füllt nur leere Felder, eigene Eingaben bleiben erhalten. */
    @Query("UPDATE games SET minPlayers = COALESCE(minPlayers, :minPlayers), "
            + "maxPlayers = COALESCE(maxPlayers, :maxPlayers), "
            + "bestPlayers = COALESCE(bestPlayers, :bestPlayers), "
            + "minMinutes = COALESCE(minMinutes, :minMinutes), "
            + "maxMinutes = COALESCE(maxMinutes, :maxMinutes), "
            + "minAge = COALESCE(minAge, :minAge), "
            + "complexity = COALESCE(complexity, :complexity), "
            + "categories = COALESCE(categories, :categories), "
            + "descriptionUrl = CASE WHEN description IS NULL THEN :descriptionUrl ELSE descriptionUrl END, "
            + "description = COALESCE(description, :description), "
            + "cooperative = MAX(cooperative, :cooperative) WHERE bggId = :bggId")
    void fillGaps(int bggId, Integer minPlayers, Integer maxPlayers, String bestPlayers, Integer minMinutes,
                  Integer maxMinutes, Integer minAge, Double complexity, String categories, boolean cooperative,
                  String description, String descriptionUrl);
}
