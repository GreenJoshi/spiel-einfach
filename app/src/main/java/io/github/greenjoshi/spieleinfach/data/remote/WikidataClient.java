package io.github.greenjoshi.spieleinfach.data.remote;

import java.util.List;
import java.util.stream.Collectors;

import javax.inject.Inject;
import javax.inject.Singleton;

import io.github.greenjoshi.spieleinfach.domain.Game;
import okhttp3.HttpUrl;
import okhttp3.Request;

/**
 * Eckdaten aus Wikidata (CC0) und die Einleitung der deutschen Wikipedia (CC BY-SA, mit Link), gefunden über
 * die BGG-Nummer. Bewusst über die normale Schnittstelle statt über den Abfragedienst, der oft gedrosselt ist.
 */
@Singleton
public class WikidataClient {
    /** Die Suche nimmt höchstens 300 Zeichen an. */
    public static final int MAX_IDS_PER_REQUEST = 15;
    private static final String WIKIDATA = "www.wikidata.org";
    private static final String WIKIPEDIA = "de.wikipedia.org";
    private final HttpFetcher http;

    @Inject
    public WikidataClient(HttpFetcher http) {
        this.http = http;
    }

    /** Unbekannte Spiele fehlen in der Antwort. Gesetzt sind nur bggId und gefundene Angaben. */
    public List<Game> details(List<Integer> bggIds) throws LookupException {
        String search = bggIds.stream().map(id -> "P2339=" + id).collect(Collectors.joining("|", "haswbstatement:", ""));
        List<String> ids = WikidataParser.parseSearch(get("Wikidata", url("query", WIKIDATA)
                .addQueryParameter("list", "search").addQueryParameter("srsearch", search)
                .addQueryParameter("srlimit", "50").addQueryParameter("srprop", "")));
        if (ids.isEmpty()) {
            return List.of();
        }
        List<WikidataParser.Item> items = WikidataParser.parseItems(get("Wikidata",
                url("wbgetentities", WIKIDATA).addQueryParameter("ids", String.join("|", ids))
                        .addQueryParameter("props", "claims|sitelinks").addQueryParameter("sitefilter", "dewiki")));
        addDescriptions(items);
        return items.stream().map(WikidataParser.Item::game).collect(Collectors.toList());
    }

    /** Ohne Beschreibung sind die Eckdaten trotzdem nützlich. */
    private void addDescriptions(List<WikidataParser.Item> items) {
        List<String> titles = items.stream().map(WikidataParser.Item::article).filter(title -> title != null)
                .distinct().limit(20).collect(Collectors.toList());
        if (titles.isEmpty()) {
            return;
        }
        try {
            WikidataParser.addDescriptions(items, get("Wikipedia", url("query", WIKIPEDIA)
                    .addQueryParameter("prop", "extracts").addQueryParameter("exintro", "1")
                    .addQueryParameter("explaintext", "1").addQueryParameter("exlimit", "20")
                    .addQueryParameter("redirects", "1").addQueryParameter("titles", String.join("|", titles))));
        } catch (LookupException e) {
            // Beim nächsten Aktualisieren wird erneut gefragt.
        }
    }

    private static HttpUrl.Builder url(String action, String host) {
        return new HttpUrl.Builder().scheme("https").host(host).addPathSegments("w/api.php")
                .addQueryParameter("action", action).addQueryParameter("format", "json")
                .addQueryParameter("formatversion", "2");
    }

    private String get(String name, HttpUrl.Builder url) throws LookupException {
        // Wikimedia verlangt eine Kennung der App.
        return http.fetch(new Request.Builder().url(url.build())
                .header("User-Agent", "BoardGameLibrary/1.0 (private Android app)").build(), name);
    }
}
