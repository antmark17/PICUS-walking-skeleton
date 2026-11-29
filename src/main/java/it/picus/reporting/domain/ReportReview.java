
package it.picus.reporting.domain;

import it.picus.reporting.api.CorrectionReason;
import it.picus.reporting.api.ReportStatus;

import java.time.Instant;

import java.util.Objects;
import java.util.UUID;

public record ReportReview(

        UUID reportId,

        int revisionNumber,

        String reviewerUsername,

        Instant reviewedAt,

        ReportStatus outcome,

        CorrectionReason correctionReason

) {

    public ReportReview {

        Objects.requireNonNull(
                reportId,
                "reportId"
        );

        Objects.requireNonNull(
                reviewerUsername,
                "reviewerUsername"
        );

        Objects.requireNonNull(
                reviewedAt,
                "reviewedAt"
        );

        Objects.requireNonNull(
                outcome,
                "outcome"
        );

        reviewerUsername =
                reviewerUsername.strip();

        if (reviewerUsername.isBlank()) {

            throw new IllegalArgumentException(
                    "Identita' del revisore obbligatoria"
            );
        }

        if (revisionNumber < 1) {

            throw new IllegalArgumentException(
                    "Numero revisione non valido"
            );
        }

        if (outcome != ReportStatus.DA_CORREGGERE
                && outcome != ReportStatus.VERIFICATA) {

            throw new IllegalArgumentException(
                    "Esito della verifica non valido"
            );
        }

        if (outcome == ReportStatus.DA_CORREGGERE
                && correctionReason == null) {

            throw new IllegalArgumentException(
                    "La motivazione della correzione e' obbligatoria"
            );
        }

        if (outcome == ReportStatus.VERIFICATA
                && correctionReason != null) {

            throw new IllegalArgumentException(
                    "Una verifica positiva non richiede correzioni"
            );
        }
    }
}
