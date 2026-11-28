package it.picus.requests.infrastructure;

import it.picus.requests.domain.RequestEvent;
import it.picus.requests.domain.RequestEventRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.*;

@Repository
@Transactional(readOnly = true)
public class JpaRequestEventRepositoryAdapter implements RequestEventRepository {
    private final SpringDataRequestEventRepository repository;
    public JpaRequestEventRepositoryAdapter(SpringDataRequestEventRepository repository) { this.repository = repository; }
    @Override @Transactional(propagation = Propagation.MANDATORY) public void append(RequestEvent event) {
        repository.saveAndFlush(new RequestEventEntity(event, repository.nextSequence(event.requestId())));
    }
    @Override public List<RequestEvent> findForRequest(UUID requestId) {
        return repository.findByRequestIdOrderBySequenceAsc(requestId).stream().map(RequestEventEntity::toDomain).toList();
    }
}
