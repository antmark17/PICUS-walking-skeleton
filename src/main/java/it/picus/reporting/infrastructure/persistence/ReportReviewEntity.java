package it.picus.reporting.infrastructure.persistence;

import it.picus.reporting.api.CorrectionReason;
import it.picus.reporting.api.ReportStatus;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "report_reviews",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_review_report_revision",
                        columnNames = {
                                "report_id",
                                "revision_number"
                        }
                )
        }
)
public class ReportReviewEntity {

    @Id
    @Column(nullable = false, updatable = false)
    UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "report_id", nullable = false, updatable = false)
    QuarterlyReportEntity report;

    @Column(name = "revision_number", nullable = false, updatable = false)
    int revisionNumber;

    @Column(name = "reviewer_username", nullable = false, updatable = false)
    String reviewerUsername;

    @Column(name = "reviewed_at", nullable = false, updatable = false)
    Instant reviewedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    ReportStatus outcome;

    @Enumerated(EnumType.STRING)
    @Column(name = "correction_reason", updatable = false)
    CorrectionReason correctionReason;

    protected ReportReviewEntity() {
    }
}
