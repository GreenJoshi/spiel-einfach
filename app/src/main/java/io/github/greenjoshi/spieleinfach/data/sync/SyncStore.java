package io.github.greenjoshi.spieleinfach.data.sync;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import javax.inject.Inject;
import javax.inject.Singleton;

import io.github.greenjoshi.spieleinfach.data.local.AppDatabase;
import io.github.greenjoshi.spieleinfach.domain.Game;
import io.github.greenjoshi.spieleinfach.domain.GameLabel;
import io.github.greenjoshi.spieleinfach.domain.Label;
import io.github.greenjoshi.spieleinfach.domain.Loan;
import io.github.greenjoshi.spieleinfach.domain.Person;
import io.github.greenjoshi.spieleinfach.domain.Play;
import io.github.greenjoshi.spieleinfach.domain.Shelf;

/** Hält eigene Änderungen fest und übernimmt fremde. Alle Methoden blockieren. */
@Singleton
public class SyncStore {
    private final AppDatabase database;
    private final SyncDao dao;

    @Inject
    public SyncStore(AppDatabase database) {
        this.database = database;
        dao = database.syncDao();
    }

    /** Merkt sich Änderungen seit dem letzten Aufruf und liefert alles, was noch zum Server muss. */
    List<SyncRecord> capture() {
        return database.runInTransaction(() -> {
            dao.save(SyncDiff.changes(dao.records(), rows(), System.currentTimeMillis()));
            return dao.pending();
        });
    }

    /** Alles, was geteilt oder gesichert wird; ohne Beispielspiele. */
    List<SyncRecord> rows() {
        return database.runInTransaction(() -> {
            List<SyncRecord> current = new ArrayList<>();
            for (Game game : dao.games()) {
                current.add(row(SyncRecord.Type.game, game.id, game));
            }
            for (Label label : dao.labels()) {
                current.add(row(SyncRecord.Type.label, label.id, label));
            }
            for (GameLabel link : dao.links()) {
                current.add(row(SyncRecord.Type.gameLabel, SyncCodec.linkId(link), link));
            }
            for (Loan loan : dao.loans()) {
                current.add(row(SyncRecord.Type.loan, loan.gameId, loan));
            }
            for (Person person : dao.people()) {
                current.add(row(SyncRecord.Type.person, person.id, person));
            }
            for (Play play : dao.plays()) {
                current.add(row(SyncRecord.Type.play, play.id, play));
            }
            return current;
        });
    }

    String backup(long now) {
        return database.runInTransaction(() -> BackupCodec.write(rows(), dao.favorites(), now));
    }

    BackupCodec.Plan plan(BackupCodec.Backup backup) {
        return database.runInTransaction(() -> BackupCodec.plan(backup, rows(), dao.favorites()));
    }

    /** Ergänzt Einträge aus einer Sicherung; was inzwischen da ist, bleibt unverändert. */
    void addMissing(BackupCodec.Backup backup, long now) {
        database.runInTransaction(() -> {
            BackupCodec.Plan plan = plan(backup);
            if (plan.replacesShelves()) {
                Shelf.defaults().forEach(shelf -> dao.deleteLabel(shelf.id));
            }
            List<SyncRecord> ordered = new ArrayList<>(plan.records());
            ordered.sort(Comparator.comparing(record -> record.type));
            Map<String, String> replacedLabels = new HashMap<>();
            for (SyncRecord record : ordered) {
                if (record.type == SyncRecord.Type.loan && dao.gameExists(record.id)) {
                    Loan loan = SyncCodec.loan(record.id, record.data);
                    // Anders als beim Abgleich soll dieses Handy an kommende Termine erinnern.
                    loan.reminded = loan.remindAt == null || loan.remindAt <= now;
                    dao.saveLoan(loan);
                } else if (!movesGame(record, replacedLabels)) {
                    save(record, replacedLabels);
                }
            }
            plan.favorites().forEach(dao::addFavorite);
        });
    }

    /** Ein Spiel, das inzwischen in einem anderen Fach steht, bleibt dort. */
    private boolean movesGame(SyncRecord record, Map<String, String> replacedLabels) {
        if (record.type != SyncRecord.Type.gameLabel) {
            return false;
        }
        GameLabel link = SyncCodec.link(record.data);
        return dao.isShelf(replacedLabels.getOrDefault(link.labelId, link.labelId)) && dao.hasShelf(link.gameId);
    }

