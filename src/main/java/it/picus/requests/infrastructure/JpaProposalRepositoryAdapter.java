package it.picus.requests.infrastructure;

import it.picus.matching.api.ProposalRecipient;
import it.picus.requests.domain.*;
import jakarta.persistence.*;
import java.util.*;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.*;

@Repository
@Transactional(readOnly = true)
public class JpaProposalRepositoryAdapter implements ProposalRepository {
    private final SpringDataProviderProposalRepository proposals;
    private final SpringDataSearchCycleRepository cycles;
    @PersistenceContext private EntityManager entityManager;
    public JpaProposalRepositoryAdapter(SpringDataProviderProposalRepository proposals, SpringDataSearchCycleRepository cycles) {
        this.proposals = proposals; this.cycles = cycles;
    }
    @Override @Transactional public ProviderProposal save(ProviderProposal proposal) {
        return proposals.saveAndFlush(ProviderProposalEntity.from(proposal)).toDomain();
    }
    @Override public Optional<ProviderProposal> findById(UUID id) { return proposals.findById(id).map(ProviderProposalEntity::toDomain); }
    @Override @Transactional(propagation = Propagation.MANDATORY)
    public Optional<ProviderProposal> findByIdForUpdate(UUID id) {
        return proposals.findLocked(id).map(entity -> {
            entityManager.refresh(entity, LockModeType.PESSIMISTIC_WRITE);
            return entity.toDomain();
        });
    }
    @Override public Optional<ProviderProposal> findActive(UUID requestId) {
        return proposals.findByActiveRequestId(requestId).map(ProviderProposalEntity::toDomain);
    }
    @Override public List<ProviderProposal> findForRequest(UUID requestId) {
        return proposals.findByRequestIdOrderByCycleNumberAscCreatedAtAscIdAsc(requestId).stream().map(ProviderProposalEntity::toDomain).toList();
    }
    @Override public List<ProviderProposal> findIncoming(ProposalRecipient recipient) {
        return proposals.findByRecipientTypeAndRecipientIdOrderByCreatedAtDescIdAsc(recipient.type(), recipient.id())
                .stream().map(ProviderProposalEntity::toDomain).toList();
    }
    @Override public Optional<SearchCycle> findCycle(UUID requestId) { return cycles.findById(requestId).map(SearchCycleEntity::toDomain); }
    @Override @Transactional public SearchCycle saveCycle(SearchCycle cycle) {
        return cycles.saveAndFlush(new SearchCycleEntity(cycle)).toDomain();
    }
}
