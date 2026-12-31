package io.github.greenjoshi.spieleinfach.domain;

import androidx.annotation.Nullable;

import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Spielkategorien nach dem Entwurf des Instituts für Ludologie, auf Familiengebrauch gekürzt. Erst die
 * Spielarten, dann die Merkmale, die sich damit kombinieren lassen. Gespeichert werden die Namen, sie
 * dürfen sich deshalb nicht ändern.
 */
public enum Category {
    BOARD("Brettspiel"), CARDS("Kartenspiel"), TRICK_TAKING("Stichspiel"), DICE("Würfelspiel"), TILES("Legespiel"),
    PEN("Zettel und Stift"), DECK_BUILDING("Deckbau"), BLUFF("Bluffspiel"), PUSH_LUCK("Zocken"), RACE("Rennspiel"),
    CHILDREN("Kinderspiel"), PARTY("Partyspiel"), DEXTERITY("Geschicklichkeit"), REACTION("Aktion und Reaktion"),
    MEMO("Memo-Spiel"),
    CRIME("Krimispiel"), ESCAPE("Escape-Spiel"), ROLE_PLAYING("Rollenspiel"), COLLECTION("Spielesammlung"),
    GAMBLING("Glücksspiel"), TRAVEL("Reisespiel"), OUTDOOR("Outdoor-Spiel"), HYBRID("Hybridspiel"), EXPANSION("Erweiterung"),
    STRATEGY("Strategie"), LOGIC("Logik und Rätsel"), MEMORY("Gedächtnis"), QUIZ("Quiz und Wissen"),
    WORDS("Wörter"), NUMBERS("Rechnen"), LEARNING("Lernspiel"), COMMUNICATION("Kommunikation"),
    CREATIVE("Kreativität"), MOVEMENT("Bewegung"), FANTASY("Fantasy");

    private static final String SEPARATOR = ",";
    /** Sagen wenig über ein Spiel aus und stehen deshalb in der Anzeige hinten. */
    private static final Set<Category> GENERIC = Set.of(BOARD, CARDS, DICE, TILES);
    public final String label;

    Category(String label) {
        this.label = label;
    }

    /** Spielart oder Merkmal? */
    public boolean isKind() {
        return compareTo(EXPANSION) <= 0;
    }

    /** Escape- und Krimispiele kennt man nach einer Runde; Ausnahmen lassen sich am Spiel einstellen. */
    public static boolean isPlayedOnce(Collection<Category> categories) {
        return categories.contains(ESCAPE) || categories.contains(CRIME);
    }

    /** Übergeht unbekannte Namen, zum Beispiel aus einer neueren App-Version. */
    public static List<Category> parse(@Nullable String stored) {
        if (stored == null) {
            return List.of();
        }
        List<String> names = Arrays.asList(stored.split(SEPARATOR));
        return Arrays.stream(values()).filter(category -> names.contains(category.name()))
                .collect(Collectors.toList());
    }

    /** Immer in derselben Reihenfolge; null = keine Angabe. */
    @Nullable
    public static String format(Collection<Category> categories) {
        return categories.isEmpty() ? null : new TreeSet<>(categories).stream().map(Category::name)
                .collect(Collectors.joining(SEPARATOR));
    }

    /** Das Aussagekräftige zuerst, zum Beispiel "Strategie · Brettspiel"; leer, wenn unbekannt. */
    public static String describe(Game game) {
        return labels(game).collect(Collectors.joining(" · "));
    }

    /** Die zuerst angezeigte Kategorie; null, wenn unbekannt. */
    @Nullable
    static String first(Game game) {
        return labels(game).findFirst().orElse(null);
    }

    private static Stream<String> labels(Game game) {
        return parse(game.categories).stream().sorted(Comparator.comparing(GENERIC::contains))
                .map(category -> category.label);
    }
}
