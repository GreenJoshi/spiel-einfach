package io.github.greenjoshi.spieleinfach.data.remote;

import java.util.List;
import java.util.stream.Collectors;

import javax.inject.Inject;
import javax.inject.Singleton;

import io.github.greenjoshi.spieleinfach.data.sync.FamilyServer;
import io.github.greenjoshi.spieleinfach.domain.Game;
import io.github.greenjoshi.spieleinfach.domain.GameCandidate;
import okhttp3.HttpUrl;
import okhttp3.Request;

/**
 * Titelsuche und Spieldetails von BoardGameGeek (XML API2): mit eigenem Token direkt, sonst über den
 * Familienserver, falls der einen hat.
 */
@Singleton
public class BggClient {
    /** Mehr Spiele nimmt BGG nicht auf einmal an. */
    public static final int MAX_IDS_PER_REQUEST = 20;
    private static final int CATAN = 13;
    private final HttpFetcher http;
    private final BggToken token;
    private final FamilyServer server;

    @Inject
    public BggClient(HttpFetcher http, BggToken token, FamilyServer server) {
        this.server = server;
        this.http = http;
        this.token = token;
    }

    public boolean isConfigured() {
        return token.isPresent() || server.offersBgg();
    }

    /** Fragt probeweise ein bekanntes Spiel ab; die Ausnahme sagt, was nicht stimmt. */
    public void check(String candidate) throws LookupException {
        if (BggParser.parseGames(get(thing(List.of(CATAN)), candidate)).isEmpty()) {
            throw new LookupException("BoardGameGeek antwortet nicht wie erwartet.");
        }
    }

    public List<GameCandidate> search(String title) throws LookupException {
        List<GameCandidate> found = BggParser.parseSearch(get(endpoint("search")
                .addQueryParameter("type", "boardgame")
                .addQueryParameter("query", title).build()), title);
        if (found.isEmpty()) {
            return found;
        }
        try {
            return BggParser.addImages(found, get(thing(found.stream().map(GameCandidate::bggId)
                    .collect(Collectors.toList()))));
        } catch (LookupException e) {
            return found; // Ohne Bilder lässt sich auch auswählen.
        }
    }

    public List<Game> details(List<Integer> bggIds) throws LookupException {
        return BggParser.parseGames(get(thing(bggIds)));
    }

    private static HttpUrl thing(List<Integer> bggIds) {
        return endpoint("thing")
                .addQueryParameter("id", bggIds.stream().map(String::valueOf).collect(Collectors.joining(",")))
                .addQueryParameter("stats", "1").build();
    }

    private static HttpUrl.Builder endpoint(String name) {
        return new HttpUrl.Builder().scheme("https").host("boardgamegeek.com")
                .addPathSegment("xmlapi2").addPathSegment(name);
    }

    /** Der Server versteht dieselben Abfragen, nur unter eigener Adresse. */
    private String get(HttpUrl url) throws LookupException {
        return token.isPresent() ? get(url, token.get()) : http.fetch(server.get(
                "v1/bgg/" + url.pathSegments().get(url.pathSize() - 1), url.encodedQuery()), FamilyServer.NAME);
    }

    private String get(HttpUrl url, String bearer) throws LookupException {
        return http.fetch(new Request.Builder().url(url)
                .header("Authorization", "Bearer " + bearer).build(), "BoardGameGeek");
    }
}
