package io.github.greenjoshi.spieleinfach.data.local;

import androidx.room.AutoMigration;
import androidx.room.Database;
import androidx.room.RoomDatabase;

import io.github.greenjoshi.spieleinfach.data.sync.SyncDao;
import io.github.greenjoshi.spieleinfach.data.sync.SyncRecord;
import io.github.greenjoshi.spieleinfach.domain.Favorite;
import io.github.greenjoshi.spieleinfach.domain.Friend;
import io.github.greenjoshi.spieleinfach.domain.Game;
import io.github.greenjoshi.spieleinfach.domain.GameLabel;
import io.github.greenjoshi.spieleinfach.domain.Label;
import io.github.greenjoshi.spieleinfach.domain.Loan;
import io.github.greenjoshi.spieleinfach.domain.Person;
import io.github.greenjoshi.spieleinfach.domain.Play;

@Database(entities = {Game.class, Label.class, GameLabel.class, Loan.class, Friend.class,
        SyncRecord.class, Favorite.class, Play.class, Person.class}, version = 9,
        autoMigrations = {@AutoMigration(from = 1, to = 2), @AutoMigration(from = 2, to = 3),
                @AutoMigration(from = 3, to = 4), @AutoMigration(from = 4, to = 5),
                @AutoMigration(from = 5, to = 6), @AutoMigration(from = 6, to = 7),
                @AutoMigration(from = 7, to = 8), @AutoMigration(from = 8, to = 9)})
public abstract class AppDatabase extends RoomDatabase {
    public abstract GameDao gameDao();

    public abstract LabelDao labelDao();

    public abstract LoanDao loanDao();

    public abstract PlayDao playDao();

    public abstract SyncDao syncDao();
}
