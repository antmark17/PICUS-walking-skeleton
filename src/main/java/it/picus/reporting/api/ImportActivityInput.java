package it.picus.reporting.api;

import java.util.Objects;
import java.util.UUID;

public record ImportActivityInput(

        UUID appointmentId,
        int beneficiariesCount,
        BeneficiaryType beneficiaryType

) {

    public ImportActivityInput {

        Objects.requireNonNull(appointmentId);
        Objects.requireNonNull(beneficiaryType);

        if (beneficiariesCount < 0) {

            throw new IllegalArgumentException(
                    "Numero di beneficiari non valido"
            );
        }
    }
}