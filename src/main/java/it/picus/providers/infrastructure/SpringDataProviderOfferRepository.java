package it.picus.providers.infrastructure;

import it.picus.providers.api.ProviderOfferStatus;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface SpringDataProviderOfferRepository extends JpaRepository<ProviderOfferEntity, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from ProviderOfferEntity o where o.id = :id")
    Optional<ProviderOfferEntity> findLocked(@Param("id") UUID id);
    Optional<ProviderOfferEntity> findByOrganizationIdAndMeasureId(UUID organizationId, UUID measureId);
    List<ProviderOfferEntity> findByOrganizationIdOrderByIdAsc(UUID organizationId);
    List<ProviderOfferEntity> findAllByOrderByOrganizationIdAscIdAsc();
    List<ProviderOfferEntity> findByMeasureIdAndStatusOrderByOrganizationIdAscIdAsc(UUID measureId, ProviderOfferStatus status);
}
