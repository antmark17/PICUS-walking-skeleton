package it.picus.organizations.infrastructure.persistence;

import it.picus.organizations.api.OrganizationLookup;
import it.picus.organizations.api.OrganizationSummary;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Adapter persistente del contratto pubblico
 * OrganizationLookup.
 */

@Component
public class JpaOrganizationLookup
        implements OrganizationLookup {

    private final SpringDataOrganizationRepository repository;

    public JpaOrganizationLookup(
            SpringDataOrganizationRepository repository
    ) {
        this.repository = repository;
    }

    @Override
    public boolean existsById(UUID organizationId) {

        return organizationId != null
                && repository.existsById(organizationId);
    }

    @Override
    public Optional<OrganizationSummary> lookup(
            UUID organizationId
    ) {

        if (organizationId == null) {
            return Optional.empty();
        }

        return repository.findById(organizationId)
                .map(this::toSummary);
    }

    @Override
    public List<OrganizationSummary> listKnown() {

        return repository
                .findAllByOrderByNameAscIdAsc()
                .stream()
                .map(this::toSummary)
                .toList();
    }

    private OrganizationSummary toSummary(
            OrganizationEntity entity
    ) {

        return new OrganizationSummary(
                entity.id,
                entity.name
        );
    }
}