package it.picus.requests.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

public interface SpringDataServiceRequestRepository
        extends JpaRepository<ServiceRequestEntity, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ServiceRequestEntity r where r.id = :id")
    Optional<ServiceRequestEntity> findLocked(@Param("id") UUID id);
    Optional<ServiceRequestEntity> findByIdAndOrganizationId(UUID id, UUID organizationId);

    List<ServiceRequestEntity> findByOrganizationId(UUID organizationId);
}
