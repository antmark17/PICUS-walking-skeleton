package it.picus.reporting.api;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

public record ReportActivityDto(

        UUID id,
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

    public boolean hasKnownDuration() {

        return endTime != null;
    }

    public boolean requiresEndTimeCompletion() {

        return origin == ActivityOrigin.PICUS

                && endTime == null;
    }
}