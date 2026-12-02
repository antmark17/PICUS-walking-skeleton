package it.picus.reporting.api;

import java.time.Instant;
import java.util.UUID;

public record ReportSummaryDto(

        UUID id,
        UUID operatorId,
        int year,
        int quarter,
        ReportStatus status,
        Long version,
        Instant createdAt,
        Instant updatedAt,
        int activityCount,
        long totalDurationSeconds,
        long totalParticipations,
        int totalDistinctBeneficiaries

) {
}