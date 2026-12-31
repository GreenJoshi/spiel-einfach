package io.github.greenjoshi.spieleinfach.domain;

import androidx.annotation.Nullable;

import java.util.List;

/**
 * Suchtreffer einer Online-Quelle, aus dem ein {@link Game} werden kann; thumbnailUrl = kleines Bild. editions
 * sind die deutschen Ausgaben, wenn es mehrere gibt; jede davon ist selbst ein Treffer mit einer editionId.
 */
public record GameCandidate(int bggId, String name, @Nullable String year, @Nullable String coverUrl,
                            @Nullable String thumbnailUrl, @Nullable Integer editionId,
                            List<GameCandidate> editions) {
    public GameCandidate(int bggId, String name, @Nullable String year, @Nullable String coverUrl,
                         @Nullable String thumbnailUrl) {
        this(bggId, name, year, coverUrl, thumbnailUrl, null, List.of());
    }

    public GameCandidate withImages(@Nullable String cover, @Nullable String thumbnail) {
        return new GameCandidate(bggId, name, year, cover, thumbnail, editionId, editions);
    }
}
