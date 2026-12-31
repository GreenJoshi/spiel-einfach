package io.github.greenjoshi.spieleinfach.data.sync;

import androidx.annotation.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import io.github.greenjoshi.spieleinfach.domain.Label;
import io.github.greenjoshi.spieleinfach.domain.Shelf;

/**
 * Sicherungsdatei: dieselben Einträge wie beim Abgleich, dazu Favoriten, Kennung und Version. Eine Datei kann von
 * überall kommen und gilt deshalb als ungeprüft. Serveradresse und Schlüssel stehen nie darin.
 */
final class BackupCodec {
    private static final String FORMAT = "spiel-einfach";
    private static final int VERSION = 1;
    private static final int MAX_ENTRIES = 50_000;
    private static final String SAMPLE_PREFIX = "sample-";

    /**
     * favorites = Spiel-IDs. knowsShelves = die Datei stammt aus einer Zeit, in der es Fächer gab; was darin
     * fehlt, wurde also gelöscht. unusable = Einträge, die fehlerhaft waren und fehlen.
     */
    record Backup(List<SyncRecord> records, Set<String> favorites, boolean knowsShelves, int unusable) {
    }

    /** Was eine Sicherung ergänzt. replacesShelves = die Fächer der App weichen vorher denen der Sicherung. */
    record Plan(List<SyncRecord> records, Set<String> favorites, boolean replacesShelves) {
        boolean isEmpty() {
            return records.isEmpty() && favorites.isEmpty();
        }
    }

    private BackupCodec() {
    }

    static String write(List<SyncRecord> records, List<String> favorites, long now) {
        JsonArray entries = new JsonArray();
        for (SyncRecord record : records) {
            entries.add(SyncCodec.change(SyncRecord.of(record.type, record.id, record.data, now, false)));
        }
        JsonObject root = new JsonObject();
        root.addProperty("format", FORMAT);
        root.addProperty("version", VERSION);
        root.add("entries", entries);
        JsonArray favoriteIds = new JsonArray();
        favorites.forEach(favoriteIds::add);
        root.add("favorites", favoriteIds);
        return root.toString();
    }

    static Backup read(String json) throws JsonParseException {
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            JsonArray entries = root.getAsJsonArray("entries");
            if (!FORMAT.equals(root.get("format").getAsString()) || root.get("version").getAsInt() != VERSION
                    || entries.size() > MAX_ENTRIES) {
                throw new JsonParseException("Unbekanntes Format");
            }
            Map<String, SyncRecord> records = new LinkedHashMap<>();
            int unusable = 0;
            for (JsonElement element : entries) {
                SyncRecord record = SyncCodec.parseRecord(element);
                if (record == null || record.data == null || record.id.startsWith(SAMPLE_PREFIX)) {
                    unusable++;
                } else {
                    records.put(record.key(), record);
                }
            }
            JsonArray favoriteIds = root.getAsJsonArray("favorites"); // Fehlt in älteren Sicherungen
            if (favoriteIds != null && favoriteIds.size() > MAX_ENTRIES) {
                throw new JsonParseException("Zu viele Favoriten");
            }
            Set<String> favorites = new HashSet<>();
            if (favoriteIds != null) {
                favoriteIds.forEach(id -> favorites.add(id.getAsString()));
            }
            boolean knowsShelves = favoriteIds != null || !shelves(records.values()).isEmpty();
            return new Backup(List.copyOf(records.values()), favorites, knowsShelves, unusable);
        } catch (IllegalStateException | NullPointerException | NumberFormatException
                 | UnsupportedOperationException | ClassCastException e) {
            throw new JsonParseException(e);
        }
    }

    /**
     * Vergleicht mit dem, was schon da ist. In einer frisch installierten App stehen erst nur die Fächer, mit
     * denen sie beginnt; dann gelten die der Sicherung, samt Umbenennungen und Löschungen.
     */
    static Plan plan(Backup backup, List<SyncRecord> present, List<String> presentFavorites) {
        Set<String> keys = present.stream().map(SyncRecord::key).collect(Collectors.toSet());
        Map<String, String> defaults = Shelf.defaults().stream()
                .collect(Collectors.toMap(shelf -> shelf.id, shelf -> shelf.name));
        boolean replacesShelves = backup.knowsShelves() && count(backup.records(), SyncRecord.Type.game) > 0
                && count(present, SyncRecord.Type.game) == 0 && shelves(present).equals(defaults);
        if (replacesShelves) {
            defaults.keySet().forEach(id -> keys.remove(key(SyncRecord.Type.label, id)));
        }
        List<SyncRecord> missing = missing(backup.records(), keys);
        Set<String> newGames = missing.stream().filter(record -> record.type == SyncRecord.Type.game)
                .map(record -> record.id).collect(Collectors.toSet());
        // Wer schon Favoriten hat, hat den Stern bei vorhandenen Spielen vielleicht mit Absicht entfernt.
        Set<String> favorites = backup.favorites().stream().filter(id -> newGames.contains(id)
                || presentFavorites.isEmpty() && keys.contains(key(SyncRecord.Type.game, id)))
                .collect(Collectors.toSet());
        return new Plan(missing, favorites, replacesShelves);
    }

    /** Namen der Fächer nach ID. */
    private static Map<String, String> shelves(Collection<SyncRecord> records) {
        return records.stream().filter(record -> record.type == SyncRecord.Type.label)
                .map(record -> SyncCodec.label(record.id, record.data))
                .filter(label -> label.kind == Label.Kind.SHELF)
                .collect(Collectors.toMap(label -> label.id, label -> label.name));
    }

    /**
     * Nur was fehlt: Vorhandenes kann neuer sein als die Sicherung. Zuordnungen kommen mit, wenn Spiel
     * oder Tag/Liste neu ist, Verleihe und gespielte Runden nur zu neuen Spielen.
     */
    static List<SyncRecord> missing(List<SyncRecord> backup, Set<String> presentKeys) {
        Set<String> added = new HashSet<>();
        for (SyncRecord record : backup) {
            if (isNew(record, SyncRecord.Type.game, presentKeys) || isNew(record, SyncRecord.Type.label, presentKeys)
                    || isNew(record, SyncRecord.Type.person, presentKeys)) {
                added.add(record.key());
            }
        }
        return backup.stream().filter(record -> switch (record.type) {
            case game, label, person -> added.contains(record.key());
            case loan -> added.contains(key(SyncRecord.Type.game, record.id));
            case play -> added.contains(key(SyncRecord.Type.game, SyncCodec.play(record.id, record.data).gameId));
            case gameLabel -> {
                var link = SyncCodec.link(record.data);
                yield added.contains(key(SyncRecord.Type.game, link.gameId))
                        || added.contains(key(SyncRecord.Type.label, link.labelId));
            }
        }).collect(Collectors.toList());
    }

    static int count(@Nullable List<SyncRecord> records, SyncRecord.Type type) {
        return records == null ? 0 : (int) records.stream().filter(record -> record.type == type).count();
    }

    private static boolean isNew(SyncRecord record, SyncRecord.Type type, Set<String> presentKeys) {
        return record.type == type && !presentKeys.contains(record.key());
    }

    private static String key(SyncRecord.Type type, String id) {
        return type + "/" + id;
    }
}
