package io.github.greenjoshi.spieleinfach.data.remote;

import java.io.IOException;

/** Fehler einer Online-Quelle mit einem Text, der so angezeigt werden darf. */
public class LookupException extends IOException {
    public LookupException(String userMessage) {
        super(userMessage);
    }
}
