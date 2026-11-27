package it.picus.reporting.api;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

public record ManualActivityInput(

        UUID id,
        LocalDate date,
        LocalTime startTime,
        LocalTime endTime,
        UUID measureId,
        String municipality,
        ActivityMode mode,
        UUID organizationId,
        int beneficiariesCount,
        BeneficiaryType beneficiaryType

) {
}