package it.picus.reporting.api;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record ImportResultDto(

        ReportDetailDto report,
        List<UUID> importedAppointmentIds,
        List<UUID> skippedAppointmentIds

) {

    public ImportResultDto {

        Objects.requireNonNull(report);

        importedAppointmentIds =
                List.copyOf(importedAppointmentIds);

        skippedAppointmentIds =
                List.copyOf(skippedAppointmentIds);
    }
}