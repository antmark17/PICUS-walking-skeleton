
package it.picus.operators.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.Optional;

import java.util.List;
import java.util.UUID;

/**
 * Repository Spring Data JPA interno al modulo Operators.
 */
interface SpringDataOperatorRepository
        extends JpaRepository<OperatorEntity, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from OperatorEntity o where o.id = :id")
    Optional<OperatorEntity> lockById(@Param("id") UUID id);

    List<OperatorEntity>
            findByActiveTrueOrderByLastNameAscFirstNameAsc();
}
