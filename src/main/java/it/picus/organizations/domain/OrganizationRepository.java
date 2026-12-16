package it.picus.organizations.domain;

import java.util.Optional;
import java.util.UUID;

/**
 * Contratto interno di persistenza delle organizzazioni OPT.
 */
public interface OrganizationRepository {

    Organization create(Organization organization);

    Optional<Organization> findById(UUID organizationId);

    /** Every organization, in no particular order (maintenance tools such as the official-list importer). */
    java.util.List<Organization> findAll();

    record VersionedOrganization(Organization organization, long version) {}

    Optional<VersionedOrganization> findVersionedById(UUID organizationId);

    Optional<Organization> update(Organization organization, long expectedVersion);

    Optional<Organization> rename(
            UUID organizationId,
            String name
    );

    Optional<Organization> update(
            Organization organization
    );
}