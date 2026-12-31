package io.github.greenjoshi.spieleinfach.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Suchtext, Filter, Tags und Sortierung der Sammlung; unveränderlich. Ein Spiel muss alle gewählten Tags haben. */
public record CollectionQuery(String text, Map<FilterField, Integer> filters, Set<String> tags, SortField sort) {

    public static CollectionQuery all(SortField sort) {
        return new CollectionQuery("", Map.of(), Set.of(), sort);
    }

    /** total zählt alle Spiele vor dem Filtern, hiddenUnknown Spiele, die nur wegen fehlender Angaben ausgeblendet sind. */
    public record Result(List<Game> games, int total, int hiddenUnknown) {
    }

    public CollectionQuery withText(String newText) {
        return new CollectionQuery(newText, filters, tags, sort);
    }

    public CollectionQuery withSort(SortField newSort) {
        return new CollectionQuery(text, filters, tags, newSort);
    }

    /** value null entfernt den Filter. */
    public CollectionQuery withFilter(FilterField field, Integer value) {
        Map<FilterField, Integer> changed = new EnumMap<>(FilterField.class);
        changed.putAll(filters);
        if (value == null) {
            changed.remove(field);
        } else {
            changed.put(field, value);
        }
        return new CollectionQuery(text, Collections.unmodifiableMap(changed), tags, sort);
    }

    public CollectionQuery withTag(String tagId, boolean active) {
        Set<String> changed = new LinkedHashSet<>(tags);
        if (active) {
            changed.add(tagId);
        } else {
            changed.remove(tagId);
        }
        return new CollectionQuery(text, filters, Collections.unmodifiableSet(changed), sort);
    }

    public CollectionQuery withoutFilters() {
        return new CollectionQuery(text, Map.of(), Set.of(), sort);
    }

    public int filterCount() {
        return filters.size() + tags.size();
    }

    /** labelsByGame enthält je Spiel-ID die IDs seiner Tags, Listen und Fächer, shelves den Namen seines Fachs. */
    public Result apply(List<Game> all, Map<String, Set<String>> labelsByGame, Map<String, String> shelves) {
        String needle = text.trim().toLowerCase(Locale.GERMAN);
        List<Game> visible = new ArrayList<>();
        int hiddenUnknown = 0;
        for (Game game : all) {
            if (!game.title.toLowerCase(Locale.GERMAN).contains(needle)
                    || !labelsByGame.getOrDefault(game.id, Set.of()).containsAll(tags)) {
                continue;
            }
            switch (match(game)) {
                case YES -> visible.add(game);
                case UNKNOWN -> hiddenUnknown++;
                case NO -> {
                }
            }
        }
        visible.sort(sort == SortField.SHELF
                ? Comparator.comparing((Game game) -> shelves.get(game.id), Comparator.nullsLast(SortField.german()))
                        .thenComparing(sort.comparator)
                : sort.comparator);
        return new Result(visible, all.size(), hiddenUnknown);
    }

    private FilterField.Match match(Game game) {
        FilterField.Match result = FilterField.Match.YES;
        for (Map.Entry<FilterField, Integer> filter : filters.entrySet()) {
            FilterField.Match match = filter.getKey().match(game, filter.getValue());
            if (match == FilterField.Match.NO) {
                return match;
            }
            if (match == FilterField.Match.UNKNOWN) {
                result = match;
            }
        }
        return result;
    }
}
