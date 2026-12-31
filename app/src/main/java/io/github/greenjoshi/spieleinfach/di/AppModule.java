package io.github.greenjoshi.spieleinfach.di;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.room.Room;
import androidx.room.RoomDatabase;
import androidx.sqlite.db.SupportSQLiteDatabase;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import javax.inject.Provider;
import javax.inject.Singleton;

import dagger.Module;
import dagger.Provides;
import dagger.hilt.InstallIn;
import dagger.hilt.android.qualifiers.ApplicationContext;
import dagger.hilt.components.SingletonComponent;
import io.github.greenjoshi.spieleinfach.data.local.AppDatabase;
import io.github.greenjoshi.spieleinfach.data.local.GameDao;
import io.github.greenjoshi.spieleinfach.data.local.LabelDao;
import io.github.greenjoshi.spieleinfach.data.local.LoanDao;
import io.github.greenjoshi.spieleinfach.data.local.PlayDao;
import io.github.greenjoshi.spieleinfach.data.repository.SampleGames;
import okhttp3.OkHttpClient;

@Module
@InstallIn(SingletonComponent.class)
public class AppModule {
    @Provides
    @Singleton
    AppDatabase database(@ApplicationContext Context context, Provider<SampleGames> samples) {
        return Room.databaseBuilder(context, AppDatabase.class, "spiel_einfach.db")
                .addCallback(new RoomDatabase.Callback() {
                    /** Nur beim allerersten Start; entfernte Beispiele kommen nicht von selbst zurück. */
                    @Override
                    public void onCreate(@NonNull SupportSQLiteDatabase db) {
                        samples.get().add();
                    }
                })
                .build();
    }

    @Provides
    GameDao gameDao(AppDatabase database) {
        return database.gameDao();
    }

    @Provides
    LabelDao labelDao(AppDatabase database) {
        return database.labelDao();
    }

    @Provides
    LoanDao loanDao(AppDatabase database) {
        return database.loanDao();
    }

    @Provides
    PlayDao playDao(AppDatabase database) {
        return database.playDao();
    }

    @Provides
    @Singleton
    ExecutorService executor() {
        return Executors.newFixedThreadPool(3);
    }

    @Provides
    @Singleton
    OkHttpClient httpClient() {
        return new OkHttpClient.Builder().callTimeout(30, TimeUnit.SECONDS)
                .readTimeout(25, TimeUnit.SECONDS).build();
    }
}
