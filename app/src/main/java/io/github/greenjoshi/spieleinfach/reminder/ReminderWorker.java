package io.github.greenjoshi.spieleinfach.reminder;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import dagger.hilt.EntryPoint;
import dagger.hilt.InstallIn;
import dagger.hilt.android.EntryPointAccessors;
import dagger.hilt.components.SingletonComponent;

public class ReminderWorker extends Worker {
    @EntryPoint
    @InstallIn(SingletonComponent.class)
    interface Dependencies {
        LoanReminders reminders();
    }

    public ReminderWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        EntryPointAccessors.fromApplication(getApplicationContext(), Dependencies.class).reminders().showDue();
        return Result.success();
    }
}
