package io.github.greenjoshi.spieleinfach.data.remote;

import java.io.IOException;

/** Fehler einer Online-Quelle mit einem Text, der so angezeigt werden darf. */
public class LookupException extends IOException {
    private final int status;

    public LookupException(String userMessage) {
        this(userMessage, 0);
    }

    LookupException(String userMessage, int status) {
        super(userMessage);
        this.status = status;
    }

    /** Der HTTP-Status, wenn die Quelle unerwartet geantwortet hat, sonst 0. */
    public int status() {
        return status;
    }
}
