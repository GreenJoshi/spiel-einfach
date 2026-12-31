package io.github.greenjoshi.spieleinfach.domain;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import java.util.UUID;

/**
 * Eine eigene Gruppe von Spielen: Tags beschreiben ein Spiel, Listen gehören zu einem Anlass, ein Fach (SHELF)
 * ist der Standort. Ein Spiel steht in höchstens einem Fach.
 */
@Entity(tableName = "labels", indices = {@Index(value = {"kind", "name"}, unique = true)})
public class Label {
    public enum Kind {LIST, TAG, SHELF}

    @PrimaryKey
    @NonNull
    public String id = UUID.randomUUID().toString();
    @NonNull
    public Kind kind = Kind.TAG;
    @NonNull
    @ColumnInfo(collate = ColumnInfo.NOCASE)
    public String name = "";
}
