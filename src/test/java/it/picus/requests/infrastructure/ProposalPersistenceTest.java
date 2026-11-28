package it.picus.requests.infrastructure;

import it.picus.matching.api.*;
import it.picus.requests.api.*;
import it.picus.requests.domain.*;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@Import({JpaProposalRepositoryAdapter.class, JpaRequestEventRepositoryAdapter.class})
class ProposalPersistenceTest {
    @Autowired ProposalRepository repository;
    @Autowired RequestEventRepository events;
    @Autowired TestEntityManager entityManager;
    @Autowired JdbcTemplate jdbc;
    @Test void databaseRejectsTwoActiveProposalsForTheSameRequest() {
        UUID request = UUID.randomUUID(); repository.save(pending(request)); entityManager.clear();
        assertThrows(DataIntegrityViolationException.class, () -> repository.save(pending(request)));
    }
    @Test void activeSlotCannotBeBypassedByWritingNullDirectly() {
        var proposal = repository.save(pending(UUID.randomUUID()));
        assertThrows(DataIntegrityViolationException.class, () -> jdbc.update(
                "update provider_proposals set active_request_id = null where id = ?", proposal.id()));
    }
    @Test void acceptedAssignmentKeepsSlotAndClosedAssignmentReleasesIt() {
        var pending = repository.save(pending(UUID.randomUUID()));
        var accepted = repository.save(pending.accept(Instant.now()));
        assertEquals(accepted.id(), repository.findActive(accepted.requestId()).orElseThrow().id());
        repository.save(accepted.close(ProposalReason.REQUEST_COMPLETED, Instant.now()));
        assertTrue(repository.findActive(accepted.requestId()).isEmpty());
        var next = repository.save(pending(accepted.requestId()));
        assertEquals(next.id(), repository.findActive(accepted.requestId()).orElseThrow().id());
    }
    @Test void staleDetachedAnswerCannotOverwriteAcceptedAssignment() {
        var original = repository.save(pending(UUID.randomUUID())); entityManager.clear();
        repository.save(original.accept(Instant.now())); entityManager.clear();
        assertThrows(OptimisticLockingFailureException.class,
                () -> repository.save(original.decline(ProposalReason.PROVIDER_UNAVAILABLE, Instant.now())));
    }
    @Test void appendOnlyAuditUsesStableSequenceEvenAtTheSameInstant() {
        UUID request = UUID.randomUUID();
        var first = RequestEvent.create(request, RequestEventType.SEARCH_CYCLE_STARTED, request, "banco", "BANCO", Instant.EPOCH, null);
        events.append(first);
        events.append(RequestEvent.create(request, RequestEventType.SEARCH_CYCLE_RESTARTED, request, "banco", "BANCO", Instant.EPOCH, "AVAILABILITY_RECHECK"));
        entityManager.clear();
        assertEquals(List.of(1L, 2L), events.findForRequest(request).stream().map(RequestEvent::sequence).toList());
        assertThrows(DataIntegrityViolationException.class, () -> events.append(first));
    }
    private ProviderProposal pending(UUID requestId) {
        UUID opt = UUID.randomUUID();
        return ProviderProposal.pending(requestId, 1, UUID.randomUUID(), 0, new ProviderKey(ProviderKind.OPT, opt),
                new ProposalRecipient(ProposalRecipient.Type.OPT_ORGANIZATION, opt), 1, ProposalSelectionReason.FOLLOW_RECOMMENDATION,
                Set.of(), false, Instant.now());
    }
}
