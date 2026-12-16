package it.picus.requests.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import it.picus.organizations.domain.DemoOrganizationIds;
import it.picus.organizations.api.OrganizationLookup;
import it.picus.territory.api.TerritoryUseCases;
import it.picus.territory.application.DemoTerritorySeed;
import it.picus.providers.api.*;
import it.picus.matching.api.*;
import it.picus.requests.domain.ProposalRepository;
import it.picus.requests.domain.ProviderProposal;
import it.picus.requests.domain.SearchCycle;
import it.picus.requests.domain.RequestEvent;
import it.picus.requests.domain.RequestEventRepository;
import it.picus.catalog.api.MeasureCommand;
import it.picus.requests.api.*;
import java.time.*;
import java.util.*;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.doReturn;

@SpringBootTest
@Transactional
class RequestReadIntegrationTest extends AbstractLifecycleScenario {
    @Autowired RequestReadUseCases reads;
    @Autowired ObjectMapper json;
    @MockitoSpyBean OrganizationLookup organizations;
    @Autowired TerritoryUseCases territories;
    private UUID registerThirdOpt() {
        UUID id = UUID.randomUUID();
        doReturn(true).when(organizations).existsById(id);
        banco(); territories.assignOptMunicipality(id, null, DemoTerritorySeed.CENTRE);
        return id;
    }


    @Test void bancoSeesFullAuditAndSelectionWhileRequesterSeesNoDraftOrPrivateAttempt() throws Exception {
        var pending = create(first, inPerson(10, 11)).appointment();
        var all = reads.getForBanco(first.requestId());
        assertEquals(1, all.proposals().size()); assertEquals(pending.id(), all.appointments().getFirst().id());
        assertTrue(all.timeline().stream().anyMatch(e -> e.type() == RequestEventType.PROPOSAL_CREATED && e.reasonCode().isPresent()));
        assertTrue(all.timeline().stream().allMatch(e -> !e.actorUsername().isBlank()));
        optA(); var mine = reads.getMine(first.requestId());
        assertTrue(mine.appointments().isEmpty()); assertTrue(mine.myChanges().isEmpty());
        assertEquals(List.of(RequestEventType.REQUEST_SUBMITTED, RequestEventType.PROCESSING_STARTED), mine.timeline().stream().map(TimelineEventView::type).toList());
        String serialized = json.writeValueAsString(mine);
        assertFalse(serialized.contains("Sede dimostrativa")); assertFalse(serialized.contains("Referente professionale demo"));
        assertFalse(serialized.contains(first.assignment().id().toString()));
        assertFalse(serialized.contains("actorUsername")); assertFalse(serialized.contains("offerId"));
        optB(); var assigned = reads.getAssigned(first.requestId());
        assertEquals(pending.id(), assigned.appointments().getFirst().id());
        assertTrue(assigned.timeline().stream().anyMatch(e -> e.type() == RequestEventType.APPOINTMENT_CREATED));
        assertTrue(assigned.timeline().stream().filter(e -> e.type() == RequestEventType.PROPOSAL_CREATED).allMatch(e -> e.reasonCode().isEmpty()));
        assertTrue(proposals.getProposalHistory(first.assignment().id()).stream().allMatch(e -> e.actorUsername().isEmpty()));
        assertPositions(assigned.timeline());
    }
    @Test void requesterTimelineShowsPublicationAndOwnSignalDecisionsWithoutOtherPartiesSignals() {
        var published = published();
        optB(); var providerSignal = appointments.signalChange(published.id(), published.version(), AppointmentChangeType.RESCHEDULE, AppointmentChangeReason.SCHEDULE_ISSUE);
        optA(); var own = appointments.signalChange(published.id(), published.version(), AppointmentChangeType.CANCEL, AppointmentChangeReason.OPT_WITHDRAWAL);
        banco(); appointments.dismissChange(own.id(), own.version(), ChangeDecisionReason.NO_CHANGE_NEEDED);
        assertEquals(2, reads.getForBanco(first.requestId()).changes().size());
        optA(); var mine = reads.getMine(first.requestId());
        assertEquals(1, mine.appointments().size()); assertEquals(own.id(), mine.myChanges().getFirst().id());
        assertTrue(mine.timeline().stream().anyMatch(e -> e.type() == RequestEventType.APPOINTMENT_PUBLISHED));
        assertTrue(mine.timeline().stream().anyMatch(e -> e.entityId().equals(own.id()) && e.type() == RequestEventType.APPOINTMENT_CHANGE_DISMISSED));
        assertTrue(mine.timeline().stream().noneMatch(e -> e.entityId().equals(providerSignal.id())));
        assertTrue(mine.timeline().stream().noneMatch(e -> Set.of(RequestEventType.APPOINTMENT_CREATED, RequestEventType.APPOINTMENT_CONFIRMED, RequestEventType.PROPOSAL_CREATED).contains(e.type())));
        assertPositions(mine.timeline()); assertEquals(mine.timeline(), reads.timelineMine(first.requestId()));
    }
    @Test void replacementDetailsRemainHiddenWhilePublishedPredecessorIsShownAsSuperseded() {
        var old = published(); var next = appointments.updateDetails(old.id(), old.version(), remote(14, 15)).appointment();
        optA(); var detail = reads.getMine(first.requestId());
        assertEquals(1, detail.appointments().size());
        assertEquals(AppointmentStatus.SUPERSEDED, detail.appointments().getFirst().status());
        assertTrue(detail.timeline().stream().anyMatch(e -> e.type() == RequestEventType.APPOINTMENT_SUPERSEDED));
        assertTrue(detail.timeline().stream().noneMatch(e -> e.entityId().equals(next.id())));
        optB(); assertEquals(2, reads.getAssigned(first.requestId()).appointments().size());
    }
    @Autowired ProposalRepository proposalRepository;
    @Autowired RequestEventRepository requestEvents;

