package io.github.greenjoshi.spieleinfach.data.local;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Transaction;

import java.util.Collection;
import java.util.List;

import io.github.greenjoshi.spieleinfach.domain.GameLabel;
import io.github.greenjoshi.spieleinfach.domain.Label;
import io.github.greenjoshi.spieleinfach.domain.LabelWithCount;

@Dao
public abstract class LabelDao {
    @Query("SELECT labels.*, COUNT(games.id) AS gameCount FROM labels "
            + "LEFT JOIN game_labels ON game_labels.labelId = labels.id "
            + "LEFT JOIN games ON games.id = game_labels.gameId AND games.givenAwayAt IS NULL "
            + "GROUP BY labels.id ORDER BY labels.name COLLATE LOCALIZED")
    public abstract LiveData<List<LabelWithCount>> observeAll();

    @Query("SELECT * FROM game_labels")
    public abstract LiveData<List<GameLabel>> observeLinks();

    @Query("SELECT labels.* FROM labels JOIN game_labels ON game_labels.labelId = labels.id "
            + "WHERE game_labels.gameId = :gameId ORDER BY labels.kind DESC, labels.name COLLATE LOCALIZED")
    public abstract LiveData<List<Label>> observeLabelsOf(String gameId);

    @Query("SELECT labelId FROM game_labels WHERE gameId = :gameId")
    public abstract List<String> labelIdsOf(String gameId);

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract void insert(Label label);

    @Nullable
    @Query("SELECT id FROM labels WHERE kind = :kind AND name = :name")
    abstract String findId(Label.Kind kind, String name);

    /** Liefert die ID des neuen Labels oder des schon vorhandenen mit gleichem Namen. */
    @Transaction
    public String createOrFind(Label label) {
        insert(label);
        return findId(label.kind, label.name);
    }

    /** Liefert 0, wenn der Name schon vergeben ist. */
    @Query("UPDATE OR IGNORE labels SET name = :name WHERE id = :id")
    public abstract int rename(String id, String name);

    @Query("DELETE FROM labels WHERE id = :id")
    public abstract void delete(String id);

    @Transaction
    public void setLabelsOfGame(String gameId, Collection<String> labelIds) {
        clearGame(gameId);
        for (String labelId : labelIds) {
            assign(gameId, labelId);
        }
    }

    @Transaction
    public void setGamesOfLabel(String labelId, Collection<String> gameIds) {
        clearLabel(labelId);
        for (String gameId : gameIds) {
            assign(gameId, labelId);
        }
    }

    @Transaction
    public void changeLabelsOfGame(String gameId, Collection<String> added, Collection<String> removed) {
        for (String labelId : added) {
            assign(gameId, labelId);
        }
        for (String labelId : removed) {
            unlink(gameId, labelId);
        }
    }

    /** Ein neues Fach ersetzt das bisherige. */
    private void assign(String gameId, String labelId) {
        leaveOtherShelves(gameId, labelId);
        link(gameId, labelId);
    }

    /** Ohne Wirkung, wenn labelId kein Fach ist. */
    @Query("DELETE FROM game_labels WHERE gameId = :gameId AND labelId != :labelId "
            + "AND labelId IN (SELECT id FROM labels WHERE kind = 'SHELF') "
            + "AND EXISTS (SELECT 1 FROM labels WHERE id = :labelId AND kind = 'SHELF')")
    abstract void leaveOtherShelves(String gameId, String labelId);

    @Query("DELETE FROM game_labels WHERE gameId = :gameId AND labelId = :labelId")
    abstract void unlink(String gameId, String labelId);

    @Query("DELETE FROM game_labels WHERE gameId = :gameId")
    abstract void clearGame(String gameId);

    @Query("DELETE FROM game_labels WHERE labelId = :labelId")
    abstract void clearLabel(String labelId);

    /** Verknüpft nur, wenn es beide noch gibt; sonst würde der Fremdschlüssel einen Absturz auslösen. */
    @Query("INSERT OR IGNORE INTO game_labels (gameId, labelId) "
            + "SELECT games.id, labels.id FROM games, labels WHERE games.id = :gameId AND labels.id = :labelId")
    abstract void link(String gameId, String labelId);
}
