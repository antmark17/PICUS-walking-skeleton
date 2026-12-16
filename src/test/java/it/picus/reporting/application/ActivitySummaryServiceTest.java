package it.picus.reporting.application;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import it.picus.catalog.api.CatalogUseCases;
import it.picus.catalog.api.MeasureView;
import it.picus.identity.api.*;
import it.picus.operators.api.*;
import it.picus.matching.api.ProviderKind;
import it.picus.reporting.api.ActivitySummaryUseCases.*;
import it.picus.matching.api.ProviderKey;
import it.picus.requests.api.*;
import it.picus.requests.domain.RequestStatus;
import it.picus.territory.api.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

/** US-REP-01/02/03: aggregati coerenti con gli stati registrati, senza identificativi. */
class ActivitySummaryServiceTest {
    private final CurrentActorProvider actors = mock(CurrentActorProvider.class);
    private final RequestUseCases requests = mock(RequestUseCases.class);
    private final ServingProviderLookup providers = mock(ServingProviderLookup.class);
    private final OperatorDirectory operators = mock(OperatorDirectory.class);
    private final CatalogUseCases catalog = mock(CatalogUseCases.class);
    private final TerritoryLookup territories = mock(TerritoryLookup.class);
    private final UUID school = UUID.randomUUID(), legal = UUID.randomUUID(), retired = UUID.randomUUID();
    private final UUID salerno = UUID.randomUUID(), napoli = UUID.randomUUID(), unknown = UUID.randomUUID();
    private final UUID internal = UUID.randomUUID();
    private ActivitySummaryService service;
    private RequestView done, open, refused;

    private static RequestView request(UUID organization, UUID measure, String name, RequestStatus status, String created) {
        return new RequestView(UUID.randomUUID(), organization, name, status, Instant.parse(created), Optional.of(measure));
    }

    @BeforeEach void prepare() {
        when(actors.currentActor()).thenReturn(new AuthenticatedActor("banco", ActorRole.BANCO, Optional.empty()));
        done = request(salerno, school, "Sostegno scolastico", RequestStatus.COMPLETATA, "2026-10-05T10:00:00Z");
        open = request(napoli, school, "Sostegno scolastico", RequestStatus.IN_ELABORAZIONE, "2026-11-20T10:00:00Z");
        refused = request(unknown, legal, "Tutela legale", RequestStatus.RIFIUTATA, "2026-12-31T23:30:00Z");
        when(requests.listForBanco()).thenReturn(List.of(done, open, refused));
        when(providers.servingProviders()).thenReturn(Map.of(done.id(), new ProviderKey(ProviderKind.PROGRAM_OPERATOR, internal)));
        when(operators.findById(internal)).thenReturn(Optional.of(new OperatorSummary(internal, "A", "B",
                OperatorType.INTERNO_BANCO, null, null, true, Optional.empty(), true)));
        when(catalog.listForBanco()).thenReturn(List.of(new MeasureView(school, "Sostegno scolastico", "d", true, true, 0),
                new MeasureView(legal, "Tutela legale", "d", false, true, 0),
                new MeasureView(retired, "Misura ritirata", "d", false, false, 1)));
        when(territories.findOptMunicipalityCode(salerno)).thenReturn(Optional.of("065116"));
        when(territories.findOptMunicipalityCode(napoli)).thenReturn(Optional.of("063049"));
        when(territories.findOptMunicipalityCode(unknown)).thenReturn(Optional.empty());
        when(territories.findMunicipality("065116")).thenReturn(Optional.of(new MunicipalityView("065116", "Salerno")));
        when(territories.findMunicipality("063049")).thenReturn(Optional.of(new MunicipalityView("063049", "Napoli")));
        service = new ActivitySummaryService(actors, requests, providers, operators, catalog, territories);
    }

    private static Row row(List<Row> rows, String label) {
        return rows.stream().filter(r -> r.label().equals(label)).findFirst().orElseThrow(() -> new AssertionError(label + " " + rows));
    }

    @Test void registeredAndConfirmedServicesStayDistinctInEveryGrouping() {
        var summary = service.summarise(Filter.all());
        assertEquals(3, summary.registered());
        assertEquals(1, summary.completed());
        assertEquals(new Row("Sostegno scolastico", 2, 1), row(summary.byMeasure(), "Sostegno scolastico"));
        assertEquals(new Row("Tutela legale", 1, 0), row(summary.byMeasure(), "Tutela legale"));
        assertEquals(new Row("Salerno", 1, 1), row(summary.byMunicipality(), "Salerno"));
        assertEquals(new Row("Comune non indicato", 1, 0), row(summary.byMunicipality(), "Comune non indicato"));
        assertEquals(new Row("Operatore interno al Banco", 1, 1), row(summary.byProvider(), "Operatore interno al Banco"));
        assertEquals(new Row("Non assegnata", 2, 0), row(summary.byProvider(), "Non assegnata"));
        assertEquals(1, row(summary.byStatus(), "Rifiutata").registered());
        assertEquals(3, summary.byStatus().stream().mapToLong(Row::registered).sum());
        assertTrue(summary.byMeasure().stream().noneMatch(r -> r.label().startsWith("Misura ritirata")),
                "una misura disattivata senza richieste non occupa spazio");
    }

    @Test void filtersApplyToEveryGroupingAndToTheExportUsingTheItalianCalendar() {
        var november = new Filter(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 31), null, null, null, null);
        var summary = service.summarise(november);
        assertEquals(1, summary.registered(), "il 31/12 alle 23:30 UTC e gia il 1 gennaio a Roma");
        var bySalerno = new Filter(null, null, null, null, "065116", null);
        assertEquals(1, service.summarise(bySalerno).registered());
        var csv = service.exportCsv(new Filter(null, null, RequestStatus.COMPLETATA, school, null, ProviderCategory.OPERATORE_INTERNO));
        assertTrue(csv.startsWith("\uFEFF"));
        assertTrue(csv.contains("Filtri;Stato: Completata"));
        assertTrue(csv.contains("Misura;Sostegno scolastico;1;1"));
        assertFalse(csv.contains("Tutela legale;1"));
        for (var id : List.of(done.id(), salerno, internal)) assertFalse(csv.contains(id.toString()), "solo aggregati");
    }

    @Test void onlyTheBancoCanReadOrExport() {
        when(actors.currentActor()).thenReturn(new AuthenticatedActor("opt", ActorRole.OPT, Optional.of(salerno)));
        assertThrows(AccessDeniedException.class, () -> service.summarise(Filter.all()));
        assertThrows(AccessDeniedException.class, () -> service.exportCsv(Filter.all()));
        verifyNoInteractions(requests);
    }

    @Test void csvValuesNeverStartAFormula() {
        var tricky = request(salerno, legal, "x", RequestStatus.DA_VALUTARE, "2026-10-01T10:00:00Z");
        when(requests.listForBanco()).thenReturn(List.of(tricky));
        when(catalog.listForBanco()).thenReturn(List.of(new MeasureView(legal, "=HYPERLINK(\"x\");y", "d", false, true, 0)));
        assertTrue(service.exportCsv(Filter.all()).contains("Misura;\"'=HYPERLINK(\"\"x\"\");y\";1;0"));
    }
}
