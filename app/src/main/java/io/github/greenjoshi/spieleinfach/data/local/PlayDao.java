package io.github.greenjoshi.spieleinfach.data.local;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Transaction;
import androidx.room.Upsert;

import java.util.List;
import java.util.stream.Collectors;

import io.github.greenjoshi.spieleinfach.domain.Person;
import io.github.greenjoshi.spieleinfach.domain.Play;

@Dao
public abstract class PlayDao {
    /** Neueste Runde zuerst, solche ohne Datum am Ende. */
    @Query("SELECT * FROM plays ORDER BY playedOn DESC, id")
    public abstract LiveData<List<Play>> observePlays();

    @Query("SELECT * FROM plays WHERE gameId = :gameId ORDER BY playedOn DESC, id")
    public abstract List<Play> playsOf(String gameId);

    @Query("SELECT * FROM people ORDER BY name COLLATE LOCALIZED")
    public abstract LiveData<List<Person>> observePeople();

    @Query("SELECT * FROM people")
    public abstract List<Person> people();

    @Query("SELECT EXISTS (SELECT 1 FROM games WHERE id = :gameId)")
    abstract boolean gameExists(String gameId);

    @Upsert
    abstract void upsert(Play play);

    /** Ein inzwischen gelöschtes Spiel wird ignoriert. */
    @Transaction
    public void save(Play play) {
        if (gameExists(play.gameId)) {
            upsert(play);
        }
    }

    @Query("DELETE FROM plays WHERE id = :id")
    public abstract void deletePlay(String id);

    /** Ein vorhandener Name bleibt, wie er ist. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    public abstract void add(Person person);

    @Upsert
    abstract void upsert(Person person);

    @Query("SELECT EXISTS (SELECT 1 FROM people WHERE id = :id)")
    abstract boolean personExists(String id);

    @Query("SELECT * FROM plays")
    abstract List<Play> plays();

    /** Eingetragene Runden behalten den Namen. */
    @Query("DELETE FROM people WHERE id = :id")
    public abstract void deletePerson(String id);

    /** Ändert den Namen auch in allen Runden. Liefert false, wenn es ihn schon gibt. */
    @Transaction
    public boolean rename(Person old, Person renamed) {
        if (!old.id.equals(renamed.id) && personExists(renamed.id)) {
            return false;
        }
        deletePerson(old.id);
        upsert(renamed);
        for (Play play : plays()) {
            String players = Play.format(play.playerNames().stream()
                    .map(name -> Person.idOf(name).equals(old.id) ? renamed.name : name)
                    .collect(Collectors.toList()));
            if (!players.equals(play.players)) {
                play.players = players;
                upsert(play);
            }
        }
        return true;
    }
}
