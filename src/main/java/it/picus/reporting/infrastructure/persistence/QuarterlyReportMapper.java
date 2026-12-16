
package it.picus.reporting.infrastructure.persistence;

import it.picus.reporting.domain.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

final class QuarterlyReportMapper {

    private QuarterlyReportMapper() {
    }

    // Creazione di una nuova entity

    static QuarterlyReportEntity toNewEntity(
            QuarterlyReport report
    ) {

        QuarterlyReportEntity entity =
                new QuarterlyReportEntity();

        entity.id = report.id();
        entity.operatorId = report.operatorId();

        entity.reportYear = report.period().year();

        entity.reportQuarter =
                report.period().quarter();

        entity.createdAt = report.createdAt();

        entity.writeSequence = 0;

        updateCurrentData(entity, report);

        appendHistory(entity, report);

        return entity;
    }

    // Aggiornamento dei dati correnti

    static void updateCurrentData(
            QuarterlyReportEntity entity,
            QuarterlyReport report
    ) {

        entity.status = report.status();

        entity.statistics =
                toEmbeddable(report.statistics());

        entity.accuracyConfirmed =
                report.accuracyConfirmed();

        entity.note = report.note();

        entity.updatedAt = report.updatedAt();

        List<ReportActivity> currentActivities =
                toDomainActivities(
                        entity.activities,
                        entity.id
                );

        if (!currentActivities.equals(
                report.activities()
        )) {

            entity.activities.clear();

            entity.activities.addAll(
                    toEmbeddableActivities(
                            report.activities()
                    )
            );
        }
    }

    // Aggiunta delle nuove revisioni e verifiche

    static void appendHistory(
            QuarterlyReportEntity entity,
            QuarterlyReport report
    ) {

        List<ReportRevision> existingRevisions =
                toDomainRevisions(entity);

        List<ReportReview> existingReviews =
                toDomainReviews(entity);

        requireUnchangedHistory(
                existingRevisions,
                report.revisions()
        );

        requireUnchangedHistory(
                existingReviews,
                report.reviews()
        );

        for (int i = existingRevisions.size();
             i < report.revisions().size();
             i++) {

            entity.revisions.add(
                    toRevisionEntity(
                            entity,
                            report.revisions().get(i)
                    )
            );
        }

        for (int i = existingReviews.size();
             i < report.reviews().size();
             i++) {

            entity.reviews.add(
                    toReviewEntity(
                            entity,
                            report.reviews().get(i)
                    )
            );
        }
    }

    private static <T> void requireUnchangedHistory(
            List<T> existing,
            List<T> incoming
    ) {

        if (incoming.size() < existing.size()
                || !incoming.subList(
                        0,
                        existing.size()
                ).equals(existing)) {

            throw new IllegalStateException(
                    "Lo storico delle schede non puo' essere modificato"
            );
        }
    }

    // Ricostruzione del dominio

    static QuarterlyReport toDomain(
            QuarterlyReportEntity entity
    ) {

        return QuarterlyReport.restore(

                entity.id,
                entity.operatorId,

                new ReportingPeriod(
                        entity.reportYear,
                        entity.reportQuarter
                ),

                entity.status,

                toDomainActivities(
                        entity.activities,
                        entity.id
                ),

                toDomain(entity.statistics),

                entity.accuracyConfirmed,
                entity.note,

                toDomainRevisions(entity),

                toDomainReviews(entity),

                entity.createdAt,
                entity.updatedAt

        );
    }

    // Statistiche aggregate: dominio -> JPA

    private static BeneficiaryStatisticsEmbeddable
    toEmbeddable(BeneficiaryStatistics statistics) {

        var entity =
                new BeneficiaryStatisticsEmbeddable();

        entity.totalDistinctBeneficiaries =
                statistics.totalDistinctBeneficiaries();

        entity.withDisability =
                statistics.withDisability();

        entity.thirdCountryNationals =
                statistics.thirdCountryNationals();

        entity.foreignersAndMinorities =
                statistics.foreignersAndMinorities();

        entity.homeless = statistics.homeless();

        entity.minors = statistics.minors();

        entity.adults18To64 =
                statistics.adults18To64();

        entity.seniors65Plus =
                statistics.seniors65Plus();

        entity.familyUnits =
                statistics.familyUnits();
        entity.women = statistics.women();
        entity.men = statistics.men();
        entity.adults18To29 = statistics.adults18To29();
        entity.adults30To64 = statistics.adults30To64();
        entity.seniorsOver65 = statistics.seniorsOver65();
        var sheet = statistics.sheet();
        if (sheet != null) {
            entity.birthPlace = sheet.birthPlace();
            entity.birthDate = sheet.birthDate();
            entity.fiscalCode = sheet.fiscalCode();
            entity.profession = sheet.profession() == null ? null : sheet.profession().name();
            entity.contract = sheet.contract() == null ? null : sheet.contract().name();
            entity.level = sheet.level() == null ? null : sheet.level().name();
            entity.hourlyCost = sheet.hourlyCost();
            entity.hoursWorked = sheet.hoursWorked();
            entity.publicServiceHouseholds = sheet.publicServiceHouseholds();
            entity.privateServiceHouseholds = sheet.privateServiceHouseholds();
        }

        return entity;
    }

    // Statistiche aggregate: JPA -> dominio

