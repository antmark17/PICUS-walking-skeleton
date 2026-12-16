package it.picus.organizations.application;

import it.picus.identity.api.ActorRole;
import it.picus.identity.api.AuthenticatedActor;
import it.picus.identity.api.CurrentActorProvider;
import it.picus.organizations.api.OrganizationLookup;
import it.picus.organizations.api.OrganizationSummary;
import it.picus.organizations.domain.Organization;
import it.picus.organizations.domain.OrganizationRepository;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class OrganizationManagementService {

    private final OrganizationRepository repository;
    private final OrganizationLookup lookup;
    private final CurrentActorProvider actorProvider;

    public OrganizationManagementService(
            OrganizationRepository repository,
            OrganizationLookup lookup,
            CurrentActorProvider actorProvider
    ) {
        this.repository = repository;
        this.lookup = lookup;
        this.actorProvider = actorProvider;
    }

    public record ProfileData(
            String address,
            String taxCode,
            String city,
            String facilityCode,
            Integer assistedCount,
            String activityType
    ) {
    }

    @Transactional
    public Organization create(
            String name,
            ProfileData data
    ) {

        requireRole(ActorRole.BANCO);

        Objects.requireNonNull(data, "data");

        Organization organization = new Organization(
                UUID.randomUUID(),
                name,
                data.address(),
                data.taxCode(),
                data.city(),
                data.facilityCode(),
                data.assistedCount(),
                data.activityType()
        );

        return repository.create(organization);
    }

    public List<OrganizationSummary> listOrganizations() {

        requireRole(ActorRole.BANCO);

        return lookup.listKnown();
    }

    public Organization findById(UUID organizationId) {

        requireRole(ActorRole.BANCO);

        return requireOrganization(organizationId);
    }

    public OrganizationRepository.VersionedOrganization findVersionedById(UUID organizationId) {
        requireRole(ActorRole.BANCO);
        return repository.findVersionedById(organizationId)
                .orElseThrow(() -> new NoSuchElementException("Organizzazione non trovata"));
    }

    public Organization findOwnOrganization() {

        UUID organizationId = requireOwnOrganizationId();

        return requireOrganization(organizationId);
    }

    @Transactional
    public Organization update(
            UUID organizationId,
            long expectedVersion,
            String name,
            ProfileData data
    ) {

        requireRole(ActorRole.BANCO);

        Objects.requireNonNull(data, "data");

        requireOrganization(organizationId);

        Organization updated = new Organization(
                organizationId,
                name,
                data.address(),
                data.taxCode(),
                data.city(),
                data.facilityCode(),
                data.assistedCount(),
                data.activityType()
        );

        return repository.update(updated, expectedVersion)
                .orElseThrow(() ->
                        new NoSuchElementException(
                                "Organizzazione non trovata"
                        )
                );
    }

    @Transactional
    public Organization completeOwnProfile(
            ProfileData data
    ) {

        UUID organizationId = requireOwnOrganizationId();

        Objects.requireNonNull(data, "data");

        Organization current =
                requireOrganization(organizationId);

        Organization updated = new Organization(
                current.id(),
                current.name(),
                completeField(
                        current.address(),
                        data.address()
                ),
                completeField(
                        current.taxCode(),
                        data.taxCode()
                ),
                completeField(
                        current.city(),
                        data.city()
                ),
                completeField(
                        current.facilityCode(),
                        data.facilityCode()
                ),
                current.assistedCount() != null
                        ? current.assistedCount()
                        : data.assistedCount(),
                completeField(
                        current.activityType(),
                        data.activityType()
                )
        );

        return repository.update(updated)
                .orElseThrow(() ->
                        new NoSuchElementException(
                                "Organizzazione non trovata"
                        )
                );
    }

    private Organization requireOrganization(
            UUID organizationId
    ) {

        return repository.findById(organizationId)
                .orElseThrow(() ->
                        new NoSuchElementException(
                                "Organizzazione non trovata"
                        )
                );
    }

    private AuthenticatedActor requireRole(
            ActorRole expectedRole
    ) {

        AuthenticatedActor actor =
                actorProvider.currentActor();

        if (actor.role() != expectedRole) {

            throw new AccessDeniedException(
                    "Operazione non autorizzata"
            );
        }

        return actor;
    }

    private UUID requireOwnOrganizationId() {

        AuthenticatedActor actor =
                requireRole(ActorRole.OPT);

        return actor.organizationId()
                .orElseThrow(() ->
                        new AccessDeniedException(
                                "Organizzazione non associata"
                        )
                );
    }

    private String completeField(
            String current,
            String proposed
    ) {

        if (current != null && !current.isBlank()) {
            return current;
        }

        if (proposed == null || proposed.isBlank()) {
            return current;
        }

        return proposed;
    }
}