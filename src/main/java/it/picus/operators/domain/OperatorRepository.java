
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

    Optional<Operator> setActive(
            UUID operatorId,
            boolean active
    );
}
