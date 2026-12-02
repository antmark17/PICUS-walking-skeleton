
package it.picus.identity.api;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Identita fornita dal backend dopo l'autenticazione.
 *
 * Gli identificativi dell'attore derivano esclusivamente
 * dal contesto di sicurezza e mai dai dati inviati dal browser.
 */
public record AuthenticatedActor(
        String username,
        ActorRole role,
        Optional<UUID> organizationId,
        Optional<UUID> operatorId
) {

    public AuthenticatedActor {

        Objects.requireNonNull(username, "username");
        Objects.requireNonNull(role, "role");
        Objects.requireNonNull(organizationId, "organizationId");
        Objects.requireNonNull(operatorId, "operatorId");

        if (username.isBlank()) {
            throw new IllegalArgumentException(
                    "Username vuoto"
            );
        }

        switch (role) {

            case BANCO -> {
                if (organizationId.isPresent()
                        || operatorId.isPresent()) {
                    throw new IllegalArgumentException(
                            "BANCO non deve avere organizationId o operatorId"
                    );
                }
            }

            case OPT -> {
                if (organizationId.isEmpty()
                        || operatorId.isPresent()) {
                    throw new IllegalArgumentException(
                            "OPT richiede solo organizationId"
                    );
                }
            }

            case OPERATORE -> {
                if (operatorId.isEmpty()
                        || organizationId.isPresent()) {
                    throw new IllegalArgumentException(
                            "OPERATORE richiede solo operatorId"
                    );
                }
            }
        }
    }

    /**
     * Costruttore mantenuto per compatibilita
     * con il Walking Skeleton e i moduli esistenti.
     */
    public AuthenticatedActor(
            String username,
            ActorRole role,
            Optional<UUID> organizationId
    ) {
        this(
                username,
                role,
                organizationId,
                Optional.empty()
        );
    }
}
