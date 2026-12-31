package io.github.greenjoshi.spieleinfach.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;

public class LoanTest {
    private static final ZoneId ZONE = ZoneId.of("Europe/Berlin");
    private static final LocalDate TODAY = LocalDate.of(2026, 3, 20);
    private final Loan loan = new Loan();

    @Test
    public void remindsInTheEveningAcrossDaylightSaving() {
        loan.reminded = true;
        loan.remindIn(30, TODAY, ZONE);
        assertEquals(ZonedDateTime.of(2026, 4, 19, 18, 0, 0, 0, ZONE).toInstant(), Instant.ofEpochMilli(loan.remindAt));
        assertFalse(loan.reminded);
        assertEquals(Integer.valueOf(30), loan.reminderDaysLeft(TODAY, ZONE));
        assertEquals(Integer.valueOf(1), loan.reminderDaysLeft(TODAY.plusDays(29), ZONE));
        assertNull(loan.reminderDaysLeft(TODAY.plusDays(30), ZONE));
    }

    @Test
    public void reminderIsOptional() {
        for (Integer days : new Integer[]{null, 0}) {
            loan.remindIn(days, TODAY, ZONE);
            assertNull(loan.remindAt);
            assertNull(loan.reminderDaysLeft(TODAY, ZONE));
            assertFalse(loan.isDue(Long.MAX_VALUE));
        }
    }

    @Test
    public void dueFromTheReminderOn() {
        loan.remindIn(1, TODAY, ZONE);
        assertFalse(loan.isDue(loan.remindAt - 1));
        assertTrue(loan.isDue(loan.remindAt));
    }
}
