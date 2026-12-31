package io.github.greenjoshi.spieleinfach.domain;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/** Eine Runde eines Spiels, das man nur einmal spielen kann. */
@Entity(tableName = "plays", indices = @Index("gameId"), foreignKeys = @ForeignKey(entity = Game.class,
        parentColumns = "id", childColumns = "gameId", onDelete = ForeignKey.CASCADE))
public class Play {
    private static final int MAX_PLAYERS = 30;
    private static final String SEPARATOR = "\n";

    @PrimaryKey
    @NonNull
    public String id = UUID.randomUUID().toString();
    @NonNull
    public String gameId = "";
    /** Namen, einer je Zeile; leer = ohne Angabe, das zählt als "alle". */
    @NonNull
    public String players = "";
    /** Tage seit 1970; null = unbekannt. */
    @Nullable public Long playedOn;
    @Nullable public String note;

    public List<String> playerNames() {
        return parse(players);
    }

    /** Übergeht leere, doppelte und zu lange Namen. */
    public static List<String> parse(@Nullable String players) {
        return players == null ? List.of() : Arrays.stream(players.split(SEPARATOR)).map(String::trim)
                .filter(name -> !name.isEmpty() && name.length() <= Person.MAX_NAME)
                .distinct().limit(MAX_PLAYERS).collect(Collectors.toList());
    }

    public static String format(Collection<String> names) {
        return String.join(SEPARATOR, names);
    }
}
