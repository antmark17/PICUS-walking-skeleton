package it.picus.identity.domain;

import java.util.Objects;
import java.util.UUID;

/**
 * Account organizzativo associato a una OPT.
 */
public record OptAccount(
        UUID organizationId,
        String username,
        String passwordHash,
        boolean enabled
) {

    public OptAccount {

        Objects.requireNonNull(
                organizationId,
                "organizationId"
        );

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

    @Override
    public String toString() {

        return "OptAccount[organizationId="
                + organizationId
                + ", username=" + username
                + ", enabled=" + enabled
                + "]";
    }
}