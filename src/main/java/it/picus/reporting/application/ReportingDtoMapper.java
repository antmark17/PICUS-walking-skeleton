
package it.picus.reporting.application;

import it.picus.reporting.api.*;
import it.picus.reporting.domain.*;

import java.time.Instant;
import java.util.List;

final class ReportingDtoMapper {

    private ReportingDtoMapper() {
    }

    static BeneficiaryStatisticsDto toDto(
            BeneficiaryStatistics statistics
    ) {
        return new BeneficiaryStatisticsDto(
                statistics.totalDistinctBeneficiaries(),
                statistics.withDisability(),
                statistics.thirdCountryNationals(),
                statistics.foreignersAndMinorities(),
                statistics.homeless(),
                statistics.minors(),
                statistics.adults18To64(),
                statistics.seniors65Plus(),
                statistics.familyUnits(),
                statistics.women(),
                statistics.men(),
                statistics.adults18To29(),
                statistics.adults30To64(),
                statistics.seniorsOver65(),
                statistics.sheet()
        );
    }

    static BeneficiaryStatistics toDomain(
            BeneficiaryStatisticsDto statistics
    ) {
        return new BeneficiaryStatistics(
                statistics.totalDistinctBeneficiaries(),
                statistics.withDisability(),
                statistics.thirdCountryNationals(),
                statistics.foreignersAndMinorities(),
                statistics.homeless(),
                statistics.minors(),
                statistics.adults18To64(),
                statistics.seniors65Plus(),
                statistics.familyUnits(),
                statistics.women(),
                statistics.men(),
                statistics.adults18To29(),
                statistics.adults30To64(),
                statistics.seniorsOver65(),
                statistics.sheet()
        );
    }

    static ReportActivityDto toDto(
            ReportActivity activity
    ) {
        return new ReportActivityDto(
                activity.id(),
                activity.date(),
                activity.startTime(),
                activity.endTime(),
                activity.measureId(),
                activity.measureDescription(),
                activity.municipality(),
                activity.mode(),
                activity.origin(),
                activity.organizationId(),
                activity.requestId(),
                activity.appointmentId(),
                activity.beneficiariesCount(),
                activity.beneficiaryType()
        );
    }

    static ReportReviewDto toDto(
            ReportReview review
    ) {
        return new ReportReviewDto(
                review.revisionNumber(),
                review.reviewerUsername(),
                review.reviewedAt(),
                review.outcome(),
                review.correctionReason()
        );
    }

    static ReportRevisionDto toDto(
            ReportRevision revision
    ) {
        return new ReportRevisionDto(
                revision.reportId(),
                revision.revisionNumber(),
                revision.submittedByOperatorId(),
                revision.submittedAt(),
                activitiesToDto(revision.activities()),
                toDto(revision.statistics()),
                revision.accuracyConfirmed(),
                revision.note()
        );
    }

    static ReportSummaryDto operatorSummary(
            StoredQuarterlyReport stored
    ) {

        QuarterlyReport report = stored.report();

        return summary(
                report,
                stored.version(),
                report.activities(),
                report.statistics(),
                report.updatedAt()
        );
    }

    static ReportDetailDto operatorDetail(
            StoredQuarterlyReport stored
    ) {

        QuarterlyReport report = stored.report();

        return new ReportDetailDto(
                operatorSummary(stored),
                activitiesToDto(report.activities()),
                toDto(report.statistics()),
                report.accuracyConfirmed(),
                report.note(),
                reviewsToDto(report.reviews())
        );
    }

    static ReportSummaryDto bancoSummary(
            StoredQuarterlyReport stored
    ) {

        QuarterlyReport report = stored.report();

        ReportRevision revision =
                report.latestSubmittedRevision()
                        .orElseThrow(ReportNotFoundException::new);

        boolean correcting =
                report.status() == ReportStatus.DA_CORREGGERE;

        Long visibleVersion =
                correcting ? null : stored.version();

        Instant visibleUpdatedAt =
                correcting
                        ? report.reviews().getLast().reviewedAt()
                        : report.updatedAt();

        return summary(
                report,
                visibleVersion,
                revision.activities(),
                revision.statistics(),
                visibleUpdatedAt
        );
    }

    static ReportDetailDto bancoDetail(
            StoredQuarterlyReport stored
    ) {

        QuarterlyReport report = stored.report();

        ReportRevision revision =
                report.latestSubmittedRevision()
                        .orElseThrow(ReportNotFoundException::new);

        return new ReportDetailDto(
                bancoSummary(stored),
                activitiesToDto(revision.activities()),
                toDto(revision.statistics()),
                revision.accuracyConfirmed(),
                revision.note(),
                reviewsToDto(report.reviews())
        );
    }

    private static ReportSummaryDto summary(
            QuarterlyReport report,
            Long version,
            List<ReportActivity> activities,
            BeneficiaryStatistics statistics,
            Instant updatedAt
    ) {

        long totalDurationSeconds = activities.stream()

        .filter(ReportActivity::hasKnownDuration)

        .mapToLong(activity ->
                activity.duration().getSeconds())

        .sum();

        long totalParticipations = activities.stream()
                .mapToLong(ReportActivity::beneficiariesCount)
                .sum();

        return new ReportSummaryDto(
                report.id(),
                report.operatorId(),
                report.period().year(),
                report.period().quarter(),
                report.status(),
                version,
                report.createdAt(),
                updatedAt,
                activities.size(),
                totalDurationSeconds,
                totalParticipations,
                statistics.totalDistinctBeneficiaries()
        );
    }

    private static List<ReportActivityDto> activitiesToDto(
            List<ReportActivity> activities
    ) {
        return activities.stream()
                .map(ReportingDtoMapper::toDto)
                .toList();
    }

    private static List<ReportReviewDto> reviewsToDto(
            List<ReportReview> reviews
    ) {
        return reviews.stream()
                .map(ReportingDtoMapper::toDto)
                .toList();
    }
}
