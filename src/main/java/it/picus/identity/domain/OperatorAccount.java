
package it.picus.identity.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * Account personale associato a un operatore.
 * Conserva esclusivamente la password codificata.
 */
public record OperatorAccount(
        UUID operatorId,
        String username,
        String passwordHash,
        boolean enabled
) {

    public OperatorAccount {

        Objects.requireNonNull(operatorId, "operatorId");
        Objects.requireNonNull(username, "username");
        Objects.requireNonNull(passwordHash, "passwordHash");

        if (username.isBlank()) {
            throw new IllegalArgumentException(
                    "Username obbligatorio"
            );
        }

        if (passwordHash.isBlank()) {
            throw new IllegalArgumentException(
                    "Password hash obbligatorio"
            );
        }
    }

    /** Compatibilita con i costruttori della V34. */
    public OperatorAccount(UUID operatorId, String username, String passwordHash) {
        this(operatorId, username, passwordHash, true);
    }

    @Override
    public String toString() {

        return "OperatorAccount[operatorId="
                + operatorId
                + ", username="
                + username
                + "]";
    }
}
