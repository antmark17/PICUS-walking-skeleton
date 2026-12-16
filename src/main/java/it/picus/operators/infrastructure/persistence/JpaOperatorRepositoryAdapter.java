
package it.picus.operators.infrastructure.persistence;

import it.picus.operators.domain.Operator;
import it.picus.operators.domain.OperatorRepository;
import it.picus.organizations.api.OrganizationLookup;

import org.springframework.stereotype.Repository;
import org.springframework.data.domain.Sort;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Adapter JPA per la persistenza degli operatori.
 */
@Repository
@Transactional(readOnly = true)
public class JpaOperatorRepositoryAdapter
        implements OperatorRepository {

    private final SpringDataOperatorRepository repository;
    private final OrganizationLookup organizationLookup;

    public JpaOperatorRepositoryAdapter(
            SpringDataOperatorRepository repository,
            OrganizationLookup organizationLookup
    ) {
        this.repository = repository;
        this.organizationLookup = organizationLookup;
    }

    @Override
    @Transactional
    public Operator create(Operator operator) {

        Objects.requireNonNull(operator, "operator");

        if (operator.organizationId() != null
                && !organizationLookup.existsById(
                        operator.organizationId()
                )) {

            throw new IllegalArgumentException(
                    "Organizzazione OPT non esistente"
            );
        }

        if (repository.existsById(operator.id())) {
            throw new IllegalArgumentException(
                    "Operatore gia' esistente"
            );
        }

        OperatorEntity entity =
                OperatorMapper.toNewEntity(operator);

        OperatorEntity saved =
                repository.saveAndFlush(entity);

        return OperatorMapper.toDomain(saved);
    }

    @Override
    public Optional<Operator> findById(UUID operatorId) {

        Objects.requireNonNull(operatorId, "operatorId");

        return repository.findById(operatorId)
                .map(OperatorMapper::toDomain);
    }

    @Override
    public List<Operator> findActive() {

        return repository
                .findByActiveTrueOrderByLastNameAscFirstNameAsc()
                .stream()
                .map(OperatorMapper::toDomain)
                .toList();
    }

    @Override
    public List<Operator> findAll() {
        return repository.findAll(Sort.by("lastName", "firstName", "id"))
                .stream().map(OperatorMapper::toDomain).toList();
    }

    @Override
    public Optional<Versioned> findVersioned(UUID operatorId) {
        return repository.findById(operatorId)
                .map(entity -> new Versioned(OperatorMapper.toDomain(entity), entity.version));
    }

    @Override
    @Transactional
    public Optional<Versioned> lockVersioned(UUID operatorId) {
        return repository.lockById(operatorId)
                .map(entity -> new Versioned(OperatorMapper.toDomain(entity), entity.version));
    }

    @Override
    @Transactional
    public Optional<Operator> update(Operator operator, long expectedVersion) {
        Objects.requireNonNull(operator, "operator");
        if (operator.organizationId() != null && !organizationLookup.existsById(operator.organizationId())) {
            throw new IllegalArgumentException("Organizzazione OPT non esistente");
        }
        return repository.findById(operator.id()).map(entity -> {
            if (expectedVersion < 0 || !Objects.equals(entity.version, expectedVersion)) {
                throw new OptimisticLockingFailureException("Profilo modificato: ricaricare la pagina");
            }
            entity.firstName = operator.firstName();
            entity.lastName = operator.lastName();
            entity.type = operator.type();
            entity.email = operator.email();
            entity.phone = operator.phone();
            entity.active = operator.active();
            entity.organizationId = operator.organizationId();
            entity.municipalityCode = operator.municipalityCode();
            if (!entity.measureIds.equals(operator.measureIds())) {
                entity.measureIds.clear();
                entity.measureIds.addAll(operator.measureIds());
            }
            return OperatorMapper.toDomain(repository.saveAndFlush(entity));
        });
    }

    @Override
    @Transactional
    public Optional<Operator> setActive(
            UUID operatorId,
            boolean active
    ) {

        Objects.requireNonNull(operatorId, "operatorId");

        return repository.findById(operatorId)
                .map(entity -> {

                    entity.active = active;

                    OperatorEntity saved =
                            repository.saveAndFlush(entity);

                    return OperatorMapper.toDomain(saved);
                });
    }
}
