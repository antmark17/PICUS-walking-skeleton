
package it.picus.operators.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Contratto interno di persistenza degli operatori.
 * Non espone tecnologie o entity JPA.
 */
public interface OperatorRepository {

    Operator create(Operator operator);

    Optional<Operator> findById(UUID operatorId);

    List<Operator> findActive();

    record Versioned(Operator operator, long version) {}

    List<Operator> findAll();

    Optional<Versioned> findVersioned(UUID operatorId);

    /** Da usare in una transazione di scrittura per coordinare profilo e account. */
    Optional<Versioned> lockVersioned(UUID operatorId);

    Optional<Operator> update(Operator operator, long expectedVersion);

    Optional<Operator> setActive(
            UUID operatorId,
            boolean active
    );
}
