package io.github.greenjoshi.spieleinfach.domain;

import java.util.Collections;
import java.util.List;
import java.util.Set;

/** Gewünschte Kategorien, von denen eine reicht, und ausgeschlossene, die immer Vorrang haben. */
public record CategoryWish(Set<Category> wanted, Set<Category> excluded) {
    public static final CategoryWish NONE = new CategoryWish(Set.of(), Set.of());

    FilterField.Match match(Game game) {
        List<Category> categories = Category.parse(game.categories);
        if (!Collections.disjoint(categories, excluded)) {
            return FilterField.Match.NO;
        }
        if (wanted.isEmpty()) {
            return FilterField.Match.YES;
        }
        return categories.isEmpty() ? FilterField.Match.UNKNOWN
                : FilterField.Match.of(!Collections.disjoint(categories, wanted));
    }
}
