package io.github.greenjoshi.spieleinfach.domain;

import androidx.annotation.NonNull;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/** Ein schon benutzter Name, als Vorschlag beim nächsten Verleihen. */
@Entity(tableName = "friends")
public class Friend {
    @PrimaryKey
    @NonNull
    @ColumnInfo(collate = ColumnInfo.NOCASE)
    public String name = "";
}
