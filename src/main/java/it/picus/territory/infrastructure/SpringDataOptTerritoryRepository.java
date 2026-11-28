package it.picus.territory.infrastructure;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.Optional;

public interface SpringDataOptTerritoryRepository extends JpaRepository<OptTerritoryEntity, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from OptTerritoryEntity t where t.organizationId=:id")
    Optional<OptTerritoryEntity> findLocked(@Param("id") UUID id);
}
