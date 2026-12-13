package it.picus.organizations.domain;

import java.util.Optional;
import java.util.UUID;

/**
 * Contratto interno di persistenza delle organizzazioni OPT.
 */
public interface OrganizationRepository {

    Organization create(Organization organization);

    Optional<Organization> findById(UUID organizationId);

    Optional<Organization> rename(
            UUID organizationId,
            String name
    );

    Optional<Organization> update(
            Organization organization
    );
}