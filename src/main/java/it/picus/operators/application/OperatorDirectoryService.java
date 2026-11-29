
package it.picus.operators.application;

import it.picus.operators.api.OperatorDirectory;
import it.picus.operators.api.OperatorSummary;
import it.picus.operators.domain.Operator;
import it.picus.operators.domain.OperatorRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class OperatorDirectoryService
        implements OperatorDirectory {

    private final OperatorRepository repository;

    public OperatorDirectoryService(
            OperatorRepository repository
    ) {
        this.repository = repository;
    }

    @Override
    public Optional<OperatorSummary> findById(
            UUID operatorId
    ) {
        return repository.findById(operatorId)
                .map(this::toSummary);
    }

    @Override
    public List<OperatorSummary> listActive() {

        return repository.findActive()
                .stream()
                .map(this::toSummary)
                .toList();
    }

    private OperatorSummary toSummary(Operator operator) {

        return new OperatorSummary(
                operator.id(),
                operator.firstName(),
                operator.lastName(),
                operator.type(),
                operator.email(),
                operator.phone(),
                operator.active(),
                Optional.ofNullable(
                        operator.organizationId()
                ),
                operator.isPersonalAccountEligible()
        );
    }
}
