package io.github.greenjoshi.spieleinfach.data.remote;

import org.w3c.dom.Element;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;

import java.io.StringReader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import javax.xml.parsers.DocumentBuilderFactory;

import io.github.greenjoshi.spieleinfach.domain.Category;
import io.github.greenjoshi.spieleinfach.domain.ChildrensGames;
import io.github.greenjoshi.spieleinfach.domain.Game;
import io.github.greenjoshi.spieleinfach.domain.GameCandidate;

final class BggParser {
    private static final int MAX_RESULTS = BggClient.MAX_IDS_PER_REQUEST;

    private static final Pattern ENTITY = Pattern.compile("&(#\\d{1,7}|[A-Za-z]{2,8});");
    private static final Map<String, String> ENTITIES = Map.ofEntries(Map.entry("quot", "\""), Map.entry("amp", "&"),
            Map.entry("apos", "'"), Map.entry("lt", "<"), Map.entry("gt", ">"), Map.entry("nbsp", " "),
            Map.entry("ndash", "–"), Map.entry("mdash", "—"), Map.entry("hellip", "…"), Map.entry("bull", "•"),
            Map.entry("lsquo", "‘"), Map.entry("rsquo", "’"), Map.entry("ldquo", "“"), Map.entry("rdquo", "”"),
            Map.entry("times", "×"), Map.entry("auml", "ä"), Map.entry("ouml", "ö"), Map.entry("uuml", "ü"),
            Map.entry("Auml", "Ä"), Map.entry("Ouml", "Ö"), Map.entry("Uuml", "Ü"), Map.entry("szlig", "ß"),
            Map.entry("eacute", "é"), Map.entry("egrave", "è"), Map.entry("agrave", "à"), Map.entry("ccedil", "ç"));

    private BggParser() {
    }

    /** BGG sortiert nicht nach Ähnlichkeit, deshalb stehen hier genaue Treffer vorn. */
    static List<GameCandidate> parseSearch(String xml, String title) throws LookupException {
        Map<Integer, GameCandidate> found = new LinkedHashMap<>();
        NodeList items = root(xml).getElementsByTagName("item");
        for (int i = 0; i < items.getLength(); i++) {
            Element item = (Element) items.item(i);
            Integer id = positiveInt(item.getAttribute("id"));
            String name = value(item, "name");
            if (id != null && name != null) {
                found.putIfAbsent(id, new GameCandidate(id, name, value(item, "yearpublished"), null, null));
            }
        }
        String wanted = simplify(title);
        return found.values().stream().sorted(Comparator.comparingInt(game -> distance(simplify(game.name()), wanted)))
                .limit(MAX_RESULTS).collect(Collectors.toList());
    }

    private static int distance(String name, String wanted) {
        return name.equals(wanted) ? 0 : name.startsWith(wanted + " ") ? 1 : (" " + name + " ").contains(" " + wanted + " ")
                ? 2 : 3;
    }

    /** Nur Buchstaben und Ziffern, damit "EXIT – Das Spiel" zu "exit das spiel" passt. */
    private static String simplify(String text) {
        return text.toLowerCase(Locale.GERMAN).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }

    /** Ergänzt die Treffer um Bilder aus einer Detailabfrage. */
    static List<GameCandidate> addImages(List<GameCandidate> candidates, String xml) throws LookupException {
        Map<Integer, Element> byId = new HashMap<>();
        NodeList items = root(xml).getElementsByTagName("item");
        for (int i = 0; i < items.getLength(); i++) {
            Integer id = positiveInt(((Element) items.item(i)).getAttribute("id"));
            if (id != null) {
                byId.put(id, (Element) items.item(i));
            }
        }
        return candidates.stream().map(candidate -> {
            Element item = byId.get(candidate.bggId());
            return item == null ? candidate : candidate.withImages(image(item, "image"), image(item, "thumbnail"));
        }).collect(Collectors.toList());
    }

    private static String image(Element item, String tag) {
        NodeList images = item.getElementsByTagName(tag);
        return images.getLength() == 0 ? null : GameUpcParser.httpsOrNull(images.item(0).getTextContent().trim());
    }

    static List<Game> parseGames(String xml) throws LookupException {
        List<Game> games = new ArrayList<>();
        NodeList items = root(xml).getElementsByTagName("item");
        for (int i = 0; i < items.getLength(); i++) {
            Element item = (Element) items.item(i);
            Integer id = positiveInt(item.getAttribute("id"));
            if (id != null) {
                games.add(toGame(item, id));
            }
        }
        return games;
    }

