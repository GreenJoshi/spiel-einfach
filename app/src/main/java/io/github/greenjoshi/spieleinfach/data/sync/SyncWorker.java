package io.github.greenjoshi.spieleinfach.data.sync;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import dagger.hilt.EntryPoint;
import dagger.hilt.InstallIn;
import dagger.hilt.android.EntryPointAccessors;
import dagger.hilt.components.SingletonComponent;

public class SyncWorker extends Worker {
    private static final int MAX_ATTEMPTS = 5;

    @EntryPoint
    @InstallIn(SingletonComponent.class)
    interface Dependencies {
        SyncRepository sync();
    }

    public SyncWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        boolean done = EntryPointAccessors.fromApplication(getApplicationContext(), Dependencies.class).sync().sync();
        return done || getRunAttemptCount() >= MAX_ATTEMPTS ? Result.success() : Result.retry();
    }
}
