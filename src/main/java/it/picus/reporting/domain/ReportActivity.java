
package it.picus.reporting.domain;

import it.picus.reporting.api.ActivityMode;
import it.picus.reporting.api.ActivityOrigin;
import it.picus.reporting.api.BeneficiaryType;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;

import java.util.Objects;
import java.util.UUID;

public record ReportActivity(

        UUID id,

        UUID reportId,

        LocalDate date,

        LocalTime startTime,

        LocalTime endTime,

        UUID measureId,

        String measureDescription,

        String municipality,

        ActivityMode mode,

        ActivityOrigin origin,

        UUID organizationId,

        UUID requestId,

        UUID appointmentId,

        int beneficiariesCount,

        BeneficiaryType beneficiaryType

) {

    public ReportActivity {

        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(reportId, "reportId");
        Objects.requireNonNull(date, "date");
        Objects.requireNonNull(startTime, "startTime");
        Objects.requireNonNull(endTime, "endTime");
        Objects.requireNonNull(measureId, "measureId");
        Objects.requireNonNull(mode, "mode");
        Objects.requireNonNull(origin, "origin");
        Objects.requireNonNull(
                beneficiaryType,
                "beneficiaryType"
        );

        measureDescription = normalize(
                measureDescription
        );

        municipality = normalize(
                municipality
        );

        if (measureDescription == null) {
            throw new IllegalArgumentException(
                    "La descrizione della misura e' obbligatoria"
            );
        }

        if (!endTime.isAfter(startTime)) {
            throw new IllegalArgumentException(
                    "L'orario finale deve essere successivo a quello iniziale"
            );
        }

        if (mode == ActivityMode.IN_PERSON
                && municipality == null) {

            throw new IllegalArgumentException(
                    "Il comune e' obbligatorio per le attivita' in presenza"
            );
        }

        if (beneficiariesCount < 0) {

            throw new IllegalArgumentException(
                    "Il numero dei beneficiari non puo' essere negativo"
            );
        }

        if (origin == ActivityOrigin.PICUS
                && (requestId == null
                || appointmentId == null)) {

            throw new IllegalArgumentException(
                    "Un'attivita' PICUS richiede richiesta e appuntamento"
            );
        }

        if (origin == ActivityOrigin.DIRECT
                && appointmentId != null) {

            throw new IllegalArgumentException(
                    "Un'attivita' diretta non puo' essere associata a un appuntamento PICUS"
            );
        }
    }

    public void validateFor(
            ReportingPeriod period,
            LocalDate today
    ) {

        Objects.requireNonNull(period, "period");
        Objects.requireNonNull(today, "today");

        if (!period.contains(date)) {

            throw new IllegalArgumentException(
                    "La data dell'attivita' non appartiene al trimestre"
            );
        }

        if (date.isAfter(today)) {

            throw new IllegalArgumentException(
                    "Non e' possibile registrare attivita' future"
            );
        }
    }

    public Duration duration() {

        return Duration.between(
                startTime,
                endTime
        );
    }

    private static String normalize(String value) {

        if (value == null || value.isBlank()) {
            return null;
        }

        return value.strip();
    }
}
