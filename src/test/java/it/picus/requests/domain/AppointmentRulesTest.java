package it.picus.requests.domain;

import it.picus.matching.api.*;
import it.picus.providers.api.*;
import it.picus.requests.api.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AppointmentRulesTest {
    private final LocalDate monday = LocalDate.of(2026, 11, 30);
    private final ZoneId zone = ZoneId.of("Europe/Rome");
    private final UUID opt = UUID.randomUUID();
    private final AppointmentSchedulingPolicy policy = new AppointmentSchedulingPolicy();
    @Test void validatesModeSpecificFieldsAndDoesNotKeepIrrelevantContacts() {
        assertThrows(IllegalArgumentException.class, () -> new AppointmentDetails(monday, LocalTime.of(9, 0), LocalTime.of(10, 0),
                DeliveryMode.IN_PERSON, "TOWN", "Sede", "", "1234567", null));
        assertThrows(IllegalArgumentException.class, () -> new AppointmentDetails(monday, LocalTime.of(9, 0), LocalTime.of(10, 0),
                DeliveryMode.IN_PERSON, "TOWN", "Sede", "Referente", "non-un-telefono", null));
        var remote = new AppointmentDetails(monday, LocalTime.of(9, 0), null, DeliveryMode.REMOTE, "TOWN", "Sede", "Referente", "1234567", "https://video.example.test");
        assertEquals("", remote.contactPhone()); assertEquals("", remote.venue()); assertEquals("", remote.municipalityCode());
    }
    @Test void rejectsUnsafeOrMalformedVideoUrlsAndInvalidTimeIntervals() {
        for (String url : List.of("http://video.example.test", "javascript:alert(1)", "/relative", "https://user:password@video.example.test", "https://video.example.test:99999")) {
            assertThrows(IllegalArgumentException.class, () -> details(monday, 9, 10, url));
        }
        assertThrows(IllegalArgumentException.class, () -> details(monday, 10, 10, "https://video.example.test"));
        assertThrows(IllegalArgumentException.class, () -> details(monday, 10, 9, "https://video.example.test"));
    }
    @Test void rejectsAmbiguousAndNonexistentRomeTimesWithoutMovingThemSilently() {
        assertThrows(IllegalArgumentException.class, () -> fixture(new AppointmentDetails(LocalDate.of(2026, 3, 29), LocalTime.of(2, 30), null,
                DeliveryMode.REMOTE, null, null, null, null, "https://video.example.test")));
        assertThrows(IllegalArgumentException.class, () -> fixture(new AppointmentDetails(LocalDate.of(2026, 10, 25), LocalTime.of(2, 30), null,
                DeliveryMode.REMOTE, null, null, null, null, "https://video.example.test")));
        assertEquals(Instant.parse("2026-11-30T08:00:00Z"), fixture(details(monday, 9, 10, "https://video.example.test")).startAt());
    }
    @Test void overlapIsAWarningAndAdjacentIntervalsDoNotOverlap() {
        var nineToEleven = fixture(details(monday, 9, 11, "https://video.example.test"));
        var tenToTwelve = fixture(details(monday, 10, 12, "https://video.example.test"));
        assertEquals(AppointmentWarning.Code.PROVIDER_OVERLAP, policy.warnings(nineToEleven, List.of(tenToTwelve)).getFirst().code());
        var elevenToTwelve = fixture(details(monday, 11, 12, "https://video.example.test"));
        assertTrue(policy.warnings(nineToEleven, List.of(elevenToTwelve)).isEmpty());
        assertTrue(policy.warnings(nineToEleven, List.of(tenToTwelve.supersede())).isEmpty());
    }
    @Test void unknownEndNeverBecomesAnInventedDurationOrZeroWorkload() {
        var unknown = fixture(details(monday, 9, null, "https://video.example.test"));
        var known = fixture(details(monday, 10, 12, "https://video.example.test"));
        var warnings = policy.warnings(unknown, List.of(known));
        assertTrue(warnings.stream().anyMatch(warning -> warning.code() == AppointmentWarning.Code.END_TIME_UNSPECIFIED));
        assertTrue(warnings.stream().anyMatch(warning -> warning.code() == AppointmentWarning.Code.POSSIBLE_OVERLAP_END_UNKNOWN));
        assertEquals(1, policy.workload(List.of(unknown), Instant.parse("2026-11-30T07:00:00Z")).orElseThrow());
        assertTrue(policy.workload(List.of(unknown), Instant.parse("2026-11-30T09:00:00Z")).isEmpty());
    }
    @Test void workloadCountsFutureAndInProgressButNotEndedOrSuperseded() {
        var nineToEleven = fixture(details(monday, 9, 11, "https://video.example.test"));
        Instant asOf = Instant.parse("2026-11-30T09:00:00Z");
        assertEquals(1, policy.workload(List.of(nineToEleven), asOf).orElseThrow());
        assertEquals(0, policy.workload(List.of(nineToEleven), Instant.parse("2026-11-30T10:00:00Z")).orElseThrow());
        assertEquals(0, policy.workload(List.of(nineToEleven.supersede()), asOf).orElseThrow());
        assertEquals(0, policy.workload(List.of(), asOf).orElseThrow());
    }
    @Test void startOnlyAvailabilityHonorsExclusiveEndAndExceptions() {
        var availability = new DeclaredAvailability(List.of(new WeeklyAvailability(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(12, 0))),
                List.of(new UnavailabilityPeriod(monday.atTime(10, 0), monday.atTime(11, 0))));
        assertTrue(availability.coversStart(monday.atTime(9, 0)));
        assertFalse(availability.coversStart(monday.atTime(10, 0)));
        assertTrue(availability.coversStart(monday.atTime(11, 0)));
        assertFalse(availability.coversStart(monday.atTime(12, 0)));
    }
    private AppointmentDetails details(LocalDate date, int start, Integer end, String url) {
        return new AppointmentDetails(date, LocalTime.of(start, 0), end == null ? null : LocalTime.of(end, 0), DeliveryMode.REMOTE, null, null, null, null, url);
    }
    private Appointment fixture(AppointmentDetails details) {
        UUID measure = UUID.randomUUID(); var request = ServiceRequest.createForMeasure(UUID.randomUUID(), measure, "Misura test");
        var assignment = ProviderProposal.pending(request.getId(), 1, UUID.randomUUID(), 0, new ProviderKey(ProviderKind.OPT, opt),
                new ProposalRecipient(ProposalRecipient.Type.OPT_ORGANIZATION, opt), 1, ProposalSelectionReason.FOLLOW_RECOMMENDATION,
                Set.of(), false, Instant.EPOCH).accept(Instant.EPOCH);
        return Appointment.create(request, assignment, details, null, 0, zone, null, Instant.EPOCH);
    }
}
