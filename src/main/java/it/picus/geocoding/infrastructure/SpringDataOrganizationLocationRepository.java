package it.picus.geocoding.infrastructure;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

interface SpringDataOrganizationLocationRepository extends JpaRepository<OrganizationLocationEntity, UUID> {}
