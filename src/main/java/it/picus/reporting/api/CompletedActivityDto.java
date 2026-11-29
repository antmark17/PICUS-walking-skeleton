package it.picus.reporting.api;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public record CompletedActivityDto(

        UUID appointmentId,
        UUID requestId,
        UUID measureId,
        String measureDescription,
        LocalDate date,
        LocalTime startTime,
        Optional<LocalTime> endTime,
        ActivityMode mode,
        Optional<String> municipality,
        Optional<UUID> requestingOptId

) {

    public CompletedActivityDto {

        Objects.requireNonNull(appointmentId);
        Objects.requireNonNull(requestId);
        Objects.requireNonNull(measureId);
        Objects.requireNonNull(measureDescription);
        Objects.requireNonNull(date);
        Objects.requireNonNull(startTime);
        Objects.requireNonNull(endTime);
        Objects.requireNonNull(mode);
        Objects.requireNonNull(municipality);
        Objects.requireNonNull(requestingOptId);

        measureDescription = measureDescription.strip();

        if (measureDescription.isBlank()) {

            throw new IllegalArgumentException(
                    "Descrizione della misura obbligatoria"
            );
        }

        municipality = municipality
                .map(String::strip)
                .filter(value -> !value.isBlank());
    }

    /**
     * Verifica se la prestazione puo' essere
     * importata in una rendicontazione in bozza.
     *
     * L'orario finale puo' essere assente,
     * ma non puo' essere invalido se presente.
     */
    public boolean isImportableInDraft() {

        boolean validEndTime = endTime.isEmpty()

                || endTime.orElseThrow()
                        .isAfter(startTime);

        boolean validMunicipality =
                mode != ActivityMode.IN_PERSON

                || municipality.isPresent();

        return validEndTime && validMunicipality;
    }

    /**
     * Verifica se tutti i dati obbligatori
     * della prestazione sono disponibili.
     */
    public boolean hasRequiredDetails() {

        return endTime.isPresent()

                && isImportableInDraft();
    }
}