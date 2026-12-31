package io.github.greenjoshi.spieleinfach.data.remote;

import android.content.Context;

import javax.inject.Inject;
import javax.inject.Singleton;

import dagger.hilt.android.qualifiers.ApplicationContext;
import io.github.greenjoshi.spieleinfach.BuildConfig;

/** Der Zugang zu BoardGameGeek. */
@Singleton
public class BggToken extends StoredKey {
    @Inject
    public BggToken(@ApplicationContext Context context) {
        super(context, "bgg", BuildConfig.BGG_TOKEN);
    }
}
