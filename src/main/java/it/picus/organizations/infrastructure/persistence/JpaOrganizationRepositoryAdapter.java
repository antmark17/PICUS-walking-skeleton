package it.picus.organizations.infrastructure.persistence;

import it.picus.organizations.domain.Organization;
import it.picus.organizations.domain.OrganizationRepository;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Adapter JPA per la persistenza delle organizzazioni OPT.
 */
@Repository
@Transactional(readOnly = true)
public class JpaOrganizationRepositoryAdapter
        implements OrganizationRepository {

    private final SpringDataOrganizationRepository repository;

    public JpaOrganizationRepositoryAdapter(
            SpringDataOrganizationRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public Organization create(Organization organization) {

        Objects.requireNonNull(organization, "organization");

        if (repository.existsById(organization.id())) {

            throw new IllegalArgumentException(
                    "Organizzazione gia' esistente");
        }

        OrganizationEntity entity = new OrganizationEntity();

        entity.id = organization.id();
        entity.name = organization.name();
        entity.address = organization.address();
        entity.taxCode = organization.taxCode();
        entity.city = organization.city();
        entity.facilityCode = organization.facilityCode();
        entity.assistedCount = organization.assistedCount();
        entity.activityType = organization.activityType();

        OrganizationEntity saved = repository.saveAndFlush(entity);

        return toDomain(saved);
    }

    @Override
    public java.util.List<Organization> findAll() {
        return repository.findAll().stream().map(this::toDomain).toList();
    }

    @Override
    public Optional<Organization> findById(
            UUID organizationId) {

        Objects.requireNonNull(
                organizationId,
                "organizationId");

        return repository.findById(organizationId)
                .map(this::toDomain);
    }

    @Override
    @Transactional
    public Optional<Organization> rename(
            UUID organizationId,
            String name) {

        Organization updated = new Organization(organizationId, name);

        return repository.findById(organizationId)
                .map(entity -> {

                    entity.name = updated.name();

                    OrganizationEntity saved = repository.saveAndFlush(entity);

                    return toDomain(saved);
                });
    }

    @Override
    @Transactional
    public Optional<Organization> update(
            Organization organization) {

        Objects.requireNonNull(organization, "organization");

        return repository.findById(organization.id())
                .map(entity -> {

                    entity.name = organization.name();
                    entity.address = organization.address();
                    entity.taxCode = organization.taxCode();
                    entity.city = organization.city();
                    entity.facilityCode = organization.facilityCode();
                    entity.assistedCount = organization.assistedCount();
                    entity.activityType = organization.activityType();

                    OrganizationEntity saved = repository.saveAndFlush(entity);

                    return toDomain(saved);
                });
    }

    @Override
    public Optional<VersionedOrganization> findVersionedById(UUID organizationId) {
        return repository.findById(organizationId)
                .map(entity -> new VersionedOrganization(toDomain(entity), entity.version));
    }

    @Override
    @Transactional
    public Optional<Organization> update(Organization organization, long expectedVersion) {
        return repository.findById(organization.id()).map(entity -> {
            if (entity.version.longValue() != expectedVersion) {
                throw new OptimisticLockingFailureException("Anagrafica non aggiornata");
            }
            return update(organization).orElseThrow();
        });
    }

    private Organization toDomain(
            OrganizationEntity entity) {

        return new Organization(
                entity.id,
                entity.name,
                entity.address,
                entity.taxCode,
                entity.city,
                entity.facilityCode,
                entity.assistedCount,
                entity.activityType);
    }
}