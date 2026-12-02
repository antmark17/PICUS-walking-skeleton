
package it.picus.operators.api;

import java.util.Optional;
import java.util.UUID;

/**
 * Rappresentazione pubblica dell'anagrafica operatore.
 * Non contiene credenziali o entity JPA.
 */
public record OperatorSummary(
        UUID id,
        String firstName,
        String lastName,
        OperatorType type,
        String email,
        String phone,
        boolean active,
        Optional<UUID> organizationId,
        boolean personalAccountEligible
) {}
