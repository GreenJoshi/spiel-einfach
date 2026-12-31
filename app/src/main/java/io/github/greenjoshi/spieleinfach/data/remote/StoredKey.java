package io.github.greenjoshi.spieleinfach.data.remote;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.regex.Pattern;

import io.github.greenjoshi.spieleinfach.data.sync.KeyVault;

/** Zugangsdaten für eine Datenquelle: in der App eingetragen und verschlüsselt oder beim Bauen mitgegeben. */
public abstract class StoredKey {
    private static final String KEY = "encryptedToken";
    /** Zeichen eines Bearer-Tokens nach RFC 6750. */
    private static final Pattern VALID = Pattern.compile("[A-Za-z0-9._~+/=-]{8,500}");
    final SharedPreferences preferences;
    private final String builtIn;
    private volatile String entered;

    /** file muss auch in res/xml/backup_rules.xml und data_extraction_rules.xml stehen. */
    StoredKey(Context context, String file, String builtIn) {
        preferences = context.getSharedPreferences(file, Context.MODE_PRIVATE);
        this.builtIn = builtIn;
        entered = load();
    }

    public static boolean isValid(String key) {
        return VALID.matcher(key).matches();
    }

    /** Leer, solange es keinen gibt. */
    String get() {
        return entered.isEmpty() ? builtIn : entered;
    }

    public boolean isPresent() {
        return !get().isEmpty();
    }

    /** In der App eingetragen, also dort auch zu entfernen. */
    public boolean isEntered() {
        return !entered.isEmpty();
    }

    /** false, wenn er sich nicht verschlüsselt ablegen lässt. */
    public boolean save(String key) {
        try {
            preferences.edit().putString(KEY, KeyVault.encrypt(key)).apply();
            entered = key;
            return true;
        } catch (GeneralSecurityException | IOException | RuntimeException e) {
            return false;
        }
    }

    public void remove() {
        preferences.edit().remove(KEY).apply();
        entered = "";
    }

    private String load() {
        String stored = preferences.getString(KEY, "");
        try {
            return stored.isEmpty() ? "" : KeyVault.decrypt(stored);
        } catch (GeneralSecurityException | IOException | RuntimeException e) {
            return ""; // Nicht mehr lesbar: neu eintragen
        }
    }
}
