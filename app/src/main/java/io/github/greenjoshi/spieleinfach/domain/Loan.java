package io.github.greenjoshi.spieleinfach.domain;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.PrimaryKey;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;

/** Ein gerade verliehenes Spiel. Nach der Rückgabe wird der Eintrag gelöscht, es gibt keinen Verlauf. */
@Entity(tableName = "loans", foreignKeys = @ForeignKey(entity = Game.class, parentColumns = "id",
        childColumns = "gameId", onDelete = ForeignKey.CASCADE))
public class Loan {
    public static final int DEFAULT_REMINDER_DAYS = 30;
    private static final LocalTime REMINDER_TIME = LocalTime.of(18, 0);

    @PrimaryKey
    @NonNull
    public String gameId = "";
    @NonNull
    public String borrower = "";
    public long lentAt;
    /** null = keine Erinnerung gewünscht. */
    @Nullable public Long remindAt;
    public boolean reminded;

    /** Legt die Erinnerung auf den frühen Abend, days Tage nach today; null oder 0 = keine. */
    public void remindIn(@Nullable Integer days, LocalDate today, ZoneId zone) {
        remindAt = days == null || days <= 0 ? null
                : today.plusDays(days).atTime(REMINDER_TIME).atZone(zone).toInstant().toEpochMilli();
        reminded = false;
    }

    /** Tage bis zur Erinnerung; null, wenn es keine gibt oder sie schon vorbei ist. */
    @Nullable
    public Integer reminderDaysLeft(LocalDate today, ZoneId zone) {
        if (remindAt == null) {
            return null;
        }
        long days = ChronoUnit.DAYS.between(today, Instant.ofEpochMilli(remindAt).atZone(zone).toLocalDate());
        return days > 0 ? (int) days : null;
    }

    public boolean isDue(long now) {
        return remindAt != null && remindAt <= now;
    }
}
