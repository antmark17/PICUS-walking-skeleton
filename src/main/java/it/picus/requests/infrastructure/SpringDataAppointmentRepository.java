package it.picus.requests.infrastructure;

import it.picus.matching.api.*;
import jakarta.persistence.LockModeType;
import java.util.*;
import java.time.LocalDate;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface SpringDataAppointmentRepository extends JpaRepository<AppointmentEntity, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AppointmentEntity a where a.id=:id")
    Optional<AppointmentEntity> findLocked(@Param("id") UUID id);
    Optional<AppointmentEntity> findByActiveRequestId(UUID requestId);
    List<AppointmentEntity> findAllByOrderByStartsAtAscIdAsc();
    List<AppointmentEntity> findByRecipientTypeAndRecipientIdOrderByStartsAtAscIdAsc(ProposalRecipient.Type type, UUID id);
    List<AppointmentEntity> findByRequestingOptIdAndPublishedAtIsNotNullOrderByStartsAtAscIdAsc(UUID id);
    List<AppointmentEntity> findByProviderKindAndProviderIdAndActiveRequestIdIsNotNullOrderByStartsAtAscIdAsc(ProviderKind kind, UUID id);
    List<AppointmentEntity> findByRequestIdOrderByStartsAtAscIdAsc(UUID id);
    @Query("""
            select a from AppointmentEntity a, ServiceRequestEntity r, ProviderProposalEntity p
            where a.requestId=r.id and a.acceptedProposalId=p.id and p.requestId=r.id
              and p.providerKind=a.providerKind and p.providerId=a.providerId
              and p.recipientType=a.recipientType and p.recipientId=a.recipientId
              and a.providerKind in :kinds and a.providerId=:providerId
              and a.date>=:fromInclusive and a.date<:toExclusive
              and a.status=it.picus.requests.api.AppointmentStatus.PERFORMED
              and a.closedAt is not null and a.closedBy is not null
              and a.closureReason=it.picus.requests.api.LifecycleReason.PERFORMANCE_VERIFIED
              and r.status=it.picus.requests.domain.RequestStatus.COMPLETATA
              and p.status=it.picus.requests.api.ProposalStatus.CLOSED
              and p.reason=it.picus.requests.api.ProposalReason.REQUEST_COMPLETED
            order by a.date, a.startTime, a.id
            """)
    List<AppointmentEntity> findPerformed(@Param("kinds") Set<ProviderKind> kinds, @Param("providerId") UUID providerId,
            @Param("fromInclusive") LocalDate fromInclusive, @Param("toExclusive") LocalDate toExclusive);
}
