
package it.picus.identity.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

interface SpringDataOperatorAccountRepository
        extends JpaRepository<OperatorAccountEntity, UUID> {

    Optional<OperatorAccountEntity> findByUsername(
            String username
    );

    boolean existsByUsername(String username);
}
