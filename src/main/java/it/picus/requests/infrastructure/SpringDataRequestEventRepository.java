package it.picus.requests.infrastructure;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

public interface SpringDataRequestEventRepository extends Repository<RequestEventEntity, UUID> {
    RequestEventEntity saveAndFlush(RequestEventEntity event);
    List<RequestEventEntity> findByRequestIdOrderBySequenceAsc(UUID requestId);
    @Query("select coalesce(max(e.sequence), 0) + 1 from RequestEventEntity e where e.requestId = :requestId")
    long nextSequence(@Param("requestId") UUID requestId);
}
