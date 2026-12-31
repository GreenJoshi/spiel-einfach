package io.github.greenjoshi.spieleinfach.domain;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.PrimaryKey;

/** Ein Lieblingsspiel. Eigene Tabelle, weil Favoriten persönlich sind und nicht abgeglichen werden. */
@Entity(tableName = "favorites", foreignKeys = @ForeignKey(entity = Game.class, parentColumns = "id",
        childColumns = "gameId", onDelete = ForeignKey.CASCADE))
public class Favorite {
    @PrimaryKey
    @NonNull
    public String gameId = "";
}
