package io.github.greenjoshi.spieleinfach.data.sync;

import androidx.annotation.Nullable;

/** Ein Link zur Gästeseite. url ist null, wenn ihn ein anderes Handy angelegt hat. */
public record GuestLink(String name, long expiresAt, @Nullable String url) {
    public boolean isExpired() {
        return expiresAt <= System.currentTimeMillis();
    }
}
