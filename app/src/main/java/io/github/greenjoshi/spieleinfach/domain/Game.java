package io.github.greenjoshi.spieleinfach.domain;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

import java.io.Serializable;
import java.util.UUID;

/** Ein Spiel der Sammlung. Unbekannte Werte sind null, nie 0. */
@Entity(tableName = "games", indices = {@Index("ean"), @Index("bggId")})
public class Game implements Serializable {
    public static final String WIKIPEDIA = "https://de.wikipedia.org/wiki/";

    /** Dahinter folgt die BGG-Nummer. */
    public static final String BGG = "https://boardgamegeek.com/boardgame/";

    /** So beginnt ein eigenes Foto; dahinter folgt das Bild in Base64. */
    public static final String PHOTO = "data:image/jpeg;base64,";

    @PrimaryKey
    @NonNull
    public String id = UUID.randomUUID().toString();
    @NonNull
    public String title = "";
    @Nullable public String ean;
    @Nullable public Integer bggId;
    /** Bild aus dem Netz oder ein eigenes Foto, siehe {@link #PHOTO}. */
    @Nullable public String coverUrl;
    @Nullable public Integer minPlayers;
    @Nullable public Integer maxPlayers;
    /** Ideale Spielerzahlen, z. B. "3, 4". */
    @Nullable public String bestPlayers;
    @Nullable public Integer minMinutes;
    @Nullable public Integer maxMinutes;
    @Nullable public Integer minAge;
    /** Anspruch von 1 (leicht) bis 5 (schwer). */
    @Nullable public Double complexity;
    public boolean cooperative;
    /** Siehe {@link Category#parse}; null = unbekannt. */
    @Nullable public String categories;
    @Nullable public String notes;
    /** Kurz, worum es geht. */
    @Nullable public String description;
    /** Seite bei Wikipedia oder BoardGameGeek, von der die Beschreibung stammt; null = selbst geschrieben. */
    @Nullable public String descriptionUrl;
    /** Eigene Angabe, ob man das Spiel nur einmal spielen kann; null = ergibt sich aus den Kategorien. */
    @Nullable public Boolean playOnce;
    /** Verkauft oder verschenkt, aber für "Hatten wir schon" gemerkt; null = noch da. */
    @Nullable public Long givenAwayAt;
    /** Wann die Angaben bei BGG abgefragt wurden; null = noch nie. */
    @Nullable public Long detailsCheckedAt;
    public long addedAt = System.currentTimeMillis();

    /** Von BoardGameGeek, also englisch und unverändert. */
    public boolean hasBggDescription() {
        return description != null && descriptionUrl != null && descriptionUrl.startsWith(BGG);
    }

    public boolean isPlayedOnce() {
        return playOnce != null ? playOnce : Category.isPlayedOnce(Category.parse(categories));
    }
}
