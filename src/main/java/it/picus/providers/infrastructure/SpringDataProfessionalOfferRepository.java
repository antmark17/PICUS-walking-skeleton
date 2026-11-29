package it.picus.providers.infrastructure;

import it.picus.matching.api.ProviderKind;
import it.picus.providers.api.ProviderOfferStatus;
import jakarta.persistence.LockModeType;
import java.util.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface SpringDataProfessionalOfferRepository extends JpaRepository<ProfessionalOfferEntity, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from ProfessionalOfferEntity o where o.id=:id")
    Optional<ProfessionalOfferEntity> findLocked(@Param("id") UUID id);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from ProfessionalOfferEntity o where o.operatorId=:id order by o.id")
    List<ProfessionalOfferEntity> lockCalendar(@Param("id") UUID operatorId);
    Optional<ProfessionalOfferEntity> findByKindAndOperatorIdAndMeasureId(ProviderKind kind, UUID operatorId, UUID measureId);
    List<ProfessionalOfferEntity> findByOperatorIdOrderByKindAscMeasureIdAsc(UUID operatorId);
    List<ProfessionalOfferEntity> findAllByOrderByKindAscOperatorIdAscMeasureIdAsc();
    List<ProfessionalOfferEntity> findByMeasureIdAndKindAndStatusOrderByOperatorIdAsc(
            UUID measureId, ProviderKind kind, ProviderOfferStatus status);
}