    private static BeneficiaryStatistics toDomain(
            BeneficiaryStatisticsEmbeddable entity
    ) {

        return new BeneficiaryStatistics(

                entity.totalDistinctBeneficiaries,
                entity.withDisability,
                entity.thirdCountryNationals,
                entity.foreignersAndMinorities,
                entity.homeless,
                entity.minors,
                entity.adults18To64,
                entity.seniors65Plus,
                entity.familyUnits,
                entity.women,
                entity.men,
                entity.adults18To29,
                entity.adults30To64,
                entity.seniorsOver65,
                it.picus.reporting.api.OperatorSheet.of(entity.birthPlace, entity.birthDate, entity.fiscalCode,
                        entity.profession == null ? null : it.picus.reporting.api.OperatorSheet.Profession.valueOf(entity.profession),
                        entity.contract == null ? null : it.picus.reporting.api.OperatorSheet.Contract.valueOf(entity.contract),
                        entity.level == null ? null : it.picus.reporting.api.OperatorSheet.Level.valueOf(entity.level),
                        entity.hourlyCost, entity.hoursWorked, entity.publicServiceHouseholds, entity.privateServiceHouseholds)

        );
    }

    // Attivita': dominio -> JPA

    private static List<ReportActivityEmbeddable>
    toEmbeddableActivities(
            List<ReportActivity> activities
    ) {

        List<ReportActivityEmbeddable> result =
                new ArrayList<>();

        for (int i = 0; i < activities.size(); i++) {

            ReportActivity activity =
                    activities.get(i);

            var entity =
                    new ReportActivityEmbeddable();

            entity.activityId = activity.id();
            entity.position = i;
            entity.date = activity.date();

            entity.startTime = activity.startTime();
            entity.endTime = activity.endTime();

            entity.measureId = activity.measureId();

            entity.measureDescription =
                    activity.measureDescription();

            entity.municipality =
                    activity.municipality();

            entity.mode = activity.mode();
            entity.origin = activity.origin();

            entity.organizationId =
                    activity.organizationId();

            entity.requestId =
                    activity.requestId();

            entity.appointmentId =
                    activity.appointmentId();

            entity.beneficiariesCount =
                    activity.beneficiariesCount();

            entity.beneficiaryType =
                    activity.beneficiaryType();

            result.add(entity);
        }

        return result;
    }

    // Attivita': JPA -> dominio

    private static List<ReportActivity>
    toDomainActivities(
            List<ReportActivityEmbeddable> activities,
            UUID reportId
    ) {

        return activities.stream()

                .sorted(
                        Comparator.comparingInt(
                                activity -> activity.position
                        )
                )

                .map(activity -> new ReportActivity(

                        activity.activityId,
                        reportId,
                        activity.date,
                        activity.startTime,
                        activity.endTime,
                        activity.measureId,
                        activity.measureDescription,
                        activity.municipality,
                        activity.mode,
                        activity.origin,
                        activity.organizationId,
                        activity.requestId,
                        activity.appointmentId,
                        activity.beneficiariesCount,
                        activity.beneficiaryType

                ))

                .toList();
    }

    // Revisione: dominio -> JPA

    private static ReportRevisionEntity toRevisionEntity(
            QuarterlyReportEntity parent,
            ReportRevision revision
    ) {

        var entity = new ReportRevisionEntity();

        entity.id = UUID.randomUUID();

        entity.report = parent;

        entity.revisionNumber =
                revision.revisionNumber();

        entity.submittedByOperatorId =
                revision.submittedByOperatorId();

        entity.submittedAt =
                revision.submittedAt();

        entity.activities.addAll(
                toEmbeddableActivities(
                        revision.activities()
                )
        );

        entity.statistics =
                toEmbeddable(revision.statistics());

        entity.accuracyConfirmed =
                revision.accuracyConfirmed();

        entity.note = revision.note();

        return entity;
    }

    // Revisioni: JPA -> dominio

    private static List<ReportRevision>
    toDomainRevisions(
            QuarterlyReportEntity entity
    ) {

        return entity.revisions.stream()

                .sorted(
                        Comparator.comparingInt(
                                revision ->
                                        revision.revisionNumber
                        )
                )

                .map(revision -> new ReportRevision(

                        entity.id,

                        revision.revisionNumber,

                        revision.submittedByOperatorId,

                        revision.submittedAt,

                        toDomainActivities(
                                revision.activities,
                                entity.id
                        ),

                        toDomain(revision.statistics),

                        revision.accuracyConfirmed,

                        revision.note

                ))

                .toList();
    }

    // Verifica: dominio -> JPA

    private static ReportReviewEntity toReviewEntity(
            QuarterlyReportEntity parent,
            ReportReview review
    ) {

        var entity = new ReportReviewEntity();

        entity.id = UUID.randomUUID();

        entity.report = parent;

        entity.revisionNumber =
                review.revisionNumber();

        entity.reviewerUsername =
                review.reviewerUsername();

        entity.reviewedAt = review.reviewedAt();

        entity.outcome = review.outcome();

        entity.correctionReason =
                review.correctionReason();

        return entity;
    }

    // Verifiche: JPA -> dominio

    private static List<ReportReview> toDomainReviews(
            QuarterlyReportEntity entity
    ) {

        return entity.reviews.stream()

                .sorted(
                        Comparator.comparingInt(
                                review ->
                                        review.revisionNumber
                        )
                )

                .map(review -> new ReportReview(

                        entity.id,
                        review.revisionNumber,
                        review.reviewerUsername,
                        review.reviewedAt,
                        review.outcome,
                        review.correctionReason

                ))

                .toList();
    }
}
