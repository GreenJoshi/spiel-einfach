package io.github.greenjoshi.spieleinfach.domain;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

import java.util.Locale;

/**
 * Jemand aus der Familie, für "Wer hat das Spiel schon gespielt?". Die ID ergibt sich aus dem Namen:
 * Legen zwei Handys denselben Namen an, ist es von selbst dieselbe Person.
 */
@Entity(tableName = "people")
public class Person {
    public static final int MAX_NAME = 40;

    @PrimaryKey
    @NonNull
    public String id = "";
    @NonNull
    public String name = "";

    public static Person of(String name) {
        Person person = new Person();
        person.name = name.trim();
        person.id = idOf(name);
        return person;
    }

    public static String idOf(String name) {
        return name.trim().toLowerCase(Locale.GERMAN);
    }
}
