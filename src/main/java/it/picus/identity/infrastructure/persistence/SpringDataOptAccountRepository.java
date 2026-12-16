package it.picus.identity.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/**
 * Repository interno degli account organizzativi OPT.
 */
interface SpringDataOptAccountRepository
        extends JpaRepository<OptAccountEntity, UUID> {

    Optional<OptAccountEntity> findByUsername(
            String username
    );

    boolean existsByUsername(String username);
}