
package it.picus.reporting.domain;

import it.picus.reporting.api.ReportNote;

import java.time.Instant;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record ReportRevision(

        UUID reportId,

        int revisionNumber,

        UUID submittedByOperatorId,

        Instant submittedAt,

        List<ReportActivity> activities,

        BeneficiaryStatistics statistics,

        boolean accuracyConfirmed,

        ReportNote note

) {

    public ReportRevision {

        Objects.requireNonNull(reportId, "reportId");

        Objects.requireNonNull(
                submittedByOperatorId,
                "submittedByOperatorId"
        );

        Objects.requireNonNull(
                submittedAt,
                "submittedAt"
        );

        Objects.requireNonNull(
                statistics,
                "statistics"
        );

        if (revisionNumber < 1) {

            throw new IllegalArgumentException(
                    "Numero revisione non valido"
            );
        }

        if (!accuracyConfirmed) {

            throw new IllegalArgumentException(
                    "La revisione richiede la conferma di accuratezza"
            );
        }

        activities = List.copyOf(activities);

        for (ReportActivity activity : activities) {

                if (!reportId.equals(activity.reportId())) {

                    throw new IllegalArgumentException(
                            "Attivita' appartenente a un'altra scheda"
                    );
                }

                activity.validateForSubmission();
            }
    }
}
