
package it.picus.operators.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Contratto pubblico di consultazione degli operatori.
 */
public interface OperatorDirectory {

    Optional<OperatorSummary> findById(UUID operatorId);

    List<OperatorSummary> listActive();
}
