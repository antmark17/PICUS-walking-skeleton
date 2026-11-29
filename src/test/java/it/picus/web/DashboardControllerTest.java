package it.picus.web;

import it.picus.identity.api.*;
import it.picus.operators.api.*;
import it.picus.organizations.api.OrganizationLookup;
import it.picus.reporting.api.*;
import it.picus.requests.api.*;
import it.picus.requests.domain.RequestStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.ui.ExtendedModelMap;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DashboardControllerTest {
    private final CurrentActorProvider actors = mock(CurrentActorProvider.class);
    private final RequestUseCases requests = mock(RequestUseCases.class);
    private final ProposalUseCases proposals = mock(ProposalUseCases.class);
    private final AppointmentUseCases appointments = mock(AppointmentUseCases.class);
    private final QuarterlyReportUseCases reports = mock(QuarterlyReportUseCases.class);
    private final OperatorDirectory operators = mock(OperatorDirectory.class);
    private final OrganizationLookup organizations = mock(OrganizationLookup.class);
    private DashboardController controller;
    @BeforeEach void setup() {
        controller = new DashboardController(actors, requests, proposals, appointments, reports, operators, organizations);
    }
    @Test void bancoUsesActualRequestsAndInbox() {
        when(actors.currentActor()).thenReturn(new AuthenticatedActor("banco", ActorRole.BANCO, Optional.empty()));
        when(requests.listForBanco()).thenReturn(List.of(new RequestView(UUID.randomUUID(), UUID.randomUUID(), "Misura", RequestStatus.DA_VALUTARE, Instant.now())));
        when(appointments.listForBanco()).thenReturn(List.of());
        when(reports.listReceived(any(ReportFilter.class))).thenReturn(List.of());
        var model = new ExtendedModelMap();
        assertEquals("dashboard", controller.banco(model));
        assertTrue(((List<?>) model.get("metrics")).contains(new DashboardController.Metric("Da valutare", "1")));
        verify(requests, never()).listMine();
    }
    @Test void optDoesNotQueryBancoOrPersonalReports() {
        UUID id = UUID.randomUUID();
        when(actors.currentActor()).thenReturn(new AuthenticatedActor("opt", ActorRole.OPT, Optional.of(id)));
        when(organizations.lookup(id)).thenReturn(Optional.empty());
        when(requests.listMine()).thenReturn(List.of());
        when(appointments.listPublishedMine()).thenReturn(List.of());
        when(appointments.listAssigned()).thenReturn(List.of());
        when(proposals.countPendingIncoming()).thenReturn(2L);
        var model = new ExtendedModelMap();
        assertEquals("dashboard", controller.opt(model));
        assertTrue(((List<?>) model.get("metrics")).contains(new DashboardController.Metric("Proposte ricevute in attesa", "2")));
        verify(requests, never()).listForBanco(); verifyNoInteractions(reports);
    }
    @Test void operatorDoesNotPretendUnavailableDependenciesAreEmpty() {
        UUID id = UUID.randomUUID();
        when(actors.currentActor()).thenReturn(new AuthenticatedActor("operator", ActorRole.OPERATORE, Optional.empty(), Optional.of(id)));
        when(operators.findById(id)).thenReturn(Optional.of(new OperatorSummary(id, "Nome", "Cognome", OperatorType.INTERNO_BANCO, null, null, true, Optional.empty(), true)));
        when(reports.listMine()).thenReturn(List.of());
        when(proposals.listIncoming()).thenThrow(new ProposalIntegrationException("Non disponibile"));
        when(appointments.listAssigned()).thenThrow(new AppointmentIntegrationException("Non disponibile"));
        var model = new ExtendedModelMap();
        assertEquals("operator/dashboard", controller.operator(model));
        assertTrue(((List<?>) model.get("metrics")).contains(new DashboardController.Metric("Proposte in attesa", "Non disponibile")));
        assertEquals(false, model.get("operatorProposalsAvailable"));
        verifyNoInteractions(requests);
    }
    @Test void operatorUsesRealPersonalListsWhenAvailable() {
        UUID id = UUID.randomUUID();
        when(actors.currentActor()).thenReturn(new AuthenticatedActor("operator", ActorRole.OPERATORE, Optional.empty(), Optional.of(id)));
        when(operators.findById(id)).thenReturn(Optional.of(new OperatorSummary(id, "Nome", "Cognome", OperatorType.INTERNO_BANCO, null, null, true, Optional.empty(), true)));
        when(reports.listMine()).thenReturn(List.of());
        when(proposals.listIncoming()).thenReturn(List.of());
        when(appointments.listAssigned()).thenReturn(List.of());
        var model = new ExtendedModelMap();
        assertEquals("operator/dashboard", controller.operator(model));
        assertTrue(((List<?>) model.get("metrics")).contains(new DashboardController.Metric("Proposte in attesa", "0")));
        assertEquals(true, model.get("operatorProposalsAvailable"));
        verifyNoInteractions(requests);
    }
    @Test void roleMismatchIsRejectedBeforeQueries() {
        when(actors.currentActor()).thenReturn(new AuthenticatedActor("banco", ActorRole.BANCO, Optional.empty()));
        assertThrows(AccessDeniedException.class, () -> controller.opt(new ExtendedModelMap()));
        verifyNoInteractions(requests, reports, proposals, appointments);
    }
}
