package it.picus.operators.application;

import static org.junit.jupiter.api.Assertions.*;

import it.picus.operators.api.*;
import java.time.*;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.transaction.annotation.Transactional;

/** US-DISP-01: reperibilita dichiarata dal solo operatore interno, consultata dal Banco. */
@SpringBootTest(properties = "PICUS_DEMO_PASSWORD=password-sintetica-reperibilita")
@Transactional
@org.springframework.test.context.ActiveProfiles("demo")
class DutyRosterIntegrationTest {
    @Autowired DutyRosterUseCases roster;
    private final LocalDate day = LocalDate.now(ZoneId.of("Europe/Rome")).plusMonths(1).withDayOfMonth(10);

    private DutyPeriod add(int from, int to) { return roster.add(day, LocalTime.of(from, 0), LocalTime.of(to, 0)); }

    @Test @WithUserDetails("operator_internal")
    void internalOperatorAddsChangesListsAndRemovesOwnIntervals() {
        var morning = add(9, 12);
        var afternoon = add(14, 16);
        assertEquals(List.of(morning, afternoon), roster.mine(YearMonth.from(day)));
        var moved = roster.change(morning.id(), morning.version(), day, LocalTime.of(8, 0), LocalTime.of(12, 0));
        assertEquals(LocalTime.of(8, 0), moved.start());
        roster.remove(afternoon.id(), afternoon.version());
        assertEquals(List.of(moved), roster.mine(YearMonth.from(day)));
        assertTrue(roster.mine(YearMonth.from(day).plusMonths(1)).isEmpty());
    }

    @Test @WithUserDetails("operator_internal")
    void rejectsInvertedPastOverlappingAndStaleIntervals() {
        var first = add(9, 12);
        assertThrows(DutyRosterException.class, () -> add(12, 9));
        assertThrows(DutyRosterException.class, () -> add(11, 13));
        assertThrows(DutyRosterException.class, () -> roster.add(LocalDate.now(ZoneId.of("Europe/Rome")).minusDays(1),
                LocalTime.of(9, 0), LocalTime.of(10, 0)));
        assertThrows(DutyRosterException.class, () -> roster.change(first.id(), first.version() + 1, day,
                LocalTime.of(9, 0), LocalTime.of(10, 0)));
        assertThrows(DutyRosterException.class, () -> roster.remove(UUID.randomUUID(), 0));
        assertDoesNotThrow(() -> add(12, 13), "intervalli contigui sono ammessi");
    }

    @Test @WithUserDetails("operator_external")
    void externalOperatorHasNoRoster() {
        assertFalse(roster.currentOperatorHasRoster());
        assertThrows(AccessDeniedException.class, () -> add(9, 12));
        assertThrows(AccessDeniedException.class, () -> roster.mine(YearMonth.from(day)));
        assertThrows(AccessDeniedException.class, () -> roster.forBanco(YearMonth.from(day), Optional.empty()));
    }

    @Test @WithUserDetails("banco")
    void bancoReadsButNeverDeclaresOnBehalfOfOperators() {
        assertTrue(roster.forBanco(YearMonth.from(day), Optional.empty()).isEmpty());
        assertTrue(roster.internalOperators().stream().anyMatch(o -> o.id().equals(DemoOperatorIds.INTERNAL)));
        assertThrows(AccessDeniedException.class, () -> add(9, 12));
    }

    @Test @WithUserDetails("opt_a")
    void optCannotReadRosters() {
        assertThrows(AccessDeniedException.class, () -> roster.forBanco(YearMonth.from(day), Optional.empty()));
        assertThrows(AccessDeniedException.class, () -> roster.mine(YearMonth.from(day)));
    }
}
