package io.github.greenjoshi.spieleinfach.data.sync;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.room.InvalidationTracker;
import androidx.work.BackoffPolicy;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

import javax.inject.Inject;
import javax.inject.Singleton;

import dagger.hilt.android.qualifiers.ApplicationContext;
import io.github.greenjoshi.spieleinfach.data.local.AppDatabase;

/** Gleicht im WLAN von selbst ab: beim Öffnen der App, kurz nach Änderungen und zweimal am Tag. */
@Singleton
public class SyncScheduler {
    private static final String WORK = "sync";
    private static final String PERIODIC_WORK = "sync-periodic";
    private static final int DELAY_AFTER_CHANGE_SECONDS = 5;
    private static final Constraints WIFI = new Constraints.Builder()
            .setRequiredNetworkType(NetworkType.UNMETERED).build();
    private final Context context;
    private final AppDatabase database;
    private final SyncRepository repository;
    private final SyncSettings settings;
    private final ExecutorService executor;

    @Inject
    public SyncScheduler(@ApplicationContext Context context, AppDatabase database, SyncRepository repository,
                         SyncSettings settings, ExecutorService executor) {
        this.context = context;
        this.database = database;
        this.repository = repository;
        this.settings = settings;
        this.executor = executor;
    }

    /** Einmal je App-Prozess aufrufen. */
    public void watchChanges() {
        executor.execute(() -> database.getInvalidationTracker().addObserver(
                new InvalidationTracker.Observer(new String[]{"games", "labels", "game_labels", "loans", "people",
                        "plays"}) {
                    @Override
                    public void onInvalidated(@NonNull Set<String> tables) {
                        executor.execute(() -> {
                            if (repository.captureChanges()) {
                                enqueue(DELAY_AFTER_CHANGE_SECONDS);
                            }
                        });
                    }
                }));
    }

    public void appOpened() {
        if (settings.isConnected()) {
            enqueue(0);
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC_WORK,
                    ExistingPeriodicWorkPolicy.KEEP,
                    new PeriodicWorkRequest.Builder(SyncWorker.class, 12, TimeUnit.HOURS)
                            .setConstraints(WIFI).build());
        }
    }

    private void enqueue(int delaySeconds) {
        WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE,
                new OneTimeWorkRequest.Builder(SyncWorker.class).setConstraints(WIFI)
                        .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
                        .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES).build());
    }
}
