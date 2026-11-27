
package it.picus.operators.infrastructure.persistence;

import it.picus.operators.domain.Operator;
import it.picus.operators.domain.OperatorRepository;
import it.picus.organizations.api.OrganizationLookup;

import org.springframework.stereotype.Repository;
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
