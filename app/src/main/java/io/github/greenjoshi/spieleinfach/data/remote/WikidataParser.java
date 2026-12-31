package io.github.greenjoshi.spieleinfach.data.remote;

import androidx.annotation.Nullable;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.IntStream;

import io.github.greenjoshi.spieleinfach.domain.Category;
import io.github.greenjoshi.spieleinfach.domain.ChildrensGames;
import io.github.greenjoshi.spieleinfach.domain.Game;
import okhttp3.HttpUrl;

final class WikidataParser {
    /** Mehr ist bei Personen, Minuten und Jahren kein sinnvoller Wert. */
    private static final int MAX_VALUE = 1000;
    private static final int MAX_DESCRIPTION = 400;
    private static final Pattern SENTENCE_END = Pattern.compile("(?<=[\\p{L})“\"]{3}[.!?]) (?=[\\p{Lu}„])");
    private static final String MINUTES = "Q7727";
    private static final Set<String> COOPERATIVE = Set.of("Q1783817", "Q1418321", "Q105745137");
    private static final String BOARD_GAME = "Q131436";
    private static final Map<String, Category> CATEGORIES = Map.ofEntries(
            Map.entry("Q60474521", Category.EXPANSION), Map.entry("Q142714", Category.CARDS),
            Map.entry("Q3177859", Category.CARDS), Map.entry("Q1191150", Category.TRICK_TAKING),
            Map.entry("Q734698", Category.CARDS), Map.entry("Q15804899", Category.CARDS),
            Map.entry("Q1515156", Category.DICE), Map.entry("Q1272194", Category.TILES),
            Map.entry("Q839864", Category.PARTY), Map.entry("Q1368898", Category.DEXTERITY),
            Map.entry("Q106869518", Category.MEMO), Map.entry("Q160738", Category.ROLE_PLAYING),
            Map.entry("Q1643932", Category.ROLE_PLAYING), Map.entry("Q1150710", Category.STRATEGY),
            Map.entry("Q573573", Category.STRATEGY), Map.entry("Q1182245", Category.LOGIC),
            Map.entry("Q10499647", Category.QUIZ), Map.entry("Q15220419", Category.WORDS),
            Map.entry("Q1140363", Category.LEARNING), Map.entry("Q7620492", Category.COMMUNICATION),
            Map.entry("Q132311", Category.FANTASY));

    private WikidataParser() {
    }

    /** Ein Spiel und der Titel seines Artikels in der deutschen Wikipedia, falls es einen gibt. */
    record Item(Game game, @Nullable String article) {
    }

    private interface Reader<T> {
        T read(JsonObject root);
    }

    private static <T> T read(String json, Reader<T> reader) throws LookupException {
        try {
            return reader.read(JsonParser.parseString(json).getAsJsonObject());
        } catch (RuntimeException e) {
            throw new LookupException("Die Antwort von Wikidata war nicht lesbar.");
        }
    }

    static List<String> parseSearch(String json) throws LookupException {
        return read(json, root -> {
            List<String> ids = new ArrayList<>();
            for (JsonElement hit : root.getAsJsonObject("query").getAsJsonArray("search")) {
                ids.add(hit.getAsJsonObject().get("title").getAsString());
            }
            return ids;
        });
    }

    /** Ein Eintrag kann mehrere BGG-Nummern haben, etwa für Neuauflagen; jede ergibt ein Spiel. */
    static List<Item> parseItems(String json) throws LookupException {
        return read(json, root -> {
            List<Item> items = new ArrayList<>();
            for (Map.Entry<String, JsonElement> entity : root.getAsJsonObject("entities").entrySet()) {
                JsonObject content = entity.getValue().getAsJsonObject();
                if (!content.has("claims")) {
                    continue;
                }
                JsonObject claims = content.getAsJsonObject("claims");
                JsonObject links = content.has("sitelinks") && content.get("sitelinks").isJsonObject()
                        ? content.getAsJsonObject("sitelinks") : new JsonObject();
                String article = links.has("dewiki")
                        ? links.getAsJsonObject("dewiki").get("title").getAsString() : null;
                for (JsonElement bggId : values(claims, "P2339")) {
                    if (bggId.getAsString().matches("\\d{1,9}")) {
                        items.add(new Item(toGame(claims, Integer.parseInt(bggId.getAsString())), article));
                    }
                }
            }
            return items;
        });
    }

