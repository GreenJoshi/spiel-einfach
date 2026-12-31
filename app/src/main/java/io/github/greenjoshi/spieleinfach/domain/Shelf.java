package io.github.greenjoshi.spieleinfach.domain;

import androidx.annotation.Nullable;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Die Fächer, mit denen die App beginnt; danach lassen sie sich frei umbenennen und löschen. Die Reihenfolge
 * entscheidet, welches Fach für ein Spiel mit mehreren Kategorien vorgeschlagen wird.
 */
public enum Shelf {
    CHILDREN("Kinder", Category.CHILDREN),
    ESCAPE("Exit", Category.ESCAPE),
    CRIME("Krimi", Category.CRIME),
    WORDS("Wörter", Category.WORDS),
    KNOWLEDGE("Wissen", Category.QUIZ),
    TRICKS("Karten und Stich", Category.TRICK_TAKING),
    COMMUNICATION("Party und Kommunikation", Category.COMMUNICATION),
    CARDS(TRICKS, Category.CARDS),
    STRATEGY("Strategie", Category.STRATEGY),
    PARTY(COMMUNICATION, Category.PARTY),
    LEARNING(KNOWLEDGE, Category.LEARNING);

    private final String id;
    private final String label;
    private final Set<Category> categories;
    private final boolean repeated;

    Shelf(String label, Category... categories) {
        // Auf allen Handys gleich, damit beim Abgleich keine doppelten Fächer entstehen.
        id = "shelf-" + name().toLowerCase(Locale.ROOT);
        this.label = label;
        this.categories = Set.of(categories);
        repeated = false;
    }

    /** Eine nachrangige Regel für ein Fach, das es weiter oben schon gibt. */
    Shelf(Shelf same, Category... categories) {
        id = same.id;
        label = same.label;
        this.categories = Set.of(categories);
        repeated = true;
    }

    public static List<Label> defaults() {
        return Arrays.stream(values()).filter(shelf -> !shelf.repeated).map(shelf -> {
            Label label = new Label();
            label.id = shelf.id;
            label.kind = Label.Kind.SHELF;
            label.name = shelf.label;
            return label;
        }).collect(Collectors.toList());
    }

    /** Die ID des passenden Fachs, sofern es noch existiert; sonst null. */
    @Nullable
    public static String suggest(Collection<Category> categories, Set<String> existingIds) {
        return Arrays.stream(values()).filter(shelf -> existingIds.contains(shelf.id)
                && shelf.categories.stream().anyMatch(categories::contains))
                .map(shelf -> shelf.id).findFirst().orElse(null);
    }
}
