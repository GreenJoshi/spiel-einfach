package io.github.greenjoshi.spieleinfach.data.remote;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import io.github.greenjoshi.spieleinfach.domain.Category;

/**
 * Übersetzt BGG-Kategorien und -Mechanismen in die eigenen Kategorien. BGG kennt keine Kategorie
 * "Brettspiel"; sie gilt, wenn sonst keine Spielart passt. Das Ergebnis ist ein Vorschlag, den man
 * beim Bearbeiten ändern kann.
 */
final class BggCategories {
    /** Die erste passende Spielart gewinnt, Eindeutiges steht deshalb vorn. */
    private static final List<Map.Entry<String, Category>> KINDS = List.of(
            Map.entry("Expansion for Base-game", Category.EXPANSION),
            Map.entry("Escape Room Game", Category.ESCAPE),
            Map.entry("Murder/Mystery", Category.CRIME), Map.entry("Murder / Mystery", Category.CRIME),
            Map.entry("Party Game", Category.PARTY),
            Map.entry("Action / Dexterity", Category.DEXTERITY),
            Map.entry("Real-time", Category.REACTION),
            Map.entry("Dice", Category.DICE),
            Map.entry("Card Game", Category.CARDS),
            Map.entry("Tile Placement", Category.TILES));
    private static final Map<String, Category> TRAITS = Map.ofEntries(
            Map.entry("Children's Game", Category.CHILDREN), Map.entry("childrensgames", Category.CHILDREN),
            Map.entry("Trick-taking", Category.TRICK_TAKING),
            Map.entry("Paper-and-Pencil", Category.PEN), Map.entry("Bluffing", Category.BLUFF),
            Map.entry("Deck, Bag, and Pool Building", Category.DECK_BUILDING),
            Map.entry("Push Your Luck", Category.PUSH_LUCK),
            // Nicht "Race": So nennt BGG auch Wettläufe um Punkte wie bei Catan.
            Map.entry("Racing", Category.RACE),
            Map.entry("Abstract Strategy", Category.STRATEGY), Map.entry("strategygames", Category.STRATEGY),
            Map.entry("abstracts", Category.STRATEGY), Map.entry("Economic", Category.STRATEGY),
            Map.entry("Puzzle", Category.LOGIC), Map.entry("Deduction", Category.LOGIC),
            Map.entry("Memory", Category.MEMORY), Map.entry("Trivia", Category.QUIZ),
            Map.entry("Word Game", Category.WORDS), Map.entry("Math", Category.NUMBERS),
            Map.entry("Educational", Category.LEARNING), Map.entry("Storytelling", Category.COMMUNICATION),
            Map.entry("Acting", Category.COMMUNICATION), Map.entry("Negotiation", Category.COMMUNICATION),
            Map.entry("Drawing", Category.CREATIVE), Map.entry("Line Drawing", Category.CREATIVE),
            Map.entry("Fantasy", Category.FANTASY));

    private BggCategories() {
    }

    /** terms: Namen der Kategorien, Mechanismen und Ranglisten eines Spiels. */
    static Set<Category> from(Set<String> terms) {
        Set<Category> found = EnumSet.noneOf(Category.class);
        if (terms.isEmpty()) {
            return found;
        }
        found.add(KINDS.stream().filter(kind -> terms.contains(kind.getKey())).map(Map.Entry::getValue)
                .findFirst().orElse(Category.BOARD));
        TRAITS.forEach((term, category) -> {
            if (terms.contains(term)) {
                found.add(category);
            }
        });
        return found;
    }
}