    static void addDescriptions(List<Item> items, String json) throws LookupException {
        read(json, root -> {
            JsonObject query = root.getAsJsonObject("query");
            Map<String, String> renamed = new HashMap<>();
            for (String kind : List.of("normalized", "redirects")) {
                if (query.has(kind)) {
                    for (JsonElement change : query.getAsJsonArray(kind)) {
                        renamed.put(change.getAsJsonObject().get("from").getAsString(),
                                change.getAsJsonObject().get("to").getAsString());
                    }
                }
            }
            Map<String, String> texts = new HashMap<>();
            for (JsonElement page : query.getAsJsonArray("pages")) {
                JsonObject content = page.getAsJsonObject();
                if (content.has("extract")) {
                    texts.put(content.get("title").getAsString(), shorten(content.get("extract").getAsString()));
                }
            }
            for (Item item : items) {
                String title = item.article() == null ? null : renamed.getOrDefault(item.article(), item.article());
                title = renamed.getOrDefault(title, title);
                String text = texts.getOrDefault(title, "");
                if (!text.isEmpty()) {
                    item.game().description = text;
                    item.game().descriptionUrl = new HttpUrl.Builder().scheme("https").host("de.wikipedia.org")
                            .addPathSegment("wiki").addPathSegment(title.replace(' ', '_')).build().toString();
                }
            }
            return null;
        });
    }

    /** Ganze Sätze bis etwa 400 Zeichen; "z. B." oder "20. Geburtstag" gelten nicht als Satzende. */
    static String shorten(String text) {
        String clean = text.replaceAll("\\s+", " ").trim();
        if (clean.length() <= MAX_DESCRIPTION) {
            return clean;
        }
        Matcher end = SENTENCE_END.matcher(clean);
        int cut = 0;
        while (end.find() && end.start() <= MAX_DESCRIPTION) {
            cut = end.start();
        }
        return cut > 0 ? clean.substring(0, cut)
                : clean.substring(0, clean.lastIndexOf(' ', MAX_DESCRIPTION)) + " …";
    }

    private static Game toGame(JsonObject claims, int bggId) {
        Game game = new Game();
        game.bggId = bggId;
        game.minPlayers = numbers(claims, "P1872", null).min().stream().boxed().findFirst().orElse(null);
        // Mehrere Angaben entstehen oft durch Erweiterungen, deshalb gilt die kleinste Höchstzahl.
        game.maxPlayers = numbers(claims, "P1873", null).min().stream().boxed().findFirst().orElse(null);
        game.minMinutes = numbers(claims, "P2047", MINUTES).min().stream().boxed().findFirst().orElse(null);
        game.maxMinutes = numbers(claims, "P2047", MINUTES).max().stream().boxed().findFirst().orElse(null);
        game.minAge = numbers(claims, "P2899", null).max().stream().boxed().findFirst().orElse(null);
        Set<String> kinds = new HashSet<>();
        for (String property : List.of("P31", "P136", "P4151")) {
            values(claims, property).forEach(value -> kinds.add(value.getAsJsonObject().get("id").getAsString()));
        }
        game.cooperative = COOPERATIVE.stream().anyMatch(kinds::contains);
        Set<Category> categories = EnumSet.noneOf(Category.class);
        CATEGORIES.forEach((kind, category) -> {
            if (kinds.contains(kind)) {
                categories.add(category);
            }
        });
        if (categories.contains(Category.TRICK_TAKING)) {
            categories.add(Category.CARDS);
        }
        if (categories.isEmpty() && kinds.contains(BOARD_GAME)) {
            categories.add(Category.BOARD);
        }
        game.categories = Category.format(categories);
        ChildrensGames.apply(game);
        return game;
    }

    /** Sinnvolle Zahlen; unit schränkt auf eine Einheit ein. */
    private static IntStream numbers(JsonObject claims, String property, @Nullable String unit) {
        return values(claims, property).stream().map(JsonElement::getAsJsonObject)
                .filter(value -> unit == null || value.get("unit").getAsString().endsWith("/" + unit))
                .mapToDouble(value -> Double.parseDouble(value.get("amount").getAsString()))
                .filter(number -> number >= 1 && number <= MAX_VALUE).mapToInt(number -> (int) number);
    }

    /** Wie in Wikidata üblich: bevorzugte Angaben, sonst die normalen, nie die überholten. */
    private static List<JsonElement> values(JsonObject claims, String property) {
        List<JsonElement> preferred = new ArrayList<>();
        List<JsonElement> normal = new ArrayList<>();
        if (claims.has(property)) {
            for (JsonElement element : claims.getAsJsonArray(property)) {
                JsonObject claim = element.getAsJsonObject();
                JsonObject fact = claim.getAsJsonObject("mainsnak");
                String rank = claim.has("rank") ? claim.get("rank").getAsString() : "normal";
                if (fact.has("datavalue") && !rank.equals("deprecated")) {
                    (rank.equals("preferred") ? preferred : normal).add(fact.getAsJsonObject("datavalue").get("value"));
                }
            }
        }
        return preferred.isEmpty() ? normal : preferred;
    }
}
