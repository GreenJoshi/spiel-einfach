package io.github.greenjoshi.spieleinfach.data.sync;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Entity;

/**
 * Zuletzt bekannter Stand eines Eintrags im gemeinsamen Bestand. Ein Vergleich mit den echten Tabellen
 * zeigt, was sich geändert hat; so muss keine Stelle der App beim Speichern an den Abgleich denken.
 */
@Entity(tableName = "sync_records", primaryKeys = {"type", "id"})
public class SyncRecord {
    public enum Type {
        /** Die Reihenfolge ist wichtig: Zuordnungen, Verleihe und Runden brauchen ihr Spiel und ihr Label. */
        game, label, gameLabel, loan, person, play
    }

    @NonNull
    public Type type = Type.game;
    @NonNull
    public String id = "";
    /** JSON des Eintrags; null = gelöscht. */
    @Nullable public String data;
    public long updatedAt;
    /** Noch nicht beim Server. */
    public boolean pending;

    public static SyncRecord of(Type type, String id, @Nullable String data, long updatedAt, boolean pending) {
        SyncRecord record = new SyncRecord();
        record.type = type;
        record.id = id;
        record.data = data;
        record.updatedAt = updatedAt;
        record.pending = pending;
        return record;
    }

    public String key() {
        return type + "/" + id;
    }
}
