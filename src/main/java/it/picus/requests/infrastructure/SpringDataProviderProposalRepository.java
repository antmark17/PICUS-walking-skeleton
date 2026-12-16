package it.picus.requests.infrastructure;

import it.picus.matching.api.ProposalRecipient;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface SpringDataProviderProposalRepository extends JpaRepository<ProviderProposalEntity, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from ProviderProposalEntity p where p.id = :id")
    Optional<ProviderProposalEntity> findLocked(@Param("id") UUID id);
    Optional<ProviderProposalEntity> findByActiveRequestId(UUID requestId);
    @Query("select p.requestId, p.providerKind, p.providerId from ProviderProposalEntity p "
            + "where p.status = :accepted or (p.status = :closed and p.reason = :completed)")
    List<Object[]> findServing(@Param("accepted") it.picus.requests.api.ProposalStatus accepted,
            @Param("closed") it.picus.requests.api.ProposalStatus closed,
            @Param("completed") it.picus.requests.api.ProposalReason completed);
    List<ProviderProposalEntity> findByRequestIdOrderByCycleNumberAscCreatedAtAscIdAsc(UUID requestId);
    List<ProviderProposalEntity> findByRecipientTypeAndRecipientIdOrderByCreatedAtDescIdAsc(ProposalRecipient.Type type, UUID recipientId);
}