    private static Game toGame(Element item, int bggId) {
        Game game = new Game();
        game.bggId = bggId;
        String name = valueWhere(item, "name", "type", "primary");
        game.title = name != null ? name : "";
        game.coverUrl = image(item, "image");
        game.minPlayers = positiveInt(value(item, "minplayers"));
        game.maxPlayers = positiveInt(value(item, "maxplayers"));
        game.minMinutes = positiveInt(value(item, "minplaytime"));
        game.maxMinutes = positiveInt(value(item, "maxplaytime"));
        game.minAge = positiveInt(value(item, "minage"));
        game.complexity = positiveDouble(value(item, "averageweight"));
        game.bestPlayers = bestPlayers(valueWhere(item, "result", "name", "bestwith"));
        game.cooperative = hasMechanic(item, "Cooperative Game");
        game.categories = Category.format(BggCategories.from(terms(item)));
        ChildrensGames.apply(game);
        NodeList descriptions = item.getElementsByTagName("description");
        String description = descriptions.getLength() == 0 ? "" : plainText(descriptions.item(0).getTextContent());
        if (!description.isEmpty()) {
            game.description = description;
            game.descriptionUrl = Game.BGG + bggId;
        }
        return game;
    }

    /** BGG verschlüsselt Sonderzeichen doppelt; nach dem Lesen des XML bleiben Angaben wie "&#10;" übrig. */
    static String plainText(String text) {
        Matcher entity = ENTITY.matcher(text);
        StringBuffer plain = new StringBuffer(); // Mit StringBuilder erst ab Android 14.
        while (entity.find()) {
            String name = entity.group(1);
            String decoded = ENTITIES.get(name);
            if (name.startsWith("#")) {
                int code = Integer.parseInt(name.substring(1));
                decoded = Character.isValidCodePoint(code) ? new String(Character.toChars(code)) : "";
            }
            entity.appendReplacement(plain, Matcher.quoteReplacement(decoded != null ? decoded : entity.group()));
        }
        return entity.appendTail(plain).toString().replaceAll("[ \\t\\u00A0]+", " ").replaceAll(" ?\\n ?", "\n")
                .replaceAll("\n{3,}", "\n\n").trim();
    }

    /** Namen aller Kategorien und Mechanismen, dazu die Ranglisten, in denen das Spiel steht. */
    private static Set<String> terms(Element item) {
        Set<String> terms = new HashSet<>();
        NodeList links = item.getElementsByTagName("link");
        for (int i = 0; i < links.getLength(); i++) {
            Element link = (Element) links.item(i);
            if (Set.of("boardgamecategory", "boardgamemechanic").contains(link.getAttribute("type"))) {
                terms.add(link.getAttribute("value"));
            }
        }
        NodeList ranks = item.getElementsByTagName("rank");
        for (int i = 0; i < ranks.getLength(); i++) {
            terms.add(((Element) ranks.item(i)).getAttribute("name"));
        }
        return terms;
    }

    /** "Best with 3–4 players" wird zu "3–4". */
    static String bestPlayers(String text) {
        if (text == null) {
            return null;
        }
        String cleaned = text.replaceAll("[^0-9,–+-]", "").replace(",", ", ");
        return cleaned.isEmpty() ? null : cleaned;
    }

    private static Element root(String xml) throws LookupException {
        // BGG nutzt keine DTD; Ablehnen schließt Angriffe über XML-Entities (XXE) aus.
        if (xml.contains("<!DOCTYPE")) {
            throw new LookupException("Die Antwort von BoardGameGeek war nicht lesbar.");
        }
        try {
            return DocumentBuilderFactory.newInstance().newDocumentBuilder()
                    .parse(new InputSource(new StringReader(xml))).getDocumentElement();
        } catch (Exception e) {
            throw new LookupException("Die Antwort von BoardGameGeek war nicht lesbar.");
        }
    }

    private static boolean hasMechanic(Element item, String mechanic) {
        NodeList links = item.getElementsByTagName("link");
        for (int i = 0; i < links.getLength(); i++) {
            Element link = (Element) links.item(i);
            if ("boardgamemechanic".equals(link.getAttribute("type"))
                    && mechanic.equals(link.getAttribute("value"))) {
                return true;
            }
        }
        return false;
    }

    private static String value(Element parent, String tag) {
        return valueWhere(parent, tag, null, null);
    }

    private static String valueWhere(Element parent, String tag, String attribute, String expected) {
        NodeList nodes = parent.getElementsByTagName(tag);
        for (int i = 0; i < nodes.getLength(); i++) {
            Element node = (Element) nodes.item(i);
            if (attribute == null || expected.equals(node.getAttribute(attribute))) {
                String value = node.getAttribute("value");
                return value.isEmpty() ? null : value;
            }
        }
        return null;
    }

    /** BGG liefert 0 für "unbekannt". */
    private static Integer positiveInt(String text) {
        Double number = positiveDouble(text);
        return number == null ? null : number.intValue();
    }

    private static Double positiveDouble(String text) {
        try {
            double number = Double.parseDouble(text);
            return number > 0 ? number : null;
        } catch (NumberFormatException | NullPointerException e) {
            return null;
        }
    }
}
