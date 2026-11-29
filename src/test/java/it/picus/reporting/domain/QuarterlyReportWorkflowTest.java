
package it.picus.reporting.domain;

import it.picus.reporting.api.ActivityMode;
import it.picus.reporting.api.ActivityOrigin;
import it.picus.reporting.api.BeneficiaryType;
import it.picus.reporting.api.CorrectionReason;
import it.picus.reporting.api.ReportNote;
import it.picus.reporting.api.ReportStatus;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class QuarterlyReportWorkflowTest {

    private final UUID reportId =
            UUID.randomUUID();

    private final UUID operatorId =
            UUID.randomUUID();

    private final Instant now =
            Instant.parse("2026-11-27T10:00:00Z");

    private final LocalDate today =
            LocalDate.of(2026, 11, 27);

    // TEST 1

    @Test
    void submissionCreatesImmutableRevision() {

        QuarterlyReport draft = createDraft();

        QuarterlyReport submitted =
                draft.submit(
                        true,
                        now.plusSeconds(60)
                );

        assertEquals(
                ReportStatus.INVIATA,
                submitted.status()
        );

        assertTrue(submitted.accuracyConfirmed());

        assertEquals(1, submitted.revisions().size());

        ReportRevision revision =
                submitted.latestSubmittedRevision()
                        .orElseThrow();

        assertEquals(reportId, revision.reportId());

        assertEquals(1, revision.revisionNumber());

        assertEquals(
                operatorId,
                revision.submittedByOperatorId()
        );

        assertEquals(
                now.plusSeconds(60),
                revision.submittedAt()
        );

        assertEquals(
                draft.activities(),
                revision.activities()
        );

        assertEquals(
                draft.statistics(),
                revision.statistics()
        );

        assertEquals(
                ReportNote.DATI_AGGREGATI_DA_REGISTRI,
                revision.note()
        );

        assertTrue(revision.accuracyConfirmed());

        assertTrue(draft.revisions().isEmpty());

        assertThrows(
                UnsupportedOperationException.class,
                () -> submitted.revisions().clear()
        );

        assertThrows(
                UnsupportedOperationException.class,
                () -> revision.activities().clear()
        );
    }

    // TEST 2

    @Test
    void rejectsSubmissionWithoutAccuracyConfirmation() {

        QuarterlyReport draft = createDraft();

        assertThrows(
                IllegalArgumentException.class,
                () -> draft.submit(
                        false,
                        now.plusSeconds(60)
                )
        );

        assertEquals(
                ReportStatus.BOZZA,
                draft.status()
        );

        assertTrue(draft.revisions().isEmpty());
    }

    // TEST 3

    @Test
    void submittedReportCannotBeEdited() {

        QuarterlyReport submitted = submittedReport();

        assertThrows(
                IllegalStateException.class,
                () -> submitted.saveDraft(
                        List.of(),
                        BeneficiaryStatistics.empty(),
                        today,
                        now.plusSeconds(120)
                )
        );
    }

    // TEST 4

    @Test
    void startsReviewOfSubmittedReport() {

        QuarterlyReport submitted = submittedReport();

        QuarterlyReport reviewed =
                submitted.startReview(
                        now.plusSeconds(120)
                );

        assertEquals(
                ReportStatus.IN_VERIFICA,
                reviewed.status()
        );

        assertEquals(
                submitted.revisions(),
                reviewed.revisions()
        );

        assertTrue(reviewed.accuracyConfirmed());
    }

    // TEST 5

    @Test
    void cannotStartReviewOfDraft() {

        QuarterlyReport draft = createDraft();

        assertThrows(
                IllegalStateException.class,
                () -> draft.startReview(
                        now.plusSeconds(60)
                )
        );
    }

    // TEST 6

    @Test
    void correctionRequiresReason() {

        QuarterlyReport reviewed = reportInReview();

        assertThrows(
                IllegalArgumentException.class,
                () -> reviewed.returnForCorrection(
                        "banco",
                        null,
                        now.plusSeconds(180)
                )
        );
    }

    // TEST 7

    @Test
    void correctionPreservesSubmittedSnapshot() {

        QuarterlyReport reviewed = reportInReview();

        QuarterlyReport returned =
                reviewed.returnForCorrection(
                        "banco",
                        CorrectionReason.STATISTICHE_INCOERENTI,
                        now.plusSeconds(180)
                );

        assertEquals(
                ReportStatus.DA_CORREGGERE,
                returned.status()
        );

        assertFalse(returned.accuracyConfirmed());

        assertEquals(1, returned.reviews().size());

        ReportReview decision =
                returned.reviews().getFirst();

        assertEquals(reportId, decision.reportId());

        assertEquals(1, decision.revisionNumber());

        assertEquals(
                "banco",
                decision.reviewerUsername()
        );

        assertEquals(
                CorrectionReason.STATISTICHE_INCOERENTI,
                decision.correctionReason()
        );

        assertEquals(
                ReportStatus.DA_CORREGGERE,
                decision.outcome()
        );

        assertEquals(
                now.plusSeconds(180),
                decision.reviewedAt()
        );

        var correctedStatistics =
                new BeneficiaryStatistics(
                        8, 1, 2, 3, 0,
                        null, null, null, null
                );

        QuarterlyReport corrected =
                returned.saveDraft(
                        returned.activities(),
                        correctedStatistics,
                        ReportNote.DATI_AGGREGATI_DA_RIEPILOGHI,
                        today,
                        now.plusSeconds(240)
                );

        assertEquals(
                ReportStatus.DA_CORREGGERE,
                corrected.status()
        );

        assertEquals(
                8,
                corrected.statistics()
                        .totalDistinctBeneficiaries()
        );

        ReportRevision snapshot =
                corrected.latestSubmittedRevision()
                        .orElseThrow();

        assertEquals(
                5,
                snapshot.statistics()
                        .totalDistinctBeneficiaries()
        );

        assertEquals(
                ReportNote.DATI_AGGREGATI_DA_REGISTRI,
                snapshot.note()
        );

        assertThrows(
                UnsupportedOperationException.class,
                () -> corrected.reviews().clear()
        );
    }

    // TEST 8

    @Test
    void resubmissionCreatesSecondRevision() {

        QuarterlyReport returned =
                reportInReview()
                        .returnForCorrection(
                                "banco",
                                CorrectionReason.STATISTICHE_INCOERENTI,
                                now.plusSeconds(180)
                        );

        var correctedStatistics =
                new BeneficiaryStatistics(
                        8, 1, 2, 3, 0,
                        null, null, null, null
                );

        QuarterlyReport corrected =
                returned.saveDraft(
                        returned.activities(),
                        correctedStatistics,
                        today,
                        now.plusSeconds(240)
                );

        assertThrows(
                IllegalArgumentException.class,
                () -> corrected.submit(
                        false,
                        now.plusSeconds(300)
                )
        );

        QuarterlyReport resubmitted =
                corrected.submit(
                        true,
                        now.plusSeconds(300)
                );

        assertEquals(
                ReportStatus.INVIATA,
                resubmitted.status()
        );

        assertEquals(
                2,
                resubmitted.revisions().size()
        );

        assertEquals(
                1,
                resubmitted.reviews().size()
        );

        ReportRevision first =
                resubmitted.revisions().getFirst();

        ReportRevision second =
                resubmitted.revisions().getLast();

        assertEquals(1, first.revisionNumber());

        assertEquals(2, second.revisionNumber());

        assertEquals(
                5,
                first.statistics()
                        .totalDistinctBeneficiaries()
        );

        assertEquals(
                8,
                second.statistics()
                        .totalDistinctBeneficiaries()
        );

        assertEquals(
                second,
                resubmitted.latestSubmittedRevision()
                        .orElseThrow()
        );
    }

    // TEST 9

    @Test
    void verifiedReportIsPermanentlyLocked() {

        QuarterlyReport verified =
                reportInReview().verify(
                        "banco",
                        now.plusSeconds(180)
                );

        assertEquals(
                ReportStatus.VERIFICATA,
                verified.status()
        );

        assertTrue(verified.accuracyConfirmed());

        assertEquals(1, verified.reviews().size());

        ReportReview decision =
                verified.reviews().getFirst();

        assertEquals(
                ReportStatus.VERIFICATA,
                decision.outcome()
        );

        assertNull(decision.correctionReason());

        assertThrows(
                IllegalStateException.class,
                () -> verified.saveDraft(
                        List.of(),
                        BeneficiaryStatistics.empty(),
                        today,
                        now.plusSeconds(240)
                )
        );

        assertThrows(
                IllegalStateException.class,
                () -> verified.submit(
                        true,
                        now.plusSeconds(240)
                )
        );

        assertThrows(
                IllegalStateException.class,
                () -> verified.returnForCorrection(
                        "banco",
                        CorrectionReason.ATTIVITA_INCOMPLETE,
                        now.plusSeconds(240)
                )
        );

        assertThrows(
                IllegalStateException.class,
                () -> verified.startReview(
                        now.plusSeconds(240)
                )
        );
    }

    // TEST 10

    @Test
    void rejectsInvalidStateTransitions() {

        QuarterlyReport submitted = submittedReport();

        assertThrows(
                IllegalStateException.class,
                () -> submitted.submit(
                        true,
                        now.plusSeconds(120)
                )
        );

        assertThrows(
                IllegalStateException.class,
                () -> submitted.verify(
                        "banco",
                        now.plusSeconds(120)
                )
        );

        assertThrows(
                IllegalStateException.class,
                () -> submitted.returnForCorrection(
                        "banco",
                        CorrectionReason.ATTIVITA_INCOMPLETE,
                        now.plusSeconds(120)
                )
        );

        QuarterlyReport reviewed = reportInReview();

        assertThrows(
                IllegalStateException.class,
                () -> reviewed.startReview(
                        now.plusSeconds(180)
                )
        );

        assertThrows(
                IllegalStateException.class,
                () -> reviewed.saveDraft(
                        List.of(),
                        BeneficiaryStatistics.empty(),
                        today,
                        now.plusSeconds(180)
                )
        );
    }

    // TEST 11

    @Test
    void rejectsTransitionWithOlderTimestamp() {

        QuarterlyReport submitted = submittedReport();

        assertThrows(
                IllegalArgumentException.class,
                () -> submitted.startReview(now)
        );

        QuarterlyReport reviewed = reportInReview();

        assertThrows(
                IllegalArgumentException.class,
                () -> reviewed.verify("banco", now)
        );
    }

    // TEST 12

    @Test
    void permitsExplicitZeroActivityReport() {

        QuarterlyReport empty =
                QuarterlyReport.createDraft(
                        reportId,
                        operatorId,
                        new ReportingPeriod(2026, 4),
                        now
                );

        QuarterlyReport submitted =
                empty.submit(
                        true,
                        now.plusSeconds(60)
                );

        assertEquals(
                ReportStatus.INVIATA,
                submitted.status()
        );

        assertTrue(
                submitted.latestSubmittedRevision()
                        .orElseThrow()
                        .activities()
                        .isEmpty()
        );

        assertEquals(
                0,
                submitted.statistics()
                        .totalDistinctBeneficiaries()
        );
    }

    // Metodi di supporto

    private QuarterlyReport createDraft() {

        QuarterlyReport draft =
                QuarterlyReport.createDraft(
                        reportId,
                        operatorId,
                        new ReportingPeriod(2026, 4),
                        now
                );

        var statistics = new BeneficiaryStatistics(
                5, 1, 2, 2, 0,
                null, null, null, null
        );

        return draft.saveDraft(
                List.of(createActivity()),
                statistics,
                ReportNote.DATI_AGGREGATI_DA_REGISTRI,
                today,
                now
        );
    }

    private QuarterlyReport submittedReport() {

        return createDraft().submit(
                true,
                now.plusSeconds(60)
        );
    }

    private QuarterlyReport reportInReview() {

        return submittedReport().startReview(
                now.plusSeconds(120)
        );
    }

    private ReportActivity createActivity() {

        return new ReportActivity(

                UUID.randomUUID(),
                reportId,
                LocalDate.of(2026, 11, 10),
                LocalTime.of(9, 0),
                LocalTime.of(10, 0),
                UUID.randomUUID(),
                "Misura dimostrativa",
                "Napoli",
                ActivityMode.IN_PERSON,
                ActivityOrigin.DIRECT,
                null,
                null,
                null,
                5,
                BeneficiaryType.INDIVIDUAL

        );
    }
}
