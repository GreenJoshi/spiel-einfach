package io.github.greenjoshi.spieleinfach.data.sync;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Findet heraus, was sich seit dem letzten Vergleich geändert hat. */
final class SyncDiff {
    private SyncDiff() {
    }

    /** Liefert neue, geänderte und gelöschte Einträge als "pending". current enthält nur data. */
    static List<SyncRecord> changes(Collection<SyncRecord> known, Collection<SyncRecord> current, long now) {
        Map<String, SyncRecord> knownByKey = known.stream()
                .collect(Collectors.toMap(SyncRecord::key, Function.identity()));
        Set<String> present = new HashSet<>();
        List<SyncRecord> changes = new ArrayList<>();
        for (SyncRecord row : current) {
            present.add(row.key());
            SyncRecord old = knownByKey.get(row.key());
            if (old == null || !SyncCodec.sameData(old.data, row.data)) {
                changes.add(changed(row, row.data, old, now));
            }
        }
        for (SyncRecord old : known) {
            if (old.data != null && !present.contains(old.key())) {
                changes.add(changed(old, null, old, now));
            }
        }
        return changes;
    }

    /** Immer neuer als der bekannte Stand, auch wenn die Uhr eines anderen Handys vorgeht. */
    private static SyncRecord changed(SyncRecord row, String data, SyncRecord old, long now) {
        long updatedAt = old == null ? now : Math.max(now, old.updatedAt + 1);
        return SyncRecord.of(row.type, row.id, data, updatedAt, true);
    }
}
