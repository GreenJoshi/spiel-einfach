package io.github.greenjoshi.spieleinfach.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/** Erkennt Spiele, die mehrfach in der Sammlung stehen, etwa weil zwei Handys sie gleichzeitig gescannt haben. */
public final class Duplicates {
    /**
     * Das zuerst angelegte bleibt. Die Reihenfolge muss auf allen Handys gleich sein: Legen zwei gleichzeitig
     * zusammen, würde sonst jedes das Spiel löschen, das das andere behält.
     */
    private static final Comparator<Game> ORDER =
            Comparator.comparingLong((Game game) -> game.addedAt).thenComparing(game -> game.id);

    private Duplicates() {
    }

    /** Gleicher Barcode oder gleiche BGG-Nummer; das erste Spiel jeder Gruppe bleibt beim Zusammenlegen. */
    public static List<List<Game>> find(List<Game> games) {
        List<List<Game>> groups = new ArrayList<>();
        for (Game game : games) {
            List<Game> joined = new ArrayList<>(List.of(game));
            for (Iterator<List<Game>> known = groups.iterator(); known.hasNext(); ) {
                List<Game> group = known.next();
                if (group.stream().anyMatch(other -> isSame(game, other))) {
                    joined.addAll(group);
                    known.remove();
                }
            }
            groups.add(joined);
        }
        return groups.stream().filter(group -> group.size() > 1).map(Duplicates::sort)
                .sorted(Comparator.comparing(group -> group.get(0).title, String.CASE_INSENSITIVE_ORDER))
                .collect(Collectors.toList());
    }

    public static List<Game> sort(List<Game> group) {
        return group.stream().sorted(ORDER).collect(Collectors.toList());
    }

    /** Erkennt eine Gruppe wieder, die absichtlich mehrfach da ist. */
    public static String key(List<Game> group) {
        return group.stream().map(game -> game.id).sorted().collect(Collectors.joining("|"));
    }

    private static boolean isSame(Game one, Game other) {
        return one.ean != null && one.ean.equals(other.ean) || one.bggId != null && one.bggId.equals(other.bggId);
    }

    /** Übernimmt aus other, was game fehlt. Nichts Eigenes geht verloren: Notizen werden aneinandergehängt. */
    public static void combine(Game game, Game other) {
        DetailField.fillGaps(game, other);
        game.ean = game.ean == null ? other.ean : game.ean;
        game.bggId = game.bggId == null ? other.bggId : game.bggId;
        game.bestPlayers = game.bestPlayers == null ? other.bestPlayers : game.bestPlayers;
        game.complexity = game.complexity == null ? other.complexity : game.complexity;
        game.playOnce = game.playOnce == null ? other.playOnce : game.playOnce;
        game.cooperative |= other.cooperative;
        if (game.coverUrl == null || isPhoto(other) && !isPhoto(game)) {
            game.coverUrl = other.coverUrl;
        }
        if (game.notes == null) {
            game.notes = other.notes;
        } else if (other.notes != null && !Objects.equals(game.notes, other.notes)) {
            game.notes += "\n\n" + other.notes;
        }
    }

    private static boolean isPhoto(Game game) {
        return game.coverUrl != null && game.coverUrl.startsWith(Game.PHOTO);
    }
}
