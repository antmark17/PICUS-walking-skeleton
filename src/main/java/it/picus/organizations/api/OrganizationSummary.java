
package it.picus.organizations.api;

import java.util.Objects;
import java.util.UUID;

/**
 * Rappresentazione pubblica e immutabile
 * di un'organizzazione OPT.
 */
public record OrganizationSummary(
        UUID id,
        String name
) {

    public OrganizationSummary {

        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");

        if (name.isBlank()) {
            throw new IllegalArgumentException(
                    "Nome organizzazione obbligatorio"
            );
        }
    }
}
