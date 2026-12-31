package io.github.greenjoshi.spieleinfach.data.local;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Transaction;
import androidx.room.Upsert;

import java.util.List;

import io.github.greenjoshi.spieleinfach.domain.Friend;
import io.github.greenjoshi.spieleinfach.domain.Loan;
import io.github.greenjoshi.spieleinfach.domain.LoanWithGame;

@Dao
public abstract class LoanDao {
    @Transaction
    @Query("SELECT * FROM loans ORDER BY lentAt")
    public abstract LiveData<List<LoanWithGame>> observeAll();

    @Query("SELECT * FROM loans WHERE gameId = :gameId")
    public abstract LiveData<Loan> observe(String gameId);

    @Query("SELECT name FROM friends ORDER BY name COLLATE LOCALIZED")
    public abstract LiveData<List<String>> observeFriends();

    @Query("SELECT EXISTS (SELECT 1 FROM games WHERE id = :gameId)")
    abstract boolean gameExists(String gameId);

    @Upsert
    abstract void save(Loan loan);

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract void remember(Friend friend);

    /** Merkt sich auch den Namen. Ein inzwischen gelöschtes Spiel wird ignoriert. */
    @Transaction
    public void lend(Loan loan) {
        if (gameExists(loan.gameId)) {
            save(loan);
            Friend friend = new Friend();
            friend.name = loan.borrower;
            remember(friend);
        }
    }

    @Query("DELETE FROM loans WHERE gameId = :gameId")
    public abstract void delete(String gameId);

    @Query("DELETE FROM friends WHERE name IN (:names)")
    public abstract void forget(List<String> names);

    @Transaction
    @Query("SELECT * FROM loans WHERE reminded = 0 AND remindAt <= :now")
    public abstract List<LoanWithGame> findDue(long now);

    @Nullable
    @Query("SELECT MIN(remindAt) FROM loans WHERE reminded = 0")
    public abstract Long nextReminder();

    /** Nur, wenn die Erinnerung nicht inzwischen verschoben wurde. */
    @Query("UPDATE loans SET reminded = 1 WHERE gameId = :gameId AND remindAt = :remindAt")
    public abstract void markReminded(String gameId, long remindAt);
}