    /**
     * Legt Vorgaben an, die auf jedem Handy gleich sind. Sie gelten als uralt: Hat die Familie sie schon
     * umbenannt oder gelöscht, setzt sich das beim Abgleich durch.
     */
    public void addDefaults(List<Label> labels) {
        database.runInTransaction(() -> {
            for (Label label : labels) {
                if (!dao.labelExists(label.id, label.kind, label.name)) {
                    dao.saveLabel(label);
                    dao.save(List.of(SyncRecord.of(SyncRecord.Type.label, label.id, SyncCodec.toJson(label), 0, true)));
                }
            }
        });
    }

    void markAllPending() {
        dao.markAllPending();
    }

    /** Übernimmt die Antwort des Servers auf sent. Liefert die Spiele, die zurückgegeben wurden. */
    List<String> apply(List<SyncRecord> sent, List<SyncRecord> received) {
        return database.runInTransaction(() -> {
            capture(); // Was während der Übertragung geändert wurde
            sent.forEach(record -> dao.markSent(record.type, record.id, record.updatedAt));
            Map<String, SyncRecord> known = new HashMap<>();
            dao.records().forEach(record -> known.put(record.key(), record));

            // Erst Löschungen, damit ein frei gewordener Name gleich wieder benutzt werden kann. Nur Spiele zuletzt,
            // damit der Stern eines zusammengelegten Spiels auf das verbliebene übergehen kann.
            List<SyncRecord> ordered = new ArrayList<>(received);
            ordered.sort(Comparator.comparing((SyncRecord record) -> record.type)
                    .thenComparing(record -> (record.data != null) != (record.type == SyncRecord.Type.game)));
            Map<String, String> replacedLabels = new HashMap<>();
            List<String> returned = new ArrayList<>();
            for (SyncRecord record : ordered) {
                SyncRecord own = known.get(record.key());
                if (own != null && own.pending && own.updatedAt > record.updatedAt) {
                    continue;
                }
                dao.save(List.of(record));
                if (own != null && SyncCodec.sameData(own.data, record.data)) {
                    continue;
                }
                if (record.data == null) {
                    delete(record);
                    if (record.type == SyncRecord.Type.loan) {
                        returned.add(record.id);
                    }
                } else {
                    save(record, replacedLabels);
                }
            }
            dao.dropExtraShelves();
            capture(); // Folgen, zum Beispiel zusammengelegte Tags
            return returned;
        });
    }

    private void delete(SyncRecord record) {
        switch (record.type) {
            case game -> {
                dao.passOnFavorite(record.id);
                dao.deleteGame(record.id);
            }
            case label -> dao.deleteLabel(record.id);
            case gameLabel -> dao.deleteLink(record.id);
            case loan -> dao.deleteLoan(record.id);
            case person -> dao.deletePerson(record.id);
            case play -> dao.deletePlay(record.id);
        }
    }

    private void save(SyncRecord record, Map<String, String> replacedLabels) {
        switch (record.type) {
            case game -> dao.saveGame(SyncCodec.game(record.id, record.data));
            case label -> saveLabel(SyncCodec.label(record.id, record.data), replacedLabels);
            case gameLabel -> {
                GameLabel link = SyncCodec.link(record.data);
                dao.link(link.gameId, replacedLabels.getOrDefault(link.labelId, link.labelId));
            }
            case loan -> {
                if (dao.gameExists(record.id)) {
                    dao.saveLoan(SyncCodec.loan(record.id, record.data));
                }
            }
            case person -> dao.savePerson(SyncCodec.person(record.data));
            case play -> {
                Play play = SyncCodec.play(record.id, record.data);
                if (dao.gameExists(play.gameId)) {
                    dao.savePlay(play);
                }
            }
        }
    }

    /**
     * Haben zwei Handys denselben Tag angelegt, bleibt überall der mit der kleineren ID. So kommen
     * alle unabhängig voneinander zum selben Ergebnis.
     */
    private void saveLabel(Label label, Map<String, String> replacedLabels) {
        Label twin = dao.findSameName(label.kind, label.name, label.id);
        if (twin == null) {
            dao.saveLabel(label);
        } else if (twin.id.compareTo(label.id) < 0) {
            dao.copyLinks(label.id, twin.id);
            dao.deleteLabel(label.id);
            replacedLabels.put(label.id, twin.id);
        } else {
            // Der Name ist eindeutig, deshalb macht der Zwilling zuerst Platz.
            String name = label.name;
            label.name = label.id;
            dao.saveLabel(label);
            dao.copyLinks(twin.id, label.id);
            dao.deleteLabel(twin.id);
            label.name = name;
            dao.saveLabel(label);
            replacedLabels.put(twin.id, label.id);
        }
    }

    private static SyncRecord row(SyncRecord.Type type, String id, Object row) {
        return SyncRecord.of(type, id, SyncCodec.toJson(row), 0, false);
    }
}
