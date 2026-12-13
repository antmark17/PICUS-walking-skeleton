package it.picus.organizations.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/**
 * Repository Spring Data JPA interno al modulo Organizations.
 */
interface SpringDataOrganizationRepository
        extends JpaRepository<OrganizationEntity, UUID> {

    List<OrganizationEntity> findAllByOrderByNameAscIdAsc();
}