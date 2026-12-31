package io.github.greenjoshi.spieleinfach.data.local;

import android.content.Context;
import android.content.SharedPreferences;

import javax.inject.Inject;
import javax.inject.Singleton;

import dagger.hilt.android.qualifiers.ApplicationContext;

/** Merkt sich Nacharbeiten, die nach einem Update genau einmal laufen sollen. */
@Singleton
public class OneTimeTasks {
    private final SharedPreferences preferences;

    @Inject
    public OneTimeTasks(@ApplicationContext Context context) {
        preferences = context.getSharedPreferences("tasks", Context.MODE_PRIVATE);
    }

    public void run(String name, Runnable task) {
        if (!preferences.getBoolean(name, false)) {
            task.run();
            preferences.edit().putBoolean(name, true).apply();
        }
    }
}
