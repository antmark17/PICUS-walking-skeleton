
package it.picus.organizations.infrastructure;

import it.picus.organizations.api.DemoOrganizationIds;
import it.picus.organizations.api.OrganizationLookup;
import it.picus.organizations.api.OrganizationSummary;
import it.picus.organizations.domain.Organization;

import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Implementazione dimostrativa del contratto
 * pubblico OrganizationLookup.
 */
@Component
public final class InMemoryOrganizationLookup
        implements OrganizationLookup {

    private final Map<UUID, Organization> organizations =
            Map.of(

                    DemoOrganizationIds.OPT_A,
                    new Organization(
                            DemoOrganizationIds.OPT_A,
                            "OPT A"
                    ),

                    DemoOrganizationIds.OPT_B,
                    new Organization(
                            DemoOrganizationIds.OPT_B,
                            "OPT B"
                    )
            );

    @Override
    public boolean existsById(UUID organizationId) {

        return organizationId != null
                && organizations.containsKey(organizationId);
    }

    @Override
    public Optional<OrganizationSummary> lookup(
            UUID organizationId
    ) {

        if (organizationId == null) {
            return Optional.empty();
        }

        return Optional.ofNullable(
                organizations.get(organizationId)
        ).map(organization ->
                new OrganizationSummary(
                        organization.id(),
                        organization.name()
                )
        );
    }
}
