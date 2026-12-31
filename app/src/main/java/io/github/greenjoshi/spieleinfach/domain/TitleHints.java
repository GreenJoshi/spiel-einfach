package io.github.greenjoshi.spieleinfach.domain;

import java.util.EnumSet;
import java.util.Set;
import java.util.regex.Pattern;

/** Erkennt Escape- und Krimispiele am Namen der Reihe, weil Datenbanken das oft nicht angeben. */
public final class TitleHints {
    private static final Pattern ESCAPE = Pattern.compile(
            "^exit\\b|\\bunlock!|\\bescape (room|tales|adventures|game|box)|\\bdeckscape\\b|^adventure games\\b",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern CRIME = Pattern.compile(
            "\\bhidden games\\b|\\bmicro ?macro\\b|\\bcold case|\\bunsolved case|criminal[- ]cabinet"
                    + "|consulting detective|\\bmurder mystery|\\bkrimi", Pattern.CASE_INSENSITIVE);

    private TitleHints() {
    }

    /** Ergänzt Kategorie und "kooperativ", wenn einer der Titel eindeutig ist. */
    public static void apply(Game game, String... titles) {
        for (String title : titles) {
            if (title != null && ESCAPE.matcher(title).find()) {
                add(game, Category.ESCAPE);
            } else if (title != null && CRIME.matcher(title).find()) {
                add(game, Category.CRIME);
            }
        }
    }

    private static void add(Game game, Category category) {
        Set<Category> categories = EnumSet.of(category);
        categories.addAll(Category.parse(game.categories));
        categories.remove(Category.BOARD); // Nur ein Notbehelf, wenn nichts Genaueres bekannt ist.
        game.categories = Category.format(categories);
        game.cooperative = true;
    }
}
