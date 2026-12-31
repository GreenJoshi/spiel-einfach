package io.github.greenjoshi.spieleinfach.data.sync;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import java.io.IOException;
import java.security.GeneralSecurityException;

import javax.inject.Inject;
import javax.inject.Singleton;

import dagger.hilt.android.qualifiers.ApplicationContext;

/** Zugang zum Familienserver und Stand des Abgleichs. Die Datei ist von Sicherungen ausgenommen. */
@Singleton
public class SyncSettings {
    /** Auch in res/xml/backup_rules.xml und data_extraction_rules.xml eingetragen. */
    private static final String FILE = "sync";
    /** Erhöhen, wenn neue Arten von Einträgen oder Angaben dazukommen, die ältere Versionen übergangen haben. */
    private static final int FORMAT = 4;
    private static final String GUEST = "guest:";
    private final SharedPreferences preferences;
    private final MutableLiveData<Status> status = new MutableLiveData<>();

    /** lastSync 0 = noch nie; error null = alles in Ordnung. */
    public record Status(boolean connected, String address, boolean running, long lastSync, @Nullable String error) {
    }

    @Inject
    public SyncSettings(@ApplicationContext Context context) {
        preferences = context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        encryptOldKey();
        if (!library().isEmpty() && preferences.getInt("format", 1) != FORMAT) {
            savePosition("", 0); // Alles noch einmal holen
        }
        publish(false);
    }

    public LiveData<Status> getStatus() {
        return status;
    }

    boolean offersBgg() {
        return isConnected() && preferences.getBoolean("bgg", false);
    }

    boolean offersGameUpc() {
        return isConnected() && preferences.getBoolean("gameupc", false);
    }

    public boolean offersInvites() {
        return isConnected() && preferences.getBoolean("invites", false);
    }

    /** Was der Server bei jedem Abgleich über sich mitteilt. */
    void saveOffers(boolean bgg, boolean gameUpc, boolean invites) {
        preferences.edit().putBoolean("bgg", bgg).putBoolean("gameupc", gameUpc)
                .putBoolean("invites", invites).apply();
    }

    public boolean isConnected() {
        return !address().isEmpty();
    }

    String address() {
        return preferences.getString("address", "");
    }

    /** Leer, wenn er nicht mehr lesbar ist; dann meldet der Server, dass die Zugangsdaten nicht stimmen. */
    String key() {
        try {
            return KeyVault.decrypt(preferences.getString("encryptedKey", ""));
        } catch (GeneralSecurityException | IOException | RuntimeException e) {
            return "";
        }
    }

    /** Kennung des gemeinsamen Bestands; leer vor dem ersten Abgleich. */
    String library() {
        return preferences.getString("library", "");
    }

    long revision() {
        return preferences.getLong("revision", 0);
    }

    void connect(String address, String key) {
        preferences.edit().clear().putString("address", address)
                .putString("encryptedKey", encrypt(key)).apply();
        publish(false);
    }

    private static String encrypt(String key) {
        try {
            return KeyVault.encrypt(key);
        } catch (GeneralSecurityException | IOException | RuntimeException e) {
            return ""; // Lieber neu verbinden, als den Schlüssel offen abzulegen.
        }
    }

    /** Frühe Versionen haben den Schlüssel unverschlüsselt gespeichert. */
    private void encryptOldKey() {
        String old = preferences.getString("key", null);
        if (old != null) {
            preferences.edit().putString("encryptedKey", encrypt(old)).remove("key").apply();
        }
    }

    void disconnect() {
        preferences.edit().clear().apply();
        publish(false);
    }

    void savePosition(String library, long revision) {
        preferences.edit().putString("library", library).putLong("revision", revision)
                .putInt("format", FORMAT).apply();
    }

    /** Der Server kennt nur den Hash; damit der Link später noch einmal zu teilen ist, merkt ihn sich das Handy. */
    void saveGuestKey(String name, String key) {
        preferences.edit().putString(GUEST + name, encrypt(key)).apply();
    }

    void forgetGuestKey(String name) {
        preferences.edit().remove(GUEST + name).apply();
    }

    /** null, wenn der Link auf einem anderen Handy angelegt wurde. */
    @Nullable
    String guestKey(String name) {
        try {
            String key = KeyVault.decrypt(preferences.getString(GUEST + name, ""));
            return SyncClient.isValidKey(key) ? key : null;
        } catch (GeneralSecurityException | IOException | RuntimeException e) {
            return null;
        }
    }

    void started() {
        publish(true);
    }

    void finished(@Nullable String error) {
        SharedPreferences.Editor editor = preferences.edit().putString("error", error);
        if (error == null) {
            editor.putLong("lastSync", System.currentTimeMillis());
        }
        editor.apply();
        publish(false);
    }

    private void publish(boolean running) {
        status.postValue(new Status(isConnected(), address(), running, preferences.getLong("lastSync", 0),
                preferences.getString("error", null)));
    }
}
