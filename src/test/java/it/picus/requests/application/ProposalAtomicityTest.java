package it.picus.requests.application;

import it.picus.catalog.api.*;
import it.picus.identity.api.*;
import it.picus.organizations.domain.DemoOrganizationIds;
import it.picus.providers.api.*;
import it.picus.requests.api.*;
import it.picus.requests.domain.RequestStatus;
import it.picus.requests.infrastructure.JpaRequestEventRepositoryAdapter;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.*;
import org.springframework.test.util.AopTestUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SpringBootTest
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:proposalAtomicity;DB_CLOSE_DELAY=-1")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ProposalAtomicityTest {
    @Autowired ProposalUseCases proposals;
    @Autowired RequestUseCases requests;
    @Autowired CatalogUseCases catalog;
    @Autowired ProviderOfferUseCases offers;
    @Autowired AcceptedAssignmentLookup assignments;
    @MockitoBean CurrentActorProvider actors;
    @MockitoSpyBean JpaRequestEventRepositoryAdapter events;
    private UUID requestId;
    private UUID measureId;
    private ProviderOfferView offer;
    @Autowired it.picus.identity.infrastructure.persistence.OptAccountService optAccounts;
    @BeforeEach void setup() {
        TestProviderAccounts.forOpts(optAccounts, DemoOrganizationIds.OPT_A, DemoOrganizationIds.OPT_B);
        banco(); var measure = catalog.createMeasure(new MeasureCommand("Atomicita " + UUID.randomUUID(), "Dato sintetico", true));
        measureId = measure.id();
        optB(); var submitted = offers.submitOffer(new ProviderOfferCommand(measureId, Set.of(DeliveryMode.REMOTE), null,
                List.of(new WeeklyAvailability(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(12, 0))), List.of()));
        banco(); offer = offers.approve(submitted.id(), submitted.version());
        optA(); requestId = requests.submitRequestForMeasure(measureId);
        banco(); requests.startProcessing(requestId);
    }
    @Test void auditFailureRollsBackInitialCycleAndProposal() {
        failAudit();
        assertThrows(DataAccessResourceFailureException.class, this::propose);
        var history = proposals.getForRequest(requestId);
        assertEquals(0, history.currentCycle()); assertTrue(history.proposals().isEmpty());
        assertTrue(history.activeProposalId().isEmpty()); assertEquals(2, history.events().size());
    }
    @Test void auditFailureRollsBackAcceptanceAndKeepsPendingInbox() {
        var pending = propose();
        int count = proposals.getForRequest(requestId).events().size();
        failAudit(); optB();
        assertThrows(DataAccessResourceFailureException.class, () -> proposals.accept(pending.id(), pending.version()));
        assertEquals(ProposalStatus.PENDING, proposals.getProposal(pending.id()).status());
        assertEquals(pending.version(), proposals.getProposal(pending.id()).version());
        assertEquals(1, proposals.countPendingIncoming()); assertTrue(assignments.findAccepted(requestId).isEmpty());
        banco(); assertEquals(count, proposals.getForRequest(requestId).events().size());
    }
    @Test void auditFailureAlsoRollsBackBaselineStartProcessing() {
        optA(); UUID other = requests.submitRequestForMeasure(measureId);
        banco(); failAudit();
        assertThrows(DataAccessResourceFailureException.class, () -> requests.startProcessing(other));
        assertEquals(RequestStatus.DA_VALUTARE, requests.getForBanco(other).status());
        assertEquals(1, proposals.getForRequest(other).events().size());
    }
    private void failAudit() {
        JpaRequestEventRepositoryAdapter target = AopTestUtils.getUltimateTargetObject(events);
        doThrow(new DataAccessResourceFailureException("Errore audit simulato nel test")).when(target).append(any());
    }
    private ProposalView propose() { return proposals.propose(requestId, new ProposeCommand(offer.id(), offer.version(), 0, ProposalSelectionReason.FOLLOW_RECOMMENDATION, true)); }
    private void banco() { when(actors.currentActor()).thenReturn(new AuthenticatedActor("banco", ActorRole.BANCO, Optional.empty())); }
    private void optA() { when(actors.currentActor()).thenReturn(new AuthenticatedActor("opt_a", ActorRole.OPT, Optional.of(DemoOrganizationIds.OPT_A))); }
    private void optB() { when(actors.currentActor()).thenReturn(new AuthenticatedActor("opt_b", ActorRole.OPT, Optional.of(DemoOrganizationIds.OPT_B))); }
}
