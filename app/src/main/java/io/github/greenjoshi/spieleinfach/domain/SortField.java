package io.github.greenjoshi.spieleinfach.domain;

import java.text.Collator;
import java.util.Comparator;
import java.util.Locale;
import java.util.function.Function;

/** Sortierungen der Sammlung. Spiele ohne Angabe stehen immer am Ende, bei Gleichstand zählt der Titel. */
public enum SortField {
    TITLE("Titel", byTitle()),
    /** Alphabetisch nach der Kategorie, die auf der Kachel vorn steht. */
    CATEGORY("Kategorie", Comparator.comparing(Category::first, Comparator.nullsLast(german()))),
    ADDED("Zuletzt hinzugefügt", Comparator.comparing((Game game) -> game.addedAt).reversed()),
    DURATION("Kürzeste zuerst", unknownLast(game -> game.maxMinutes != null ? game.maxMinutes : game.minMinutes)),
    COMPLEXITY("Leichteste zuerst", unknownLast(game -> game.complexity)),
    AGE("Mindestalter", unknownLast(game -> game.minAge)),
    /** Das Fach steht nicht am Spiel; die Reihenfolge der Fächer ergänzt {@link CollectionQuery}. */
    SHELF("Standort", byTitle());

    public final String label;
    public final Comparator<Game> comparator;

    SortField(String label, Comparator<Game> comparator) {
        this.label = label;
        this.comparator = comparator.thenComparing(byTitle());
    }

    private static Comparator<Game> byTitle() {
        return Comparator.comparing(game -> game.title, german());
    }

    static Comparator<String> german() {
        Collator collator = Collator.getInstance(Locale.GERMAN);
        return collator::compare;
    }

    private static <T extends Comparable<T>> Comparator<Game> unknownLast(Function<Game, T> value) {
        return Comparator.comparing(value, Comparator.nullsLast(Comparator.naturalOrder()));
    }
}
