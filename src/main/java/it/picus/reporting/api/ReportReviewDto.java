package it.picus.reporting.api;

import java.time.Instant;

public record ReportReviewDto(

        int revisionNumber,
        String reviewerUsername,
        Instant reviewedAt,
        ReportStatus outcome,
        CorrectionReason correctionReason

) {
}