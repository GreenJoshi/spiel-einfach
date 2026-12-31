package io.github.greenjoshi.spieleinfach.domain;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;

/** Zuordnung Spiel ↔ Tag oder Liste. Verschwindet mit dem Spiel oder dem Label. */
@Entity(tableName = "game_labels", primaryKeys = {"gameId", "labelId"}, indices = {@Index("labelId")},
        foreignKeys = {
                @ForeignKey(entity = Game.class, parentColumns = "id", childColumns = "gameId",
                        onDelete = ForeignKey.CASCADE),
                @ForeignKey(entity = Label.class, parentColumns = "id", childColumns = "labelId",
                        onDelete = ForeignKey.CASCADE)})
public class GameLabel {
    @NonNull
    public String gameId = "";
    @NonNull
    public String labelId = "";
}
