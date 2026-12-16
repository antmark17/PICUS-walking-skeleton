package it.picus.requests.application;

import it.picus.catalog.application.DemoCatalogSeed;
import it.picus.identity.api.*;
import it.picus.matching.api.*;
import it.picus.matching.application.MatchingService;
import it.picus.organizations.domain.DemoOrganizationIds;
import it.picus.organizations.api.OrganizationLookup;
import it.picus.territory.api.TerritoryUseCases;
import it.picus.territory.application.DemoTerritorySeed;
import it.picus.providers.api.*;
import it.picus.requests.api.*;
import it.picus.requests.domain.RequestStatus;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doReturn;

@SpringBootTest
@Transactional
class ProposalFlowIntegrationTest {
    @Autowired ProposalUseCases proposals;
    @Autowired RequestUseCases requests;
    @Autowired ProviderOfferUseCases offers;
    @MockitoSpyBean MatchingService matching;
    @Autowired AcceptedAssignmentLookup assignments;
    @MockitoSpyBean OrganizationLookup organizations;
    @Autowired TerritoryUseCases territories;
    private UUID registerThirdOpt() {
        UUID id = UUID.randomUUID();
        doReturn(true).when(organizations).existsById(id);
        banco(); territories.assignOptMunicipality(id, null, DemoTerritorySeed.CENTRE);
        return id;
    }

    @MockitoBean CurrentActorProvider actors;
    private UUID requestId;
    private ProviderOfferView offer;