    // Dato storico gia presente prima della nuova regola, senza aggirare il servizio in produzione.
    private Scenario legacySelfAssignment() {
        UUID optId = DemoOrganizationIds.OPT_A;
        banco(); var measure = catalog.createMeasure(new MeasureCommand("Storico " + UUID.randomUUID(), "Fixture sintetica", true));
        optA(); var pending = offers.submitOffer(new ProviderOfferCommand(measure.id(), Set.of(DeliveryMode.REMOTE), null,
                List.of(new WeeklyAvailability(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(17, 0))), List.of()));
        banco(); var offer = offers.approve(pending.id(), pending.version());
        optA(); UUID id = requests.submitRequestForMeasure(measure.id());
        banco(); requests.startProcessing(id);
        proposalRepository.saveCycle(new SearchCycle(id, 1, null));
        Instant now = Instant.now();
        requestEvents.append(RequestEvent.create(id, RequestEventType.SEARCH_CYCLE_STARTED, id, "banco", "BANCO", now, null));
        var stored = proposalRepository.save(ProviderProposal.pending(id, 1, offer.id(), offer.version(),
                new ProviderKey(ProviderKind.OPT, optId), new ProposalRecipient(ProposalRecipient.Type.OPT_ORGANIZATION, optId),
                1, ProposalSelectionReason.FOLLOW_RECOMMENDATION, Set.of(), false, now));
        requestEvents.append(RequestEvent.create(id, RequestEventType.PROPOSAL_CREATED, stored.id(), "banco", "BANCO", now,
                ProposalSelectionReason.FOLLOW_RECOMMENDATION.name()));
        optA(); var accepted = proposals.accept(stored.id(), stored.version());
        banco(); return new Scenario(id, measure.id(), offer, accepted);
    }
    @Test void optActingAsRequesterDoesNotGainProviderDraftsOrPrepublicationSignals() {
        var same = legacySelfAssignment();
        var pending = create(same, remote(10, 11)).appointment();
        optA(); var privateSignal = appointments.signalChange(pending.id(), pending.version(), AppointmentChangeType.RESCHEDULE, AppointmentChangeReason.SCHEDULE_ISSUE);
        assertTrue(reads.getMine(same.requestId()).appointments().isEmpty());
        assertEquals(1, reads.getAssigned(same.requestId()).myChanges().size());
        var confirmed = appointments.confirm(pending.id(), pending.version()); banco();
        var published = appointments.publish(confirmed.id(), confirmed.version()).appointment();
        optA(); var requester = reads.getMine(same.requestId());
        assertEquals(1, requester.appointments().size()); assertTrue(requester.myChanges().isEmpty());
        assertTrue(requester.timeline().stream().noneMatch(e -> e.entityId().equals(privateSignal.id())));
        assertEquals(1, reads.getAssigned(same.requestId()).myChanges().size());
        var publicSignal = appointments.signalChange(published.id(), published.version(), AppointmentChangeType.CANCEL, AppointmentChangeReason.OPT_WITHDRAWAL);
        assertEquals(publicSignal.id(), reads.getMine(same.requestId()).myChanges().getFirst().id());
    }
    @Test void revokedProviderCannotSeeLaterAssignmentOrItsCompletion() {
        var old = published();
        lifecycle.replaceProvider(first.requestId(), expected(), LifecycleReason.PROVIDER_UNAVAILABLE);
        UUID otherOpt = registerThirdOpt(); TestProviderAccounts.forOpts(optAccounts, otherOpt); opt(otherOpt); var submitted = offers.submitOffer(new ProviderOfferCommand(first.measureId(), Set.of(DeliveryMode.REMOTE), null,
                List.of(new WeeklyAvailability(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(17, 0))), List.of()));
        banco(); var offer = offers.approve(submitted.id(), submitted.version());
        var proposed = proposals.propose(first.requestId(), new ProposeCommand(offer.id(), offer.version(), 1, ProposalSelectionReason.FOLLOW_RECOMMENDATION, true));
        opt(otherOpt); var accepted = proposals.accept(proposed.id(), proposed.version()); banco();
        var pending = appointments.create(first.requestId(), new CreateAppointmentCommand(accepted.id(), remote(14, 15))).appointment();
        opt(otherOpt); var confirmed = appointments.confirm(pending.id(), pending.version()); banco();
        var next = appointments.publish(confirmed.id(), confirmed.version()).appointment(); atTime(16, 0);
        lifecycle.confirmPerformed(next.id(), next.version(), true);
        optB(); var assigned = reads.getAssigned(first.requestId());
        assertEquals(List.of(first.assignment().id()), assigned.proposals().stream().map(ProposalView::id).toList());
        assertEquals(List.of(old.id()), assigned.appointments().stream().map(AppointmentView::id).toList());
        assertTrue(assigned.timeline().stream().noneMatch(e -> e.entityId().equals(next.id()) || e.entityId().equals(proposed.id()) || e.type() == RequestEventType.REQUEST_COMPLETED));
        assertEquals(AppointmentStatus.CANCELLED, assigned.appointments().getFirst().status()); assertPositions(assigned.timeline());
    }
    @Test void declinedProviderKeepsOnlyOwnAttemptHistory() {
        optA(); var id = requests.submitRequestForMeasure(first.measureId()); banco(); requests.startProcessing(id);
        var pending = proposals.propose(id, new ProposeCommand(first.offer().id(), first.offer().version(), 0, ProposalSelectionReason.FOLLOW_RECOMMENDATION, true));
        optB(); proposals.decline(pending.id(), pending.version(), ProposalReason.CANNOT_TAKE_ASSIGNMENT);
        var detail = reads.getAssigned(id);
        assertEquals(ProposalStatus.DECLINED, detail.proposals().getFirst().status()); assertTrue(detail.appointments().isEmpty());
        assertEquals(List.of(RequestEventType.PROPOSAL_CREATED, RequestEventType.PROPOSAL_DECLINED), detail.timeline().stream().map(TimelineEventView::type).toList());
        assertPositions(detail.timeline());
    }
    @Test void unrelatedOptCannotReadAnyDetailOrTimelineAndBancoCannotUseOptContext() {
        UUID otherOpt = registerThirdOpt();
        var same = scenario(DemoOrganizationIds.OPT_A, otherOpt); optB();
        assertThrows(RequestNotFoundException.class, () -> reads.getMine(same.requestId()));
        assertThrows(RequestNotFoundException.class, () -> reads.getAssigned(same.requestId()));
        assertThrows(RequestNotFoundException.class, () -> reads.timelineMine(same.requestId()));
        assertThrows(RequestNotFoundException.class, () -> reads.timelineAssigned(same.requestId()));
        assertThrows(AccessDeniedException.class, () -> reads.getForBanco(same.requestId()));
        assertThrows(AccessDeniedException.class, () -> reads.timelineForBanco(same.requestId()));
        banco(); assertThrows(AccessDeniedException.class, () -> reads.getMine(same.requestId()));
        assertThrows(AccessDeniedException.class, () -> reads.getAssigned(same.requestId()));
    }
    @Test void readingCompletedRequestDoesNotAppendEventsOrAlterVersions() {
        var published = published(); afterAppointment(); lifecycle.confirmPerformed(published.id(), published.version(), true);
        var before = reads.getForBanco(first.requestId());
        optA(); assertTrue(reads.timelineMine(first.requestId()).stream().anyMatch(e -> e.type() == RequestEventType.REQUEST_COMPLETED));
        optB(); reads.getAssigned(first.requestId()); banco();
        var after = reads.getForBanco(first.requestId());
        assertEquals(before, after); assertEquals(before.timeline(), reads.timelineForBanco(first.requestId()));
        assertThrows(UnsupportedOperationException.class, () -> after.timeline().clear());
    }
    private void assertPositions(List<TimelineEventView> timeline) {
        assertEquals(LongStream.rangeClosed(1, timeline.size()).boxed().toList(), timeline.stream().map(TimelineEventView::position).toList());
    }
}
