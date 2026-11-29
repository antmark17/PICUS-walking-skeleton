
package it.picus.organizations.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Contratto pubblico di consultazione
 * delle organizzazioni OPT.
 */
public interface OrganizationLookup {

    boolean existsById(UUID organizationId);

    /** Enumerazione delle organizzazioni note al registro; compatibile con i lookup di test. */
    default List<OrganizationSummary> listKnown() {
        return List.of();
    }

    default Optional<OrganizationSummary> lookup(
            UUID organizationId
    ) {
        return Optional.empty();
    }
}