    @Autowired it.picus.identity.infrastructure.persistence.OptAccountService optAccounts;
    @BeforeEach void setup() {
        TestProviderAccounts.forOpts(optAccounts, DemoOrganizationIds.OPT_A, DemoOrganizationIds.OPT_B);
        optB(); var submitted = offers.submitOffer(offerCommand(9, 12));
        banco(); offer = offers.approve(submitted.id(), submitted.version());
        optA(); requestId = requests.submitRequestForMeasure(DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT);
        banco(); requests.startProcessing(requestId);
    }
    @Test void proposalHasRealRecipientPersistentInboxAndPrivateBancoDecisionSnapshot() {
        assertEquals(0, proposals.getForRequest(requestId).currentCycle());
        ProposalView proposal = propose(0);
        assertEquals(ProposalStatus.PENDING, proposal.status());
        assertEquals(DemoOrganizationIds.OPT_B, proposal.recipient().id());
        assertTrue(assignments.findAccepted(requestId).isEmpty());
        var history = proposals.getForRequest(requestId);
        assertEquals(1, history.currentCycle());
        assertEquals(proposal.id(), history.activeProposalId().orElseThrow());
        assertTrue(history.proposals().getFirst().incompleteSearchAcknowledged());
        assertFalse(history.proposals().getFirst().missingAtSelection().contains(MatchingDependency.SEARCH_ATTEMPTS));
        assertEquals(List.of(RequestEventType.REQUEST_SUBMITTED, RequestEventType.PROCESSING_STARTED,
                RequestEventType.SEARCH_CYCLE_STARTED, RequestEventType.PROPOSAL_CREATED), history.events().stream().map(RequestEventView::type).toList());
        assertEquals(List.of(1L, 2L, 3L, 4L), history.events().stream().map(RequestEventView::sequence).toList());
        optB();
        assertEquals(1, proposals.countPendingIncoming());
        assertEquals(proposal.id(), proposals.listIncoming().getFirst().id());
        assertTrue(proposals.getProposalHistory(proposal.id()).getFirst().reasonCode().isEmpty());
        optA();
        assertTrue(proposals.listIncoming().isEmpty());
        assertThrows(ProposalNotFoundException.class, () -> proposals.getProposal(proposal.id()));
        assertThrows(ProposalNotFoundException.class, () -> proposals.getProposalHistory(proposal.id()));
        assertThrows(AccessDeniedException.class, () -> proposals.getForRequest(requestId));
    }
    @Test void acceptanceCreatesOneActiveAssignmentWithoutCompletingRequest() {
        ProposalView pending = propose(0);
        assertThrows(ProposalConflictException.class, () -> propose(1));
        optB(); var accepted = proposals.accept(pending.id(), pending.version());
        assertEquals(ProposalStatus.ACCEPTED, accepted.status());
        assertEquals(0, proposals.countPendingIncoming());
        assertEquals(accepted.id(), assignments.findAccepted(requestId).orElseThrow().id());
        assertThrows(ProposalConflictException.class, () -> proposals.accept(pending.id(), pending.version()));
        banco();
        assertThrows(ProposalConflictException.class, () -> propose(1));
        assertThrows(ProposalConflictException.class, () -> proposals.restartSearch(requestId, 1, ProposalReason.AVAILABILITY_RECHECK));
        assertThrows(ProposalConflictException.class, () -> proposals.withdraw(accepted.id(), accepted.version(), ProposalReason.NO_RESPONSE));
        assertEquals(RequestStatus.IN_ELABORAZIONE, requests.getForBanco(requestId).status());
        assertEquals(1, proposals.getForRequest(requestId).events().stream().filter(event -> event.type() == RequestEventType.PROPOSAL_ACCEPTED).count());
    }
    @Test void declinedProviderStaysExcludedUntilBancoExplicitlyStartsNewCycle() {
        ProposalView pending = propose(0);
        optB(); proposals.decline(pending.id(), pending.version(), ProposalReason.PROVIDER_UNAVAILABLE);
        banco();
        assertTrue(matching.findCandidates(requestId).candidates().isEmpty());
        assertFalse(matching.findCandidates(requestId).missingDependencies().contains(MatchingDependency.SEARCH_ATTEMPTS));
        assertEquals(1, proposals.getForRequest(requestId).currentCycle());
        assertThrows(ProposalConflictException.class, () -> propose(1));
        assertEquals(2, proposals.restartSearch(requestId, 1, ProposalReason.AVAILABILITY_RECHECK));
        assertThrows(ProposalConflictException.class, () -> propose(1));
        ProposalView again = propose(2);
        assertEquals(2, again.cycle());
        var history = proposals.getForRequest(requestId);
        assertEquals(List.of(ProposalStatus.DECLINED, ProposalStatus.PENDING), history.proposals().stream().map(value -> value.proposal().status()).toList());
        assertEquals(List.of(1L, 2L), history.proposals().stream().map(value -> value.proposal().cycle()).toList());
        assertEquals(RequestStatus.IN_ELABORAZIONE, requests.getForBanco(requestId).status());
    }
    @Test void withdrawHasNoAutomaticTimeoutAndRejectsEveryLateAnswer() {
        ProposalView pending = propose(0);
        assertEquals(ProposalStatus.PENDING, proposals.getProposal(pending.id()).status());
        var withdrawn = proposals.withdraw(pending.id(), pending.version(), ProposalReason.NO_RESPONSE);
        optB();
        assertEquals(0, proposals.countPendingIncoming());
        assertThrows(ProposalConflictException.class, () -> proposals.accept(pending.id(), pending.version()));
        assertThrows(ProposalConflictException.class, () -> proposals.accept(withdrawn.id(), withdrawn.version()));
        assertThrows(ProposalConflictException.class, () -> proposals.decline(withdrawn.id(), withdrawn.version(), ProposalReason.CANNOT_TAKE_ASSIGNMENT));
        banco();
        assertTrue(proposals.getForRequest(requestId).activeProposalId().isEmpty());
        assertTrue(matching.findCandidates(requestId).candidates().isEmpty());
    }
    @Test void wrongActorsAndUnrecognizedOrganizationsCannotSendOrAnswer() {
        ProposalView pending = propose(0);
        assertThrows(AccessDeniedException.class, () -> proposals.accept(pending.id(), pending.version()));
        optA();
        assertThrows(AccessDeniedException.class, () -> propose(1));
        assertThrows(AccessDeniedException.class, () -> proposals.withdraw(pending.id(), pending.version(), ProposalReason.NO_RESPONSE));
        assertThrows(AccessDeniedException.class, () -> proposals.restartSearch(requestId, 1, ProposalReason.BANCO_REASSESSMENT));
        assertThrows(ProposalNotFoundException.class, () -> proposals.accept(pending.id(), pending.version()));
        assertThrows(ProposalNotFoundException.class, () -> proposals.decline(pending.id(), pending.version(), ProposalReason.CANNOT_TAKE_ASSIGNMENT));
        when(actors.currentActor()).thenReturn(new AuthenticatedActor("unknown", ActorRole.OPT, Optional.of(UUID.randomUUID())));
        assertThrows(AccessDeniedException.class, proposals::listIncoming);
    }
    @Test void completeIntegratedSearchDoesNotRequirePartialAcknowledgement() {
        var result = matching.findCandidates(requestId);
        assertTrue(result.complete());
        var proposal = proposals.propose(requestId, new ProposeCommand(offer.id(), offer.version(), 0,
                ProposalSelectionReason.FOLLOW_RECOMMENDATION, false));
        assertEquals(ProposalStatus.PENDING, proposal.status());
        assertTrue(proposals.getForRequest(requestId).proposals().getFirst().missingAtSelection().isEmpty());
    }
    @Test void partialSearchAndStaleCycleOrOfferRequireExplicitReviewBeforeAnyWrite() {
        // Le fonti G2 sono collegate: simuliamo esplicitamente una ricerca parziale.
        var actual = matching.findCandidates(requestId);
        assertTrue(actual.complete());
        MatchingService target = AopTestUtils.getUltimateTargetObject(matching);
        doReturn(new MatchingResult(actual.requestId(), actual.measureId(), actual.searchedAt(),
                actual.candidates(), actual.remoteFallback(), Set.of(MatchingDependency.PROGRAM_OPERATOR_OFFERS),
                actual.loadOrderingComplete())).when(target).findCandidates(requestId);
        assertFalse(matching.findCandidates(requestId).complete());
        assertThrows(ProposalIntegrationException.class, () -> proposals.propose(requestId,
                new ProposeCommand(offer.id(), offer.version(), 0, ProposalSelectionReason.FOLLOW_RECOMMENDATION, false)));
        assertThrows(ProposalConflictException.class, () -> proposals.propose(requestId,
                new ProposeCommand(offer.id(), offer.version() + 1, 0, ProposalSelectionReason.FOLLOW_RECOMMENDATION, true)));
        assertThrows(ProposalConflictException.class, () -> propose(1));
        assertThrows(ProposalConflictException.class, () -> proposals.propose(requestId,
                new ProposeCommand(UUID.randomUUID(), 0, 0, ProposalSelectionReason.FOLLOW_RECOMMENDATION, true)));
        var history = proposals.getForRequest(requestId);
        assertTrue(history.proposals().isEmpty()); assertEquals(0, history.currentCycle()); assertEquals(2, history.events().size());
    }
    @Test void choosingOutsideOrderRequiresExplicitReasonAndStoresItOnlyForBanco() {
        UUID otherOpt = registerThirdOpt(); TestProviderAccounts.forOpts(optAccounts, otherOpt);
        opt(otherOpt); var pendingOther = offers.submitOffer(offerCommand(9, 12));
        banco(); offers.approve(pendingOther.id(), pendingOther.version());
        assertEquals(otherOpt, matching.findCandidates(requestId).candidates().getFirst().provider().id());
        assertThrows(ProposalConflictException.class, () -> propose(0));
        var selected = proposals.propose(requestId, new ProposeCommand(offer.id(), offer.version(), 0,
                ProposalSelectionReason.BANCO_OPERATIONAL_CHOICE, true));
        var decision = proposals.getForRequest(requestId).proposals().getFirst();
        assertEquals(2, decision.selectedRank());
        assertEquals(ProposalSelectionReason.BANCO_OPERATIONAL_CHOICE, decision.selectionReason());
        optB(); assertTrue(proposals.getProposalHistory(selected.id()).getFirst().reasonCode().isEmpty());
    }
    @Test void revocationAfterTheProposalKeepsHistoryAndLetsBancoMoveToTheNextProvider() {
        UUID otherOpt = registerThirdOpt(); TestProviderAccounts.forOpts(optAccounts, otherOpt);
        opt(otherOpt); var pendingOther = offers.submitOffer(offerCommand(9, 12));
        banco(); var other = offers.approve(pendingOther.id(), pendingOther.version());
        var proposal = proposals.propose(requestId, new ProposeCommand(other.id(), other.version(), 0,
                ProposalSelectionReason.FOLLOW_RECOMMENDATION, true));
        optAccounts.disable(otherOpt);
        assertEquals(ProposalStatus.PENDING, proposals.getForRequest(requestId).proposals().getFirst().proposal().status(),
                "la revoca non riscrive lo storico: decide il Banco");
        proposals.withdraw(proposal.id(), proposal.version(), ProposalReason.PROVIDER_UNAVAILABLE);
        var next = matching.findCandidates(requestId).candidates();
        assertEquals(List.of(DemoOrganizationIds.OPT_B), next.stream().map(c -> c.provider().id()).toList());
        proposals.propose(requestId, new ProposeCommand(offer.id(), offer.version(), 1,
                ProposalSelectionReason.FOLLOW_RECOMMENDATION, true));
        assertEquals(List.of(ProposalStatus.WITHDRAWN, ProposalStatus.PENDING),
                proposals.getForRequest(requestId).proposals().stream().map(d -> d.proposal().status()).toList());
    }
    @Test void requesterCannotReceiveNewProposalEvenWithAnInconsistentMatchingResult() {
        optA(); var ownPending = offers.submitOffer(offerCommand(9, 12));
        banco(); var own = offers.approve(ownPending.id(), ownPending.version());
        var command = new ProposeCommand(own.id(), own.version(), 0, ProposalSelectionReason.BANCO_OPERATIONAL_CHOICE, true);
        var actual = matching.findCandidates(requestId);
        assertTrue(actual.candidates().stream().noneMatch(c -> c.offerId().equals(own.id())));
        assertThrows(ProposalConflictException.class, () -> proposals.propose(requestId, command));
        var key = new ProviderKey(ProviderKind.OPT, DemoOrganizationIds.OPT_A);
        var invalid = new ProviderCandidateDto(own.id(), own.version(), key,
                new ProposalRecipient(ProposalRecipient.Type.OPT_ORGANIZATION, key.id()),
                RankingTier.LOCAL_OPT, GeographicArea.SAME_MUNICIPALITY,
                Optional.of(DemoTerritorySeed.CENTRE), OptionalLong.of(0), Set.of(DeliveryMode.REMOTE),
                Optional.empty(), own.availability(), List.of(), List.of("Fixture contrattuale"));
        MatchingService target = AopTestUtils.getUltimateTargetObject(matching);
        doReturn(new MatchingResult(actual.requestId(), actual.measureId(), actual.searchedAt(),
                List.of(invalid), List.of(), Set.of(), true)).when(target).findCandidates(requestId);
        var conflict = assertThrows(ProposalConflictException.class, () -> proposals.propose(requestId, command));
        assertTrue(conflict.getMessage().contains("OPT richiedente"));
        var history = proposals.getForRequest(requestId);
        assertEquals(0, history.currentCycle());
        assertTrue(history.proposals().isEmpty());
        assertEquals(2, history.events().size());
        optA(); assertEquals(0, proposals.countPendingIncoming());
    }
    @Test void proposalRemainsAcceptableWhilePreviousApprovedContentIsStillEffective() {
        ProposalView pending = propose(0);
        optB(); var changed = offers.updateMine(offer.id(), offer.version(), offerCommand(14, 16));
        assertEquals(ProviderOfferStatus.PENDING_APPROVAL, changed.status());
        assertEquals(ProposalStatus.ACCEPTED, proposals.accept(pending.id(), pending.version()).status());
        banco();
        assertEquals(RequestStatus.IN_ELABORAZIONE, requests.getForBanco(requestId).status());
    }
    @Test void anOfferChangedAfterProposalCannotBeAcceptedUsingOldTerms() {
        ProposalView pending = propose(0);
        optB(); var changed = offers.updateMine(offer.id(), offer.version(), offerCommand(14, 16));
        banco(); offer = offers.approve(changed.id(), changed.version());
        optB(); assertThrows(ProposalConflictException.class, () -> proposals.accept(pending.id(), pending.version()));
        banco(); proposals.withdraw(pending.id(), pending.version(), ProposalReason.OFFER_CHANGED);
        proposals.restartSearch(requestId, 1, ProposalReason.AVAILABILITY_RECHECK);
        var renewed = propose(2);
        optB(); assertEquals(ProposalStatus.ACCEPTED, proposals.accept(renewed.id(), renewed.version()).status());
    }
    @Test void invalidReasonsAndUnapprovedOffersCannotBeUsed() {
        optA(); var unapproved = offers.submitOffer(offerCommand(9, 12));
        banco();
        assertThrows(ProposalConflictException.class, () -> proposals.propose(requestId,
                new ProposeCommand(unapproved.id(), unapproved.version(), 0, ProposalSelectionReason.BANCO_OPERATIONAL_CHOICE, true)));
        ProposalView pending = propose(0);
        assertThrows(IllegalArgumentException.class, () -> proposals.withdraw(pending.id(), pending.version(), null));
        optB();
        assertThrows(IllegalArgumentException.class, () -> proposals.decline(pending.id(), pending.version(), null));
        assertThrows(IllegalArgumentException.class, () -> proposals.decline(pending.id(), pending.version(), ProposalReason.REQUEST_COMPLETED));
        assertEquals(ProposalStatus.PENDING, proposals.getProposal(pending.id()).status());
    }
    private ProposalView propose(long cycle) {
        return proposals.propose(requestId, new ProposeCommand(offer.id(), offer.version(), cycle, ProposalSelectionReason.FOLLOW_RECOMMENDATION, true));
    }
    private ProviderOfferCommand offerCommand(int start, int end) {
        return new ProviderOfferCommand(DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT, Set.of(DeliveryMode.REMOTE), null,
                List.of(new WeeklyAvailability(DayOfWeek.MONDAY, LocalTime.of(start, 0), LocalTime.of(end, 0))), List.of());
    }
    private void optA() { opt(DemoOrganizationIds.OPT_A); }
    private void optB() { opt(DemoOrganizationIds.OPT_B); }
    private void opt(UUID id) { when(actors.currentActor()).thenReturn(new AuthenticatedActor("opt-" + id, ActorRole.OPT, Optional.of(id))); }
    private void banco() { when(actors.currentActor()).thenReturn(new AuthenticatedActor("banco", ActorRole.BANCO, Optional.empty())); }
}
