package it.picus.reporting.api;

import java.util.List;
import java.util.Objects;

public record ReportDetailDto(

        ReportSummaryDto summary,
        List<ReportActivityDto> activities,
        BeneficiaryStatisticsDto statistics,
        boolean accuracyConfirmed,
        ReportNote note,
        List<ReportReviewDto> reviews

) {

    public ReportDetailDto {

        Objects.requireNonNull(summary, "summary");
        Objects.requireNonNull(statistics, "statistics");

        activities = List.copyOf(activities);

        reviews = List.copyOf(reviews);
    }
}