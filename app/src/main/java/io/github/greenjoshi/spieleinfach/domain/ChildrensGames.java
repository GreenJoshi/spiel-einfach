package io.github.greenjoshi.spieleinfach.domain;

import java.util.EnumSet;
import java.util.Set;

/**
 * Entscheidet nach dem Alter, was ein Kinderspiel ist. BGG allein reicht nicht, dort zählen auch
 * Familienspiele ab 8 dazu.
 */
public final class ChildrensGames {
    private static final int SCHOOL_AGE = 6;

    private ChildrensGames() {
    }

    /** listed: Eine Quelle nennt es Kinderspiel; das gilt nur, wenn das Alter nicht dagegen spricht. */
    public static boolean matches(Game game, boolean listed) {
        return game.minAge == null ? listed : game.minAge < SCHOOL_AGE || listed && game.minAge == SCHOOL_AGE;
    }

    /** Für frisch abgerufene Spiele: ergänzt oder entfernt die Kategorie. */
    public static void apply(Game game) {
        Set<Category> categories = EnumSet.noneOf(Category.class);
        categories.addAll(Category.parse(game.categories));
        if (matches(game, categories.contains(Category.CHILDREN))) {
            categories.add(Category.CHILDREN);
        } else {
            categories.remove(Category.CHILDREN);
        }
        game.categories = Category.format(categories);
    }
}
