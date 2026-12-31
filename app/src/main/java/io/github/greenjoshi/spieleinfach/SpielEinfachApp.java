package io.github.greenjoshi.spieleinfach;

import android.app.Application;

import javax.inject.Inject;

import dagger.hilt.android.HiltAndroidApp;
import io.github.greenjoshi.spieleinfach.data.sync.SyncScheduler;

@HiltAndroidApp
public class SpielEinfachApp extends Application {
    @Inject SyncScheduler sync;

    @Override
    public void onCreate() {
        super.onCreate();
        sync.watchChanges();
    }
}
