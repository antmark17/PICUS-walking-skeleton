
package it.picus.organizations.api;

import java.util.Optional;
import java.util.UUID;

/**
 * Contratto pubblico di consultazione
 * delle organizzazioni OPT.
 */
public interface OrganizationLookup {

    boolean existsById(UUID organizationId);

    default Optional<OrganizationSummary> lookup(
            UUID organizationId
    ) {
        return Optional.empty();
    }
}
