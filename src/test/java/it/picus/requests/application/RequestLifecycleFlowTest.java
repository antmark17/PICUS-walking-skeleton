package it.picus.requests.application;

import it.picus.matching.api.*;
import it.picus.matching.application.MatchingService;
import it.picus.organizations.api.OrganizationLookup;
import it.picus.territory.api.TerritoryUseCases;
import it.picus.territory.application.DemoTerritorySeed;
import it.picus.requests.api.*;
import it.picus.requests.domain.RequestStatus;
import it.picus.providers.api.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.doReturn;

@SpringBootTest
@Transactional
class RequestLifecycleFlowTest extends AbstractLifecycleScenario {
    @Autowired AcceptedAssignmentLookup assignments;
    @Autowired AppointmentWorkloadLookup workload;
    @MockitoSpyBean OrganizationLookup organizations;
    @Autowired TerritoryUseCases territories;
    private UUID registerThirdOpt() {
        UUID id = UUID.randomUUID();
        doReturn(true).when(organizations).existsById(id);
        banco(); territories.assignOptMunicipality(id, null, DemoTerritorySeed.CENTRE);
        return id;
    }

    @MockitoSpyBean MatchingService matching;

    @Test void bancoVerificationAtomicallyPerformsAppointmentCompletesRequestAndClosesAssignment() {
        var published = published(); var before = expected(); afterAppointment();
        var completed = lifecycle.confirmPerformed(published.id(), published.version(), true);
        assertEquals(RequestStatus.COMPLETATA, completed.status());
        var appointment = appointments.getForBanco(published.id()).appointment();
        assertEquals(AppointmentStatus.PERFORMED, appointment.status());
        assertEquals(time.get(), appointment.closure().orElseThrow().recordedAt());
        assertEquals(LifecycleReason.PERFORMANCE_VERIFIED, appointment.closure().orElseThrow().reason());
        assertEquals(ProposalStatus.CLOSED, proposals.getProposal(first.assignment().id()).status());
        assertTrue(assignments.findAccepted(first.requestId()).isEmpty());
        assertTrue(lifecycle.getForBanco(first.requestId()).expectation().appointment().isEmpty());
        var events = proposals.getForRequest(first.requestId()).events();
        var finalEvents = events.stream().filter(e -> Set.of(RequestEventType.APPOINTMENT_PERFORMED, RequestEventType.ASSIGNMENT_CLOSED, RequestEventType.REQUEST_COMPLETED).contains(e.type())).toList();
        assertEquals(3, finalEvents.size());
        assertTrue(finalEvents.stream().allMatch(e -> e.occurredAt().equals(time.get())));
        assertEquals(0L, workload.activeAssignedAppointments(Set.of(published.provider()), time.get()).get(published.provider()));
        assertThrows(LifecycleConflictException.class, () -> lifecycle.confirmPerformed(published.id(), published.version(), true));
        assertThrows(LifecycleConflictException.class, () -> lifecycle.cancelRequest(first.requestId(), before, LifecycleReason.OPT_WITHDRAWAL));
        assertThrows(ProposalConflictException.class, () -> proposals.restartSearch(first.requestId(), 1, ProposalReason.AVAILABILITY_RECHECK));
        assertThrows(AppointmentConflictException.class, () -> appointments.updateDetails(appointment.id(), appointment.version(), remote(14, 15)));
        optA(); assertEquals(RequestStatus.COMPLETATA, requests.getMine(first.requestId()).status());
        assertEquals(AppointmentStatus.PERFORMED, appointments.getPublished(published.id()).status());
    }
    @Test void requiresOperationalVerificationAndElapsedTimeIncludingKnownEnd() {
        var published = published();
        assertThrows(IllegalArgumentException.class, () -> lifecycle.confirmPerformed(published.id(), published.version(), false));
        assertThrows(LifecycleConflictException.class, () -> lifecycle.confirmPerformed(published.id(), published.version(), true));
        atTime(10, 30);
        assertThrows(LifecycleConflictException.class, () -> lifecycle.confirmPerformed(published.id(), published.version(), true));
        atTime(11, 0);
        assertThrows(LifecycleConflictException.class, () -> lifecycle.confirmPerformed(published.id(), published.version(), true));
        assertEquals(AppointmentStatus.PUBLISHED, appointments.getForBanco(published.id()).appointment().status());
        assertEquals(RequestStatus.IN_ELABORAZIONE, requests.getForBanco(first.requestId()).status());
    }
    @Test void unpublishedAppointmentCannotBeMarkedPerformedEvenAfterItsTime() {
        var pending = create(first, remote(10, 11)).appointment(); afterAppointment();
        assertThrows(LifecycleConflictException.class, () -> lifecycle.confirmPerformed(pending.id(), pending.version(), true));
        optB(); var confirmed = appointments.confirm(pending.id(), pending.version()); banco();
        assertThrows(LifecycleConflictException.class, () -> lifecycle.confirmPerformed(confirmed.id(), confirmed.version(), true));
    }
    @Test void openSignalOnSupersededVersionStillBlocksCompletionUntilBancoDecides() {
        var old = published(); optB();
        var change = appointments.signalChange(old.id(), old.version(), AppointmentChangeType.PROVIDER_UNAVAILABLE, AppointmentChangeReason.PROVIDER_UNAVAILABLE);
        banco(); var revised = appointments.updateDetails(old.id(), old.version(), remote(14, 15)).appointment();
        optB(); var confirmed = appointments.confirm(revised.id(), revised.version());
        banco(); var published = appointments.publish(confirmed.id(), confirmed.version()).appointment(); atTime(16, 0);
        assertThrows(LifecycleConflictException.class, () -> lifecycle.confirmPerformed(published.id(), published.version(), true));
        appointments.dismissChange(change.id(), change.version(), ChangeDecisionReason.NO_CHANGE_NEEDED);
        assertEquals(RequestStatus.COMPLETATA, lifecycle.confirmPerformed(published.id(), published.version(), true).status());
    }
    @Test void cancellingOnlyAppointmentKeepsAssignmentAndRequestOpenAndAllowsNewScheduling() {
        var published = published();
        var cancelled = lifecycle.cancelAppointment(published.id(), published.version(), LifecycleReason.SCHEDULE_REPLAN);
        assertEquals(AppointmentStatus.CANCELLED, cancelled.status());
        assertEquals(ProposalStatus.ACCEPTED, proposals.getProposal(first.assignment().id()).status());
        assertEquals(RequestStatus.IN_ELABORAZIONE, requests.getForBanco(first.requestId()).status());
        var next = create(first, remote(14, 15)).appointment();
        assertEquals(AppointmentStatus.PENDING_CONFIRMATION, next.status());
        assertNotEquals(cancelled.id(), next.id());
        optA(); assertEquals(AppointmentStatus.CANCELLED, appointments.getPublished(cancelled.id()).status());
        assertThrows(AppointmentNotFoundException.class, () -> appointments.getPublished(next.id()));
    }
    @Test void replacementClosesAssignmentResolvesSignalsAndKeepsProviderExcludedInSameCycle() {
        var published = published(); optB();
        var change = appointments.signalChange(published.id(), published.version(), AppointmentChangeType.PROVIDER_UNAVAILABLE, AppointmentChangeReason.PROVIDER_UNAVAILABLE);
        banco(); var oldCycle = proposals.getForRequest(first.requestId()).currentCycle();
        assertEquals(RequestStatus.IN_ELABORAZIONE, lifecycle.replaceProvider(first.requestId(), expected(), LifecycleReason.PROVIDER_UNAVAILABLE).status());
        assertEquals(AppointmentStatus.CANCELLED, appointments.getForBanco(published.id()).appointment().status());
        assertEquals(ProposalStatus.CLOSED, proposals.getProposal(first.assignment().id()).status());
        assertEquals(AppointmentChangeStatus.RESOLVED, appointments.listChangesForBanco(published.id()).getFirst().status());
        assertEquals(ChangeDecisionReason.ASSIGNMENT_REVOKED, appointments.listChangesForBanco(published.id()).getFirst().decisionReason().orElseThrow());
        assertTrue(lifecycle.getForBanco(first.requestId()).openChanges().isEmpty());
        assertEquals(oldCycle, proposals.getForRequest(first.requestId()).currentCycle());
        assertTrue(matching.findCandidates(first.requestId()).candidates().isEmpty());
        assertThrows(ProposalConflictException.class, () -> proposals.propose(first.requestId(), new ProposeCommand(first.offer().id(), first.offer().version(), oldCycle, ProposalSelectionReason.FOLLOW_RECOMMENDATION, true)));
        proposals.restartSearch(first.requestId(), oldCycle, ProposalReason.AVAILABILITY_RECHECK);
        assertFalse(matching.findCandidates(first.requestId()).candidates().isEmpty());
    }
    @Test void providerCanBeReplacedBeforeAppointmentExists() {
        lifecycle.replaceProvider(first.requestId(), expected(), LifecycleReason.BANCO_REASSESSMENT);
        assertEquals(ProposalStatus.CLOSED, proposals.getProposal(first.assignment().id()).status());
        assertEquals(RequestStatus.IN_ELABORAZIONE, requests.getForBanco(first.requestId()).status());
    }
    @Test void anotherRealOptCanAcceptAndReceiveAppointmentAfterRevocation() {
        var old = published(); UUID otherOpt = registerThirdOpt(); TestProviderAccounts.forOpts(optAccounts, otherOpt); opt(otherOpt);
        var pending = offers.submitOffer(new ProviderOfferCommand(first.measureId(), Set.of(DeliveryMode.REMOTE), null,
                List.of(new WeeklyAvailability(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(17, 0))), List.of()));
        banco(); var otherOffer = offers.approve(pending.id(), pending.version());
        lifecycle.replaceProvider(first.requestId(), expected(), LifecycleReason.PROVIDER_UNAVAILABLE);
        var candidate = matching.findCandidates(first.requestId()).candidates().getFirst();
        assertEquals(otherOffer.id(), candidate.offerId());
        var proposal = proposals.propose(first.requestId(), new ProposeCommand(otherOffer.id(), otherOffer.version(), 1, ProposalSelectionReason.FOLLOW_RECOMMENDATION, true));
        opt(otherOpt); var accepted = proposals.accept(proposal.id(), proposal.version()); banco();
        var next = appointments.create(first.requestId(), new CreateAppointmentCommand(accepted.id(), remote(14, 15))).appointment();
        assertEquals(accepted.provider(), next.provider());
        assertNotEquals(old.provider(), next.provider());
        assertEquals(AppointmentStatus.CANCELLED, appointments.getForBanco(old.id()).appointment().status());
        assertEquals(2, proposals.getForRequest(first.requestId()).proposals().size());
    }
    @Test void optionalEndDoesNotRequireAnInventedDurationForOperationalVerification() {
        var pending = create(first, remote(10, null)).appointment();
        optB(); var confirmed = appointments.confirm(pending.id(), pending.version());
        banco(); var published = appointments.publish(confirmed.id(), confirmed.version()).appointment();
        atTime(10, 0); assertThrows(LifecycleConflictException.class, () -> lifecycle.confirmPerformed(published.id(), published.version(), true));
        atTime(10, 1); assertEquals(RequestStatus.COMPLETATA, lifecycle.confirmPerformed(published.id(), published.version(), true).status());
    }
    @Test void definitiveCancellationClosesEverythingAndResolvesSignalsWithoutRecordingPerformance() {
        var published = published(); optA();
        appointments.signalChange(published.id(), published.version(), AppointmentChangeType.CANCEL, AppointmentChangeReason.OPT_WITHDRAWAL);
        banco();
        assertEquals(RequestStatus.ANNULLATA, lifecycle.cancelRequest(first.requestId(), expected(), LifecycleReason.OPT_WITHDRAWAL).status());
        assertEquals(AppointmentStatus.CANCELLED, appointments.getForBanco(published.id()).appointment().status());
        assertEquals(ProposalStatus.CLOSED, proposals.getProposal(first.assignment().id()).status());
        assertTrue(lifecycle.getForBanco(first.requestId()).openChanges().isEmpty());
        assertTrue(proposals.getForRequest(first.requestId()).events().stream().noneMatch(e -> e.type() == RequestEventType.APPOINTMENT_PERFORMED));
        assertThrows(ProposalConflictException.class, () -> proposals.propose(first.requestId(), new ProposeCommand(first.offer().id(), first.offer().version(), 1, ProposalSelectionReason.FOLLOW_RECOMMENDATION, true)));
    }
    @Test void cancellationAlsoWorksBeforeProcessingAndWithPendingProposal() {
        optA(); UUID waiting = requests.submitRequestForMeasure(first.measureId()); banco();
        var version = lifecycle.getForBanco(waiting).expectation();
        assertEquals(RequestStatus.ANNULLATA, lifecycle.cancelRequest(waiting, version, LifecycleReason.MEASURE_NO_LONGER_NEEDED).status());
        optA(); UUID other = requests.submitRequestForMeasure(first.measureId()); banco(); requests.startProcessing(other);
        var pending = proposals.propose(other, new ProposeCommand(first.offer().id(), first.offer().version(), 0, ProposalSelectionReason.FOLLOW_RECOMMENDATION, true));
        lifecycle.cancelRequest(other, lifecycle.getForBanco(other).expectation(), LifecycleReason.OPT_WITHDRAWAL);
        assertEquals(ProposalStatus.WITHDRAWN, proposals.getProposal(pending.id()).status());
        optB(); assertTrue(proposals.listIncoming().stream().noneMatch(p -> p.id().equals(pending.id()) && p.status() == ProposalStatus.PENDING));
    }
    @Test void staleBancoDecisionCannotCancelNewOrChangedAppointment() {
        var stale = expected(); var pending = create(first, remote(10, 11)).appointment();
        assertThrows(LifecycleConflictException.class, () -> lifecycle.cancelRequest(first.requestId(), stale, LifecycleReason.OPT_WITHDRAWAL));
        var beforeConfirmation = expected(); optB(); appointments.confirm(pending.id(), pending.version()); banco();
        assertThrows(LifecycleConflictException.class, () -> lifecycle.replaceProvider(first.requestId(), beforeConfirmation, LifecycleReason.BANCO_REASSESSMENT));
        assertEquals(RequestStatus.IN_ELABORAZIONE, requests.getForBanco(first.requestId()).status());
    }
    @Test void completeIntegratedSearchAllowsRefusalWhenAllAlternativesAreExhausted() {
        lifecycle.replaceProvider(first.requestId(), expected(), LifecycleReason.PROVIDER_UNAVAILABLE);
        var actual = matching.findCandidates(first.requestId());
        assertTrue(actual.complete());
        assertTrue(actual.candidates().isEmpty());
        assertTrue(actual.remoteFallback().isEmpty());
        assertEquals(RequestStatus.RIFIUTATA, lifecycle.rejectRequest(first.requestId(), expected(),
                LifecycleReason.NO_SUITABLE_PROVIDER, true).status());
    }
    @Test void partialSearchCannotJustifyRefusalEvenWhenItsOptListIsEmpty() {
        lifecycle.replaceProvider(first.requestId(), expected(), LifecycleReason.PROVIDER_UNAVAILABLE);
        var actual = matching.findCandidates(first.requestId());
        assertTrue(actual.candidates().isEmpty());
        assertTrue(actual.remoteFallback().isEmpty());
        MatchingService target = AopTestUtils.getUltimateTargetObject(matching);
        doReturn(new MatchingResult(actual.requestId(), actual.measureId(), actual.searchedAt(),
                actual.candidates(), actual.remoteFallback(), Set.of(MatchingDependency.PROGRAM_OPERATOR_OFFERS),
                actual.loadOrderingComplete())).when(target).findCandidates(first.requestId());
        assertFalse(matching.findCandidates(first.requestId()).complete());
        assertThrows(LifecycleIntegrationException.class, () -> lifecycle.rejectRequest(first.requestId(), expected(), LifecycleReason.NO_SUITABLE_PROVIDER, true));
        assertEquals(RequestStatus.IN_ELABORAZIONE, requests.getForBanco(first.requestId()).status());
    }
    @Test void bothOptsAreDeniedEveryBancoOutcomeOperation() {
        var published = published(); var expected = expected();
        for (var org : List.of(first.assignment().provider().id(), requests.getForBanco(first.requestId()).organizationId())) {
            opt(org);
            assertThrows(AccessDeniedException.class, () -> lifecycle.getForBanco(first.requestId()));
            assertThrows(AccessDeniedException.class, () -> lifecycle.confirmPerformed(published.id(), published.version(), true));
            assertThrows(AccessDeniedException.class, () -> lifecycle.cancelAppointment(published.id(), published.version(), LifecycleReason.NO_SHOW));
            assertThrows(AccessDeniedException.class, () -> lifecycle.replaceProvider(first.requestId(), expected, LifecycleReason.PROVIDER_UNAVAILABLE));
            assertThrows(AccessDeniedException.class, () -> lifecycle.cancelRequest(first.requestId(), expected, LifecycleReason.OPT_WITHDRAWAL));
            assertThrows(AccessDeniedException.class, () -> lifecycle.rejectRequest(first.requestId(), expected, LifecycleReason.NO_SUITABLE_PROVIDER, true));
            banco();
        }
    }
}
