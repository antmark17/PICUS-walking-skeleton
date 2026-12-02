package it.picus.reporting.api;

import java.util.List;
import java.util.Objects;

public record SaveQuarterlyReportCommand(

        long expectedVersion,
        List<ManualActivityInput> manualActivities,
        List<ImportedActivityUpdate> importedActivityUpdates,
        BeneficiaryStatisticsDto statistics,
        ReportNote note

) {

    public SaveQuarterlyReportCommand {

        if (expectedVersion < 0) {

            throw new IllegalArgumentException(
                    "Versione della scheda non valida"
            );
        }

        Objects.requireNonNull(
                statistics,
                "statistics"
        );

        manualActivities =
                List.copyOf(manualActivities);

        importedActivityUpdates =
                List.copyOf(importedActivityUpdates);
    }
}