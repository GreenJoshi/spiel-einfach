package io.github.greenjoshi.spieleinfach.data.sync;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import com.google.gson.JsonParseException;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import io.github.greenjoshi.spieleinfach.domain.Shelf;

public class BackupTest {
    private static final SyncRecord GAME = record(SyncRecord.Type.game, "g", "{\"title\":\"Azul\"}");
    private static final SyncRecord LABEL = record(SyncRecord.Type.label, "l", "{\"kind\":\"TAG\",\"name\":\"Party\"}");
    private static final SyncRecord LINK = record(SyncRecord.Type.gameLabel, "g:l",
            "{\"gameId\":\"g\",\"labelId\":\"l\"}");
    private static final SyncRecord LOAN = record(SyncRecord.Type.loan, "g", "{\"borrower\":\"Kim\",\"lentAt\":5}");
    private static final SyncRecord PERSON = record(SyncRecord.Type.person, "kim", "{\"name\":\"Kim\"}");
    private static final SyncRecord PLAY = record(SyncRecord.Type.play, "p", "{\"gameId\":\"g\",\"players\":\"Kim\"}");
    private static final List<SyncRecord> ALL = List.of(GAME, LABEL, LINK, LOAN, PERSON, PLAY);

    private static SyncRecord record(SyncRecord.Type type, String id, String data) {
        return SyncRecord.of(type, id, data, 0, false);
    }

    private static List<String> missingKeys(String... present) {
        return BackupCodec.missing(ALL, Set.of(present)).stream().map(SyncRecord::key).toList();
    }

    @Test
    public void everythingSurvivesTheRoundTrip() {
        BackupCodec.Backup backup = BackupCodec.read(BackupCodec.write(ALL, List.of("g"), 100));
        assertEquals(0, backup.unusable());
        assertEquals(ALL.stream().map(SyncRecord::key).toList(),
                backup.records().stream().map(SyncRecord::key).toList());
        assertEquals("Azul", SyncCodec.game("g", backup.records().get(0).data).title);
        assertEquals(Set.of("g"), backup.favorites());
    }

    @Test
    public void onlyMissingEntriesAreAdded() {
        assertEquals(List.of("game/g", "label/l", "gameLabel/g:l", "loan/g", "person/kim", "play/p"), missingKeys());
        assertEquals(List.of(), missingKeys("game/g", "label/l", "person/kim"));
        assertEquals(List.of("label/l", "gameLabel/g:l"), missingKeys("game/g", "person/kim"));
    }

    @Test
    public void unusableEntriesAreCounted() {
        BackupCodec.Backup backup = BackupCodec.read(BackupCodec.write(List.of(GAME,
                record(SyncRecord.Type.game, "empty", "{\"title\":\" \"}"),
                record(SyncRecord.Type.game, "deleted", null),
                record(SyncRecord.Type.game, "sample-1", "{\"title\":\"Falsch\"}")), List.of(), 100));
        assertEquals(3, backup.unusable());
        assertEquals(1, backup.records().size());
    }

    @Test
    public void foreignFilesAreRejected() {
        for (String text : List.of("", "Hallo", "[]", "{}", "{\"format\":\"spiel-einfach\"}",
                "{\"format\":\"spiel-einfach\",\"version\":1,\"entries\":[],\"favorites\":[{}]}",
                "{\"format\":\"anderes\",\"version\":1,\"entries\":[]}",
                "{\"format\":\"spiel-einfach\",\"version\":2,\"entries\":[]}",
                "[".repeat(100_000))) {
            assertThrows(JsonParseException.class, () -> BackupCodec.read(text));
        }
    }

    private static SyncRecord shelf(String id, String name) {
        return record(SyncRecord.Type.label, id, "{\"kind\":\"SHELF\",\"name\":\"" + name + "\"}");
    }

    private static List<SyncRecord> defaultShelves() {
        return Shelf.defaults().stream().map(shelf -> shelf(shelf.id, shelf.name)).toList();
    }

    private static BackupCodec.Backup backup(List<SyncRecord> records, String... favorites) {
        return BackupCodec.read(BackupCodec.write(records, List.of(favorites), 100));
    }

    @Test
    public void favoritesComeBack() {
        SyncRecord other = record(SyncRecord.Type.game, "o", "{\"title\":\"Catan\"}");
        BackupCodec.Backup backup = backup(List.of(GAME, other), "g", "o", "gibt-es-nicht");
        assertEquals(Set.of("g", "o"), BackupCodec.plan(backup, List.of(), List.of()).favorites());
        // Die Spiele kamen schon über den Abgleich, die Favoriten noch nicht.
        BackupCodec.Plan afterSync = BackupCodec.plan(backup, List.of(GAME, other), List.of());
        assertEquals(Set.of("g", "o"), afterSync.favorites());
        assertFalse(afterSync.isEmpty());
        // Entfernte Sterne bleiben weg.
        assertEquals(Set.of("g"), BackupCodec.plan(backup, List.of(other), List.of("x")).favorites());
    }

    @Test
    public void newInstallationTakesTheShelvesOfTheBackup() {
        SyncRecord renamed = shelf("shelf-escape", "Rätsel");
        BackupCodec.Plan plan = BackupCodec.plan(backup(List.of(GAME, renamed)), defaultShelves(), List.of());
        assertTrue(plan.replacesShelves());
        assertEquals(List.of("game/g", "label/shelf-escape"), plan.records().stream().map(SyncRecord::key).toList());
        // Auch wenn alle Fächer gelöscht waren.
        assertTrue(BackupCodec.plan(backup(List.of(GAME)), defaultShelves(), List.of()).replacesShelves());
    }

    @Test
    public void shelvesInUseStay() {
        BackupCodec.Backup backup = backup(List.of(GAME, shelf("shelf-escape", "Rätsel")));
        List<SyncRecord> withGame = new ArrayList<>(defaultShelves());
        withGame.add(record(SyncRecord.Type.game, "o", "{\"title\":\"Catan\"}"));
        assertFalse(BackupCodec.plan(backup, withGame, List.of()).replacesShelves());
        assertFalse(BackupCodec.plan(backup, List.of(shelf("shelf-escape", "Eigenes")), List.of()).replacesShelves());
        // Eine Sicherung von vor den Fächern darf sie nicht löschen.
        BackupCodec.Backup old = BackupCodec.read("{\"format\":\"spiel-einfach\",\"version\":1,\"entries\":["
                + SyncCodec.change(SyncRecord.of(SyncRecord.Type.game, "g", GAME.data, 1, false)) + "]}");
        assertEquals(1, old.records().size());
        assertFalse(BackupCodec.plan(old, defaultShelves(), List.of()).replacesShelves());
    }
}
