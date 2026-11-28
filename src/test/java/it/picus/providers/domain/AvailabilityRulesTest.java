package it.picus.providers.domain;

import it.picus.providers.api.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AvailabilityRulesTest {
    private WeeklyAvailability slot(int start, int end) {
        return new WeeklyAvailability(DayOfWeek.MONDAY, LocalTime.of(start, 0), LocalTime.of(end, 0));
    }
    @Test void requiresDayAndPositiveSameDayInterval() {
        assertThrows(IllegalArgumentException.class, () -> new WeeklyAvailability(null, LocalTime.NOON, LocalTime.MAX));
        assertThrows(IllegalArgumentException.class, () -> slot(12, 12));
        assertThrows(IllegalArgumentException.class, () -> slot(16, 10));
        assertThrows(IllegalArgumentException.class, () -> AvailabilityRules.normalizeWeekly(List.of()));
        assertThrows(IllegalArgumentException.class, () -> new UnavailabilityPeriod(LocalDateTime.MAX, LocalDateTime.MIN));
    }
    @Test void sortsAndMergesAdjacentSlotsButRejectsOverlaps() {
        assertEquals(List.of(slot(9, 12)), AvailabilityRules.normalizeWeekly(List.of(slot(10, 12), slot(9, 10))));
        assertThrows(IllegalArgumentException.class, () -> AvailabilityRules.normalizeWeekly(List.of(slot(9, 12), slot(11, 13))));
        assertThrows(IllegalArgumentException.class, () -> AvailabilityRules.normalizeWeekly(List.of(slot(9, 12), slot(9, 12))));
    }
    @Test void checksFullCoverageAndBlackoutBoundariesWithoutImplyingAcceptance() {
        LocalDateTime monday = LocalDateTime.of(2026, 11, 30, 9, 0);
        var weekly = List.of(slot(9, 12));
        var blackout = List.of(new UnavailabilityPeriod(monday.plusHours(1), monday.plusHours(2)));
        assertTrue(AvailabilityRules.covers(weekly, blackout, monday, monday.plusHours(1)));
        assertFalse(AvailabilityRules.covers(weekly, blackout, monday.plusMinutes(30), monday.plusMinutes(90)));
        assertTrue(AvailabilityRules.covers(weekly, blackout, monday.plusHours(2), monday.plusHours(3)));
        assertFalse(AvailabilityRules.covers(weekly, blackout, monday.minusMinutes(1), monday.plusMinutes(30)));
        assertFalse(AvailabilityRules.covers(weekly, blackout, monday.plusDays(1), monday.plusDays(1).plusHours(1)));
        assertFalse(AvailabilityRules.covers(weekly, blackout, monday, monday.plusDays(1)));
        assertThrows(IllegalArgumentException.class, () -> AvailabilityRules.covers(weekly, blackout, monday, monday));
    }
    @Test void rejectsOverlappingExceptionsAndCopiesCommandCollections() {
        LocalDateTime start = LocalDateTime.of(2026, 11, 30, 9, 0);
        assertThrows(IllegalArgumentException.class, () -> AvailabilityRules.normalizeExceptions(List.of(
                new UnavailabilityPeriod(start, start.plusHours(2)), new UnavailabilityPeriod(start.plusHours(1), start.plusHours(3)))));
        var mutable = new ArrayList<>(List.of(slot(9, 10)));
        var command = new ProviderOfferCommand(UUID.randomUUID(), Set.of(DeliveryMode.REMOTE), null, mutable, List.of());
        mutable.clear();
        assertEquals(1, command.availability().size());
        assertThrows(UnsupportedOperationException.class, () -> command.availability().clear());
    }
}
