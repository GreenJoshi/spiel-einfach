package io.github.greenjoshi.spieleinfach.domain;

import androidx.room.Embedded;
import androidx.room.Relation;

public class LoanWithGame {
    @Embedded
    public Loan loan;
    @Relation(parentColumn = "gameId", entityColumn = "id")
    public Game game;
}
