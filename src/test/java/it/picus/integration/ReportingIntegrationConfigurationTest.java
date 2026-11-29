package it.picus.integration;

import it.picus.catalog.api.MeasureView;
import it.picus.matching.api.ProviderKey;
import it.picus.matching.api.ProviderKind;
import it.picus.providers.api.DeliveryMode;
import it.picus.reporting.api.ActivityMode;
import it.picus.requests.api.CompletedActivityView;
import it.picus.territory.api.MunicipalityView;
import it.picus.territory.api.TerritoryUseCases;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReportingIntegrationConfigurationTest {
    private final ReportingIntegrationConfiguration config = new ReportingIntegrationConfiguration();

    @Test void catalogKeepsInactiveHistoricalIdsAndUsesTheMeasureName() {
        var catalog = mock(it.picus.catalog.api.MeasureLookup.class);
        UUID id = UUID.randomUUID();
        when(catalog.findById(id)).thenReturn(Optional.of(new MeasureView(id, "Orientamento", "Descrizione estesa", false, true, 2)));
        var lookup = config.reportingMeasureLookup(catalog);
        var measure = lookup.findById(id).orElseThrow();
        assertEquals(id, measure.id());
        assertEquals("Orientamento", measure.description());
        assertFalse(measure.active());
        UUID unknown = UUID.randomUUID();
        when(catalog.findById(unknown)).thenReturn(Optional.empty());
        assertTrue(lookup.findById(unknown).isEmpty());
    }

    @Test void municipalityUsesCanonicalNameAndRejectsAmbiguousNames() {
        var territory = mock(TerritoryUseCases.class);
        when(territory.listMunicipalities()).thenReturn(List.of(new MunicipalityView("A", "Comune A"), new MunicipalityView("B", "Comune B")));
        var lookup = config.reportingMunicipalityLookup(territory);
        assertEquals(Optional.of("Comune A"), lookup.findCanonicalName(" comune a "));
        assertTrue(lookup.findCanonicalName("Altro").isEmpty());
        when(territory.listMunicipalities()).thenReturn(List.of(new MunicipalityView("A", "Comune A"), new MunicipalityView("C", "Comune A")));
        assertTrue(lookup.findCanonicalName("Comune A").isEmpty());
    }

    @Test void completedActivityConvertsInclusiveEndAndKeepsMissingEndTime() {
        var requests = mock(it.picus.requests.api.CompletedActivityLookup.class);
        UUID op = UUID.randomUUID(), appointment = UUID.randomUUID(), request = UUID.randomUUID(), measure = UUID.randomUUID(), opt = UUID.randomUUID();
        var day = LocalDate.of(2026, 12, 31);
        var start = LocalTime.of(9, 0);
        var data = new CompletedActivityView(appointment, request, new ProviderKey(ProviderKind.PROGRAM_OPERATOR, op), measure,
                "Misura", day, start, Optional.empty(), Optional.empty(), "Europe/Rome", DeliveryMode.IN_PERSON,
                Optional.of("A"), Optional.of("Comune A"), Optional.of(opt), Instant.parse("2026-12-31T12:00:00Z"));
        when(requests.listForOperator(op, day, day.plusDays(1))).thenReturn(List.of(data));
        var lookup = config.reportingCompletedActivityLookup(requests);
        var item = lookup.listForOperator(op, day, day).getFirst();
        assertEquals(appointment, item.appointmentId());
        assertEquals(request, item.requestId());
        assertEquals(measure, item.measureId());
        assertEquals(day, item.date());
        assertEquals(start, item.startTime());
        assertEquals(ActivityMode.IN_PERSON, item.mode());
        assertEquals(Optional.of("Comune A"), item.municipality());
        assertEquals(Optional.of(opt), item.requestingOptId());
        assertTrue(item.endTime().isEmpty());
        assertTrue(item.isImportableInDraft());
        assertFalse(item.hasRequiredDetails());
        verify(requests).listForOperator(op, day, day.plusDays(1));
        assertThrows(IllegalArgumentException.class, () -> lookup.listForOperator(op, day, day.minusDays(1)));
    }

    @Test void downstreamAuthorizationIsNotBypassed() {
        var requests = mock(it.picus.requests.api.CompletedActivityLookup.class);
        UUID op = UUID.randomUUID();
        var day = LocalDate.of(2026, 11, 28);
        when(requests.listForOperator(op, day, day.plusDays(1))).thenThrow(new AccessDeniedException("Denied"));
        var lookup = config.reportingCompletedActivityLookup(requests);
        assertThrows(AccessDeniedException.class, () -> lookup.listForOperator(op, day, day));
    }
}
