package io.github.greenjoshi.spieleinfach.domain;

import java.util.List;

/** Automatische Listen für Spiele, die man nur einmal spielen kann. */
public enum OnceGroup {
    ESCAPE("Escape-Spiele"), CRIME("Krimispiele"), OTHER("Nur einmal spielbar");

    public final String label;

    OnceGroup(String label) {
        this.label = label;
    }

    public boolean contains(Game game) {
        if (!game.isPlayedOnce()) {
            return false;
        }
        List<Category> categories = Category.parse(game.categories);
        boolean escape = categories.contains(Category.ESCAPE);
        boolean crime = categories.contains(Category.CRIME);
        return switch (this) {
            case ESCAPE -> escape;
            case CRIME -> crime;
            case OTHER -> !escape && !crime;
        };
    }
}
