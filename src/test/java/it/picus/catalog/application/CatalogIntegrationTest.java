package it.picus.catalog.application;

import it.picus.catalog.api.*;
import it.picus.catalog.domain.MeasureRepository;
import it.picus.identity.api.ActorRole;
import it.picus.identity.api.AuthenticatedActor;
import it.picus.identity.api.CurrentActorProvider;
import it.picus.organizations.domain.DemoOrganizationIds;
import it.picus.requests.api.RequestUseCases;
import it.picus.requests.domain.RequestStatus;
import it.picus.requests.domain.ServiceRequest;
import it.picus.requests.domain.ServiceRequestRepository;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@SpringBootTest
@Transactional
class CatalogIntegrationTest {
    @Autowired CatalogUseCases catalog;
    @Autowired MeasureLookup lookup;
    @Autowired MeasureRepository measures;
    @Autowired RequestUseCases requests;
    @Autowired ServiceRequestRepository requestRepository;
    @Autowired DemoCatalogSeed seed;
    @MockitoBean CurrentActorProvider actors;

    @BeforeEach void asBanco() {
        when(actors.currentActor()).thenReturn(new AuthenticatedActor("banco", ActorRole.BANCO, Optional.empty()));
    }

    @Test void officialCatalogHasTwelveStableMeasuresAndExplicitRemoteCompatibility() {
        assertEquals("Sostegno psicologico", lookup.findById(DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT).orElseThrow().name());
        assertTrue(lookup.findById(DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT).orElseThrow().remoteAllowed());
        assertFalse(lookup.findById(DemoCatalogSeed.SCHOOL_SUPPORT).orElseThrow().remoteAllowed());
        assertEquals(12, catalog.listActiveMeasures().size());
        assertEquals(Set.of(
                "Accoglienza e ascolto",
                "Informazione, consulenza e orientamento",
                "Accompagnamento ai servizi",
                "Sostegno psicologico",
                "Educativa alimentare",
                "Gestione del bilancio familiare",
                "Sostegno scolastico",
                "Sostegno educativo agli adulti",
                "Orientamento alla ricerca di lavoro",
                "Prima assistenza medica",
                "Tutela legale",
                "Altro"), catalog.listActiveMeasures().stream().map(MeasureView::name)
                        .collect(java.util.stream.Collectors.toSet()));
    }

    @Test void newRequestsUseStableIdsAndKeepNameSnapshotAfterRenameAndDeactivation() {
        MeasureView original = catalog.createMeasure(new MeasureCommand("Misura nuova", "Descrizione", false));
        asOpt();
        UUID first = requests.submitRequest("  MISURA NUOVA  ");
        UUID second = requests.submitRequestForMeasure(original.id());
        assertEquals(Optional.of(original.id()), requests.getMine(first).measureId());
        assertEquals(Optional.of(original.id()), requests.getMine(second).measureId());
        asBanco();
        MeasureView renamed = catalog.updateMeasure(original.id(), original.version(),
                new MeasureCommand("Misura rinominata", "Descrizione aggiornata", true));
        MeasureView inactive = catalog.setMeasureActive(renamed.id(), renamed.version(), false);
        assertFalse(lookup.findById(inactive.id()).orElseThrow().active());
        assertTrue(catalog.listActiveMeasures().stream().noneMatch(m -> m.id().equals(original.id())));
        assertTrue(catalog.listForBanco().stream().anyMatch(m -> m.id().equals(original.id())));
        asOpt();
        assertEquals("Misura nuova", requests.getMine(first).misuraRichiesta());
        int before = requestRepository.findAll().size();
        assertThrows(MeasureUnavailableException.class, () -> requests.submitRequest("Misura rinominata"));
        assertThrows(MeasureUnavailableException.class, () -> requests.submitRequestForMeasure(original.id()));
        assertEquals(before, requestRepository.findAll().size());
    }

    @Test void rejectsUnknownAndBlankMeasuresWithoutSaving() {
        asOpt();
        int before = requestRepository.findAll().size();
        assertThrows(MeasureUnavailableException.class, () -> requests.submitRequest("Misura non esistente"));
        assertThrows(MeasureUnavailableException.class, () -> requests.submitRequest(" "));
        assertThrows(MeasureUnavailableException.class, () -> requests.submitRequestForMeasure(UUID.randomUUID()));
        assertThrows(MeasureUnavailableException.class, () -> requests.submitRequestForMeasure(null));
        assertEquals(before, requestRepository.findAll().size());
    }

