package it.picus.reporting.infrastructure.persistence;

import it.picus.reporting.api.ReportNote;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(
        name = "report_revisions",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_report_revision_number",
                        columnNames = {
                                "report_id",
                                "revision_number"
                        }
                )
        }
)
public class ReportRevisionEntity {

    @Id
    @Column(nullable = false, updatable = false)
    UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "report_id", nullable = false, updatable = false)
    QuarterlyReportEntity report;

    @Column(name = "revision_number", nullable = false, updatable = false)
    int revisionNumber;

    @Column(
            name = "submitted_by_operator_id",
            nullable = false,
            updatable = false
    )
    UUID submittedByOperatorId;

    @Column(name = "submitted_at", nullable = false, updatable = false)
    Instant submittedAt;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "report_revision_activities",
            joinColumns = @JoinColumn(
                    name = "revision_id",
                    nullable = false
            ),
            uniqueConstraints = {
                    @UniqueConstraint(
                            name = "uk_revision_activity",
                            columnNames = {
                                    "revision_id",
                                    "activity_id"
                            }
                    ),
                    @UniqueConstraint(
                            name = "uk_revision_appointment",
                            columnNames = {
                                    "revision_id",
                                    "appointment_id"
                            }
                    )
            }
    )
    @AttributeOverride(
        name = "endTime",
        column = @Column(
                name = "end_time",
                nullable = false
        )
    )List<ReportActivityEmbeddable> activities = new ArrayList<>();

    @Embedded
    BeneficiaryStatisticsEmbeddable statistics;

    @Column(name = "accuracy_confirmed", nullable = false)
    boolean accuracyConfirmed;

    @Enumerated(EnumType.STRING)
    @Column(name = "report_note")
    ReportNote note;

    protected ReportRevisionEntity() {
    }
}
