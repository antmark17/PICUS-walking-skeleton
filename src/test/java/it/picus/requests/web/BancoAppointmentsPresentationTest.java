package it.picus.requests.web;

import it.picus.requests.api.*;
import it.picus.requests.domain.RequestStatus;
import it.picus.matching.api.MatchingUseCases;
import it.picus.territory.api.TerritoryUseCases;
import it.picus.organizations.api.OrganizationLookup;
import it.picus.operators.api.OperatorDirectory;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class BancoAppointmentsPresentationTest {
    @Test void onlyActiveAcceptedAssignmentsWithoutAnActiveAppointmentAreReady() {
        var requests = mock(RequestUseCases.class);
        var lifecycle = mock(RequestLifecycleUseCases.class);
        var proposals = mock(ProposalUseCases.class);
        var appointments = mock(AppointmentUseCases.class);
        var controller = new BancoWorkflowController(null, null, mock(RequestReadUseCases.class), lifecycle,
                mock(MatchingUseCases.class), proposals, appointments, mock(TerritoryUseCases.class),
                mock(OrganizationLookup.class), mock(OperatorDirectory.class), requests, java.time.Clock.systemUTC());
        UUID org = UUID.randomUUID();
        var ready = new RequestView(UUID.randomUUID(), org, "Misura", RequestStatus.IN_ELABORAZIONE, Instant.now());
        var pending = new RequestView(UUID.randomUUID(), org, "Misura", RequestStatus.IN_ELABORAZIONE, Instant.now());
        var scheduled = new RequestView(UUID.randomUUID(), org, "Misura", RequestStatus.IN_ELABORAZIONE, Instant.now());
        var newRequest = new RequestView(UUID.randomUUID(), org, "Misura", RequestStatus.DA_VALUTARE, Instant.now());
        var noAssignment = new RequestView(UUID.randomUUID(), org, "Misura", RequestStatus.IN_ELABORAZIONE, Instant.now());
        when(requests.listForBanco()).thenReturn(List.of(ready, pending, scheduled, newRequest, noAssignment));
        when(appointments.listForBanco()).thenReturn(List.of());
        var accepted = new LifecycleEntityVersion(UUID.randomUUID(), 1);
        var awaiting = new LifecycleEntityVersion(UUID.randomUUID(), 0);
        var assigned = new LifecycleEntityVersion(UUID.randomUUID(), 1);
        var activeAppointment = new LifecycleEntityVersion(UUID.randomUUID(), 0);
        when(lifecycle.getForBanco(ready.id())).thenReturn(state(ready, accepted, null));
        when(lifecycle.getForBanco(pending.id())).thenReturn(state(pending, awaiting, null));
        when(lifecycle.getForBanco(scheduled.id())).thenReturn(state(scheduled, assigned, activeAppointment));
        when(lifecycle.getForBanco(noAssignment.id())).thenReturn(state(noAssignment, null, null));
        var acceptedProposal = mock(ProposalView.class);
        when(acceptedProposal.status()).thenReturn(ProposalStatus.ACCEPTED);
        when(acceptedProposal.requestId()).thenReturn(ready.id());
        when(proposals.getProposal(accepted.id())).thenReturn(acceptedProposal);
        var pendingProposal = mock(ProposalView.class);
        when(pendingProposal.status()).thenReturn(ProposalStatus.PENDING);
        when(proposals.getProposal(awaiting.id())).thenReturn(pendingProposal);
        var model = new ExtendedModelMap();
        assertEquals("banco/appointments", controller.appointments(model, () -> "banco"));
        assertEquals(List.of(ready), model.get("readyToSchedule"));
        verify(lifecycle, never()).getForBanco(newRequest.id());
        verify(proposals, never()).getProposal(assigned.id());
    }

    private static RequestLifecycleView state(RequestView r, LifecycleEntityVersion proposal, LifecycleEntityVersion appointment) {
        return new RequestLifecycleView(r, new LifecycleExpectation(r.id(), r.status(),
                Optional.ofNullable(proposal), Optional.ofNullable(appointment)), List.of());
    }
}
