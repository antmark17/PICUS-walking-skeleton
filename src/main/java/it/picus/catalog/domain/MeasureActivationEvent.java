package it.picus.catalog.domain;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Rappresenta lo stato di attivazione
 * osservato per una misura in un determinato
 * istante temporale.
 *
 * Gli eventi gia registrati non devono
 * essere modificati retroattivamente.
 */
public record MeasureActivationEvent(

        UUID id,

        UUID measureId,

        long measureVersion,

        boolean active,

        Instant observedAt

) {

    public MeasureActivationEvent {

        Objects.requireNonNull(id, "id");

        Objects.requireNonNull(
                measureId,
                "measureId"
        );

        Objects.requireNonNull(
                observedAt,
                "observedAt"
        );

        if (measureVersion < 0) {

            throw new IllegalArgumentException(
                    "Versione misura non valida"
            );
        }
    }

    public static MeasureActivationEvent recordState(

            UUID measureId,

            long measureVersion,

            boolean active,

            Instant observedAt

    ) {

        return new MeasureActivationEvent(

                UUID.randomUUID(),

                measureId,

                measureVersion,

                active,

                observedAt

        );
    }
}