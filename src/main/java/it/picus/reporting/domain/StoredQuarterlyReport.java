package it.picus.reporting.domain;

import java.util.Objects;

public record StoredQuarterlyReport(
        QuarterlyReport report,
        long version
) {
    public StoredQuarterlyReport {
        Objects.requireNonNull(report, "report");

        if (version < 0) {
            throw new IllegalArgumentException(
                    "Versione della scheda non valida"
            );
        }
    }
}
