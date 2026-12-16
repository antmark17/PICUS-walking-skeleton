package it.picus.requests.application;

import it.picus.catalog.api.*;
import it.picus.identity.api.*;
import it.picus.organizations.domain.DemoOrganizationIds;
import it.picus.providers.api.*;
import it.picus.requests.api.*;
import it.picus.requests.domain.RequestStatus;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@SpringBootTest
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:proposalConcurrency;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000")
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class ProposalConcurrencyTest {
    @Autowired ProposalUseCases proposals;
    @Autowired RequestUseCases requests;
    @Autowired ProviderOfferUseCases offers;
    @Autowired CatalogUseCases catalog;
    @Autowired AcceptedAssignmentLookup assignments;
    @MockitoBean CurrentActorProvider actors;
    private final ThreadLocal<AuthenticatedActor> actor = new ThreadLocal<>();
    private UUID requestId;
    private ProviderOfferView offer;

    @Autowired it.picus.identity.infrastructure.persistence.OptAccountService optAccounts;
    @BeforeEach void setup() {
        TestProviderAccounts.forOpts(optAccounts, DemoOrganizationIds.OPT_A, DemoOrganizationIds.OPT_B);
        when(actors.currentActor()).thenAnswer(call -> {
            var current = actor.get();
            if (current == null) throw new AccessDeniedException("Attore del thread mancante");
            return current;
        });
        actor.set(banco());
        var measure = catalog.createMeasure(new MeasureCommand("Concorrenza " + UUID.randomUUID(), "Dato sintetico", true));
        actor.set(optB()); var submitted = offers.submitOffer(new ProviderOfferCommand(measure.id(), Set.of(DeliveryMode.REMOTE), null,
                List.of(new WeeklyAvailability(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(12, 0))), List.of()));
        actor.set(banco()); offer = offers.approve(submitted.id(), submitted.version());
        actor.set(optA()); requestId = requests.submitRequestForMeasure(measure.id());
        actor.set(banco()); requests.startProcessing(requestId);
    }
    @Test void twoActualConcurrentTransactionsCreateOnlyOneActiveProposal() throws Exception {
        var result = race(() -> propose().status(), banco(), () -> propose().status(), banco());
        assertEquals(1, result.stream().filter(Attempt::success).count());
        var history = proposals.getForRequest(requestId);
        assertEquals(1, history.proposals().size());
        assertTrue(history.activeProposalId().isPresent());
        assertEquals(1, history.events().stream().filter(event -> event.type() == RequestEventType.PROPOSAL_CREATED).count());
    }
    @Test void acceptanceRacingWithdrawalHasExactlyOneWinnerAndConsistentAudit() throws Exception {
        ProposalView pending = propose();
        var result = race(() -> proposals.accept(pending.id(), pending.version()).status(), optB(),
                () -> proposals.withdraw(pending.id(), pending.version(), ProposalReason.NO_RESPONSE).status(), banco());
        assertEquals(1, result.stream().filter(Attempt::success).count());
        var finalProposal = proposals.getProposal(pending.id());
        assertTrue(finalProposal.status() == ProposalStatus.ACCEPTED || finalProposal.status() == ProposalStatus.WITHDRAWN);
        assertEquals(finalProposal.status() == ProposalStatus.ACCEPTED, assignments.findAccepted(requestId).isPresent());
        var history = proposals.getForRequest(requestId);
        assertEquals(1, history.events().stream().filter(event -> event.type() == RequestEventType.PROPOSAL_ACCEPTED
                || event.type() == RequestEventType.PROPOSAL_WITHDRAWN).count());
        assertEquals(RequestStatus.IN_ELABORAZIONE, requests.getForBanco(requestId).status());
    }
    private List<Attempt> race(Callable<ProposalStatus> first, AuthenticatedActor firstActor,
            Callable<ProposalStatus> second, AuthenticatedActor secondActor) throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2); var start = new CountDownLatch(1);
        try {
            Future<Attempt> a = pool.submit(task(first, firstActor, ready, start));
            Future<Attempt> b = pool.submit(task(second, secondActor, ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS)); start.countDown();
            return List.of(a.get(20, TimeUnit.SECONDS), b.get(20, TimeUnit.SECONDS));
        } finally { start.countDown(); pool.shutdownNow(); }
    }
    private Callable<Attempt> task(Callable<ProposalStatus> action, AuthenticatedActor current,
            CountDownLatch ready, CountDownLatch start) {
        return () -> {
            actor.set(current); ready.countDown();
            try {
                if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Avvio concorrente mancato");
                return new Attempt(true, action.call());
            } catch (ProposalConflictException expected) { return new Attempt(false, null); }
            finally { actor.remove(); }
        };
    }
    private ProposalView propose() {
        return proposals.propose(requestId, new ProposeCommand(offer.id(), offer.version(), 0, ProposalSelectionReason.FOLLOW_RECOMMENDATION, true));
    }
    private AuthenticatedActor banco() { return new AuthenticatedActor("banco", ActorRole.BANCO, Optional.empty()); }
    private AuthenticatedActor optA() { return new AuthenticatedActor("opt_a", ActorRole.OPT, Optional.of(DemoOrganizationIds.OPT_A)); }
    private AuthenticatedActor optB() { return new AuthenticatedActor("opt_b", ActorRole.OPT, Optional.of(DemoOrganizationIds.OPT_B)); }
    private record Attempt(boolean success, ProposalStatus status) {}
}
