package io.github.greenjoshi.spieleinfach.data.sync;

/** Eine Einladung in die gemeinsame Bibliothek. Sie gilt kurz und nur für ein Handy. */
public record Invite(String name, long expiresAt, String url) {
}
