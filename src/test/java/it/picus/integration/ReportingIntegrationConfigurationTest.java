package it.picus.integration;

import it.picus.catalog.api.MeasureView;
import it.picus.matching.api.*;
import it.picus.providers.api.DeliveryMode;
import it.picus.reporting.api.ActivityMode;
import it.picus.requests.api.CompletedActivityView;
import it.picus.territory.api.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReportingIntegrationConfigurationTest {
    private final ReportingIntegrationConfiguration config = new ReportingIntegrationConfiguration();

    @Test void catalogKeepsInactiveHistoricalMeasures() {
        var catalog = mock(it.picus.catalog.api.MeasureLookup.class); UUID id = UUID.randomUUID();
        when(catalog.findById(id)).thenReturn(Optional.of(new MeasureView(id, "Orientamento", "Descrizione", false, true, 2)));
        var measure = config.reportingMeasureLookup(catalog).findById(id).orElseThrow();
        assertEquals("Orientamento", measure.description()); assertFalse(measure.active());
    }
    @Test void municipalityRejectsAmbiguousNames() {
        var territory = mock(TerritoryUseCases.class);
        when(territory.listMunicipalities()).thenReturn(List.of(new MunicipalityView("A", "Comune A")));
        var lookup = config.reportingMunicipalityLookup(territory);
        assertEquals(Optional.of("Comune A"), lookup.findCanonicalName(" comune a "));
        when(territory.listMunicipalities()).thenReturn(List.of(new MunicipalityView("A", "Comune A"), new MunicipalityView("B", "Comune A")));
        assertTrue(lookup.findCanonicalName("Comune A").isEmpty());
    }
    @Test void completedActivitiesConvertInclusiveEndAndPreserveAuthorization() {
        var requests = mock(it.picus.requests.api.CompletedActivityLookup.class);
        UUID op = UUID.randomUUID(), appointment = UUID.randomUUID(), request = UUID.randomUUID(), measure = UUID.randomUUID();
        LocalDate day = LocalDate.of(2026, 12, 31);
        when(requests.listForOperator(op, day, day.plusDays(1))).thenReturn(List.of(new CompletedActivityView(
                appointment, request, new ProviderKey(ProviderKind.PROGRAM_OPERATOR, op), measure, "Misura", day,
                LocalTime.of(9, 0), Optional.empty(), Optional.empty(), "Europe/Rome", DeliveryMode.REMOTE,
                Optional.empty(), Optional.empty(), Optional.empty(), Instant.parse("2026-12-31T12:00:00Z"))));
        var lookup = config.reportingCompletedActivityLookup(requests);
        var activity = lookup.listForOperator(op, day, day).getFirst();
        assertEquals(ActivityMode.REMOTE, activity.mode()); assertTrue(activity.endTime().isEmpty());
        when(requests.listForOperator(op, day, day.plusDays(1))).thenThrow(new AccessDeniedException("Denied"));
        assertThrows(AccessDeniedException.class, () -> lookup.listForOperator(op, day, day));
    }
    @Test void quarterlyAdapterUsesExactQuarterBoundaries() {
        var offers = mock(it.picus.providers.api.OptMeasureReportingLookup.class);
        UUID opt = UUID.randomUUID(), measure = UUID.randomUUID();
        var lookup = config.reportingOptMeasureEligibilityLookup(offers);
        lookup.isReportable(opt, measure, 2026, 4);
        verify(offers).wasApprovedDuring(opt, measure, LocalDate.of(2026, 10, 1), LocalDate.of(2027, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> lookup.isReportable(opt, measure, 2026, 5));
    }
}
