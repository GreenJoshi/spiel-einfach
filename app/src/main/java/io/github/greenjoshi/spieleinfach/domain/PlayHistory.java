package io.github.greenjoshi.spieleinfach.domain;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Wer kennt welches Spiel schon? Zählt nur bei Spielen, die man nur einmal spielen kann. */
public final class PlayHistory {
    public enum Status {
        OPEN("Noch offen"), PARTLY("Teilweise gespielt"), ALL("Von allen gespielt");

        public final String label;

        Status(String label) {
            this.label = label;
        }
    }

    private final List<Person> family;
    private final Map<String, List<Play>> playsByGame = new HashMap<>();

    public PlayHistory(List<Play> plays, List<Person> family) {
        this.family = family;
        plays.forEach(play -> playsByGame.computeIfAbsent(play.gameId, id -> new ArrayList<>()).add(play));
    }

    public List<Person> family() {
        return family;
    }

    public List<Play> plays(Game game) {
        return playsByGame.getOrDefault(game.id, List.of());
    }

    public Status status(Game game) {
        List<Play> plays = game.isPlayedOnce() ? plays(game) : List.of();
        if (plays.isEmpty()) {
            return Status.OPEN;
        }
        Set<String> known = players(game).keySet();
        return hasUnnamedPlay(plays) || !family.isEmpty() && known.containsAll(ids(family))
                ? Status.ALL : Status.PARTLY;
    }

    /** Alle Namen, die bei diesem Spiel eingetragen sind, in der Reihenfolge der Runden. */
    public List<String> playerNames(Game game) {
        return List.copyOf(players(game).values());
    }

    /** group sind IDs von Personen; leer = irgendjemand. */
    public boolean isKnownTo(Game game, Set<String> group) {
        Status status = status(game);
        if (status != Status.PARTLY || group.isEmpty()) {
            return status != Status.OPEN;
        }
        return players(game).keySet().stream().anyMatch(group::contains);
    }

    /** "Schon gespielt" oder "Schon gespielt: Anna, Ben"; leer, wenn noch offen. */
    public String describe(Game game) {
        if (status(game) == Status.OPEN) {
            return "";
        }
        List<String> names = playerNames(game);
        return names.isEmpty() ? "Schon gespielt" : "Schon gespielt: " + String.join(", ", names);
    }

    private Map<String, String> players(Game game) {
        Map<String, String> players = new LinkedHashMap<>();
        for (Play play : plays(game)) {
            play.playerNames().forEach(name -> players.putIfAbsent(Person.idOf(name), name));
        }
        return players;
    }

    private static boolean hasUnnamedPlay(List<Play> plays) {
        return plays.stream().anyMatch(play -> play.playerNames().isEmpty());
    }

    private static Set<String> ids(Collection<Person> people) {
        return people.stream().map(person -> person.id).collect(Collectors.toSet());
    }
}
