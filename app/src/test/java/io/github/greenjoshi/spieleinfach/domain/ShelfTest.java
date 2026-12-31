package io.github.greenjoshi.spieleinfach.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

public class ShelfTest {
    private final Set<String> ids = Shelf.defaults().stream().map(label -> label.id).collect(Collectors.toSet());

    @Test
    public void startsWithTheAgreedShelves() {
        assertEquals(List.of("Kinder", "Exit", "Krimi", "Wörter", "Wissen", "Karten und Stich",
                "Party und Kommunikation", "Strategie"),
                Shelf.defaults().stream().map(label -> label.name).collect(Collectors.toList()));
    }

    @Test
    public void suggestsTheMostTellingCategory() {
        assertEquals("shelf-children", Shelf.suggest(List.of(Category.PARTY, Category.CHILDREN), ids));
        assertEquals("shelf-escape", Shelf.suggest(List.of(Category.LOGIC, Category.CRIME, Category.ESCAPE), ids));
        assertEquals("shelf-tricks", Shelf.suggest(List.of(Category.CARDS, Category.PARTY), ids));
        assertEquals("shelf-tricks", Shelf.suggest(List.of(Category.CARDS, Category.STRATEGY, Category.LEARNING), ids));
        assertEquals("shelf-communication", Shelf.suggest(List.of(Category.PARTY), ids));
        assertNull(Shelf.suggest(List.of(Category.LOGIC), ids));
        assertNull(Shelf.suggest(List.of(Category.ESCAPE), Set.of()));
    }
}
