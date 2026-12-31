package io.github.greenjoshi.spieleinfach.data.sync;

import androidx.annotation.Nullable;
import androidx.room.Dao;
import androidx.room.Query;
import androidx.room.Upsert;

import java.util.List;

import io.github.greenjoshi.spieleinfach.domain.Game;
import io.github.greenjoshi.spieleinfach.domain.GameLabel;
import io.github.greenjoshi.spieleinfach.domain.Label;
import io.github.greenjoshi.spieleinfach.domain.Loan;
import io.github.greenjoshi.spieleinfach.domain.Person;
import io.github.greenjoshi.spieleinfach.domain.Play;

/** Zugriff für den Abgleich. Beispielspiele (sample-…) bleiben auf dem Handy. */
@Dao
public interface SyncDao {
    @Query("SELECT * FROM games WHERE id NOT LIKE 'sample-%'")
    List<Game> games();

    @Query("SELECT * FROM labels")
    List<Label> labels();

    @Query("SELECT * FROM game_labels WHERE gameId NOT LIKE 'sample-%'")
    List<GameLabel> links();

    @Query("SELECT * FROM loans WHERE gameId NOT LIKE 'sample-%'")
    List<Loan> loans();

    @Query("SELECT * FROM people")
    List<Person> people();

    @Query("SELECT * FROM plays WHERE gameId NOT LIKE 'sample-%'")
    List<Play> plays();

    /** Persönlich, darum nur für die Sicherung und nicht für den Abgleich. */
    @Query("SELECT gameId FROM favorites WHERE gameId NOT LIKE 'sample-%'")
    List<String> favorites();

    /** Ohne Wirkung, falls es das Spiel nicht gibt. */
    @Query("INSERT OR IGNORE INTO favorites (gameId) SELECT id FROM games WHERE id = :gameId")
    void addFavorite(String gameId);

    @Query("SELECT * FROM sync_records")
    List<SyncRecord> records();

    @Query("SELECT * FROM sync_records WHERE pending = 1")
    List<SyncRecord> pending();

    @Upsert
    void save(List<SyncRecord> records);

    /** Nur, wenn der Eintrag nicht inzwischen wieder geändert wurde. */
    @Query("UPDATE sync_records SET pending = 0 WHERE type = :type AND id = :id AND updatedAt = :updatedAt")
    void markSent(SyncRecord.Type type, String id, long updatedAt);

    @Query("UPDATE sync_records SET pending = 1")
    void markAllPending();

    @Upsert
    void saveGame(Game game);

    @Upsert
    void saveLabel(Label label);

    @Upsert
    void saveLoan(Loan loan);

    @Upsert
    void savePerson(Person person);

    @Upsert
    void savePlay(Play play);

    @Query("SELECT EXISTS (SELECT 1 FROM games WHERE id = :id)")
    boolean gameExists(String id);

    @Nullable
    @Query("SELECT * FROM labels WHERE kind = :kind AND name = :name AND id != :id")
    Label findSameName(Label.Kind kind, String name, String id);

    @Query("INSERT OR IGNORE INTO game_labels (gameId, labelId) "
            + "SELECT games.id, labels.id FROM games, labels WHERE games.id = :gameId AND labels.id = :labelId")
    void link(String gameId, String labelId);

    @Query("INSERT OR IGNORE INTO game_labels (gameId, labelId) "
            + "SELECT gameId, :to FROM game_labels WHERE labelId = :from")
    void copyLinks(String from, String to);

    @Query("SELECT EXISTS (SELECT 1 FROM game_labels JOIN labels ON labels.id = labelId "
            + "WHERE gameId = :gameId AND kind = 'SHELF')")
    boolean hasShelf(String gameId);

    @Query("SELECT EXISTS (SELECT 1 FROM labels WHERE id = :id AND kind = 'SHELF')")
    boolean isShelf(String id);

    /** Haben zwei Handys ein Spiel gleichzeitig umgeräumt, gilt überall das Fach mit der größeren ID. */
    @Query("DELETE FROM game_labels WHERE labelId IN (SELECT id FROM labels WHERE kind = 'SHELF') "
            + "AND EXISTS (SELECT 1 FROM game_labels other JOIN labels ON labels.id = other.labelId "
            + "WHERE labels.kind = 'SHELF' AND other.gameId = game_labels.gameId "
            + "AND other.labelId > game_labels.labelId)")
    void dropExtraShelves();

    @Query("SELECT EXISTS (SELECT 1 FROM labels WHERE id = :id OR kind = :kind AND name = :name)")
    boolean labelExists(String id, Label.Kind kind, String name);

    /** Hat ein anderes Handy doppelte Spiele zusammengelegt, geht der Stern auf das verbliebene über. */
    @Query("INSERT OR IGNORE INTO favorites (gameId) SELECT other.id FROM games gone JOIN favorites ON gameId = gone.id "
            + "JOIN games other ON other.id != gone.id AND other.givenAwayAt IS NULL "
            + "AND (other.ean = gone.ean OR other.bggId = gone.bggId) WHERE gone.id = :id")
    void passOnFavorite(String id);

    @Query("DELETE FROM games WHERE id = :id")
    void deleteGame(String id);

    @Query("DELETE FROM labels WHERE id = :id")
    void deleteLabel(String id);

    @Query("DELETE FROM game_labels WHERE gameId || ':' || labelId = :id")
    void deleteLink(String id);

    @Query("DELETE FROM loans WHERE gameId = :gameId")
    void deleteLoan(String gameId);

    @Query("DELETE FROM people WHERE id = :id")
    void deletePerson(String id);

    @Query("DELETE FROM plays WHERE id = :id")
    void deletePlay(String id);
}
