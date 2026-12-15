package it.picus.organizations.official;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrganizationOriginRepository extends JpaRepository<OrganizationOriginEntity, UUID> {
    List<OrganizationOriginEntity> findByOrigin(String origin);
}