    @Test void optReadsActiveCatalogButCannotManageIt() {
        MeasureView existing = catalog.listActiveMeasures().getFirst();
        asOpt();
        assertFalse(catalog.listActiveMeasures().isEmpty());
        assertThrows(AccessDeniedException.class, catalog::listForBanco);
        assertThrows(AccessDeniedException.class, () -> catalog.createMeasure(new MeasureCommand("Altro", "Descrizione", false)));
        assertThrows(AccessDeniedException.class, () -> catalog.updateMeasure(existing.id(), existing.version(),
                new MeasureCommand("Altro", "Descrizione", false)));
        assertThrows(AccessDeniedException.class, () -> catalog.setMeasureActive(existing.id(), existing.version(), false));
    }

    @Test void operatorReadsActiveCatalogButCannotManageIt() {
        MeasureView existing = catalog.listActiveMeasures().getFirst();
        when(actors.currentActor()).thenReturn(new AuthenticatedActor("operator", ActorRole.OPERATORE,
                Optional.empty(), Optional.of(UUID.randomUUID())));
        assertFalse(catalog.listActiveMeasures().isEmpty());
        assertThrows(AccessDeniedException.class, catalog::listForBanco);
        assertThrows(AccessDeniedException.class, () -> catalog.createMeasure(new MeasureCommand("Altro", "Descrizione", false)));
        assertThrows(AccessDeniedException.class, () -> catalog.updateMeasure(existing.id(), existing.version(),
                new MeasureCommand("Altro", "Descrizione", false)));
        assertThrows(AccessDeniedException.class, () -> catalog.setMeasureActive(existing.id(), existing.version(), false));
    }

    @Test void rejectsReusedNamesEvenWithDifferentCaseOrAfterDeactivation() {
        MeasureView existing = catalog.createMeasure(new MeasureCommand("Nome univoco", "Descrizione", false));
        catalog.setMeasureActive(existing.id(), existing.version(), false);
        assertThrows(CatalogConflictException.class, () -> catalog.createMeasure(
                new MeasureCommand("  NOME UNIVOCO  ", "Altro", true)));
    }

    @Test void staleCommandCannotOverwriteCatalogChanges() {
        MeasureView existing = catalog.createMeasure(new MeasureCommand("Versionata", "Descrizione", false));
        MeasureView changed = catalog.updateMeasure(existing.id(), existing.version(),
                new MeasureCommand("Versionata", "Nuova descrizione", true));
        assertTrue(changed.version() > existing.version());
        assertThrows(CatalogConflictException.class,
                () -> catalog.setMeasureActive(existing.id(), existing.version(), false));
        assertTrue(lookup.findById(existing.id()).orElseThrow().active());
    }

    @Test void rerunningSeedDoesNotRestoreDisabledMeasuresOrOverwriteEdits() {
        MeasureView demo = lookup.findById(DemoCatalogSeed.SCHOOL_SUPPORT).orElseThrow();
        MeasureView changed = catalog.updateMeasure(demo.id(), demo.version(),
                new MeasureCommand("Nome deciso dal Banco", "Descrizione modificata", true));
        catalog.setMeasureActive(changed.id(), changed.version(), false);
        seed.run(null);
        seed.run(null);
        MeasureView reloaded = lookup.findById(demo.id()).orElseThrow();
        assertEquals("Nome deciso dal Banco", reloaded.name());
        assertFalse(reloaded.active());
        assertEquals(12, measures.findAll().size());
    }

    @Test void legacyRequestsRemainReadableAndProcessableWithoutInferredMeasure() {
        ServiceRequest legacy = requestRepository.save(ServiceRequest.create(DemoOrganizationIds.OPT_A, "Misura A"));
        requests.startProcessing(legacy.getId());
        asOpt();
        var view = requests.getMine(legacy.getId());
        assertEquals("Misura A", view.misuraRichiesta());
        assertTrue(view.measureId().isEmpty());
        assertEquals(RequestStatus.IN_ELABORAZIONE, view.status());
    }

    private void asOpt() {
        when(actors.currentActor()).thenReturn(new AuthenticatedActor("opt_a", ActorRole.OPT,
                Optional.of(DemoOrganizationIds.OPT_A)));
    }
}
