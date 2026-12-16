package it.picus.geocoding.application;

import it.picus.geocoding.api.OrganizationLocation;
import java.util.Optional;
import java.util.UUID;

public interface OrganizationLocationStore {
    Optional<OrganizationLocation> find(UUID organizationId);

    /** Insert or replace, in its own short transaction. */
    void save(OrganizationLocation location);
}
