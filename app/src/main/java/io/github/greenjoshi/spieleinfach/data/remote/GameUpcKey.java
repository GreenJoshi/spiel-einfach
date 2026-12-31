package io.github.greenjoshi.spieleinfach.data.remote;

import android.content.Context;

import java.util.UUID;

import javax.inject.Inject;
import javax.inject.Singleton;

import dagger.hilt.android.qualifiers.ApplicationContext;
import io.github.greenjoshi.spieleinfach.BuildConfig;

/** Der Zugang zu GameUPC. */
@Singleton
public class GameUpcKey extends StoredKey {
    private static final String USER_ID = "userId";

    @Inject
    public GameUpcKey(@ApplicationContext Context context) {
        super(context, "gameupc", BuildConfig.GAMEUPC_KEY);
    }

    /** GameUPC möchte Rückmeldungen auseinanderhalten; zufällig, damit sie nichts über euch verrät. */
    synchronized String userId() {
        String id = preferences.getString(USER_ID, null);
        if (id == null) {
            id = UUID.randomUUID().toString();
            preferences.edit().putString(USER_ID, id).apply();
        }
        return id;
    }
}
