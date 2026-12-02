package it.picus.reporting.api;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record ReportRevisionDto(

        UUID reportId,
        int revisionNumber,
        UUID submittedByOperatorId,
        Instant submittedAt,
        List<ReportActivityDto> activities,
        BeneficiaryStatisticsDto statistics,
        boolean accuracyConfirmed,
        ReportNote note

) {

    public ReportRevisionDto {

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

        activities = List.copyOf(activities);
    }
}