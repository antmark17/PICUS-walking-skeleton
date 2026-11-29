
package it.picus.operators.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/**
 * Repository Spring Data JPA interno al modulo Operators.
 */
interface SpringDataOperatorRepository
        extends JpaRepository<OperatorEntity, UUID> {

    List<OperatorEntity>
            findByActiveTrueOrderByLastNameAscFirstNameAsc();
}
