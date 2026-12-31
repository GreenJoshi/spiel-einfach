package io.github.greenjoshi.spieleinfach.ui;

import androidx.annotation.Nullable;

/** Eine Meldung, die nach dem Drehen des Handys nicht noch einmal erscheinen soll. */
final class Event<T> {
    private T content;

    Event(T content) {
        this.content = content;
    }

    /** Liefert den Inhalt nur beim ersten Mal. */
    @Nullable
    T take() {
        T taken = content;
        content = null;
        return taken;
    }
}
