package io.github.greenjoshi.spieleinfach.data.local;

import android.content.Context;
import android.content.SharedPreferences;

import javax.inject.Inject;
import javax.inject.Singleton;

import dagger.hilt.android.qualifiers.ApplicationContext;
import io.github.greenjoshi.spieleinfach.domain.SortField;

/** Merkt sich die gewählte Sortierung über App-Starts hinweg. */
@Singleton
public class SortPreferences {
    private static final String KEY = "sort";
    private final SharedPreferences preferences;

    @Inject
    public SortPreferences(@ApplicationContext Context context) {
        preferences = context.getSharedPreferences("collection", Context.MODE_PRIVATE);
    }

    public SortField load() {
        try {
            return SortField.valueOf(preferences.getString(KEY, SortField.TITLE.name()));
        } catch (IllegalArgumentException e) {
            return SortField.TITLE;
        }
    }

    public void save(SortField field) {
        preferences.edit().putString(KEY, field.name()).apply();
    }
}
