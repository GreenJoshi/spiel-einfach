package io.github.greenjoshi.spieleinfach.domain;

import androidx.room.Embedded;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class LabelWithCount {
    @Embedded
    public Label label;
    public int gameCount;

    /** Name des Fachs je Spiel-ID; Spiele ohne Fach fehlen. */
    public static Map<String, String> shelves(List<LabelWithCount> labels, List<GameLabel> links) {
        Map<String, String> names = labels.stream().filter(entry -> entry.label.kind == Label.Kind.SHELF)
                .collect(Collectors.toMap(entry -> entry.label.id, entry -> entry.label.name));
        return links.stream().filter(link -> names.containsKey(link.labelId)).collect(Collectors.toMap(
                link -> link.gameId, link -> names.get(link.labelId), (a, b) -> a));
    }
}
