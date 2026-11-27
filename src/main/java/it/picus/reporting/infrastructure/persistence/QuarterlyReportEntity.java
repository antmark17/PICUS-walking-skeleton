package it.picus.reporting.infrastructure.persistence;

import it.picus.reporting.api.ReportNote;
import it.picus.reporting.api.ReportStatus;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(
        name = "quarterly_reports",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_report_operator_period",
                        columnNames = {
                                "operator_id",
                                "report_year",
                                "report_quarter"
                        }
                )
        }
)
public class QuarterlyReportEntity {

    @Id
    @Column(nullable = false, updatable = false)
    UUID id;

    @Column(name = "operator_id", nullable = false, updatable = false)
    UUID operatorId;

    @Column(name = "report_year", nullable = false, updatable = false)
    int reportYear;

    @Column(name = "report_quarter", nullable = false, updatable = false)
    int reportQuarter;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    ReportStatus status;

    @Embedded
    BeneficiaryStatisticsEmbeddable statistics;

    @Column(name = "accuracy_confirmed", nullable = false)
    boolean accuracyConfirmed;

    @Enumerated(EnumType.STRING)
    @Column(name = "report_note")
    ReportNote note;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
            name = "report_activities",
            joinColumns = @JoinColumn(
                    name = "report_id",
                    nullable = false
            ),
            uniqueConstraints = {
                    @UniqueConstraint(
                            name = "uk_report_activity",
                            columnNames = {
                                    "report_id",
                                    "activity_id"
                            }
                    ),
                    @UniqueConstraint(
                            name = "uk_report_appointment",
                            columnNames = {
                                    "report_id",
                                    "appointment_id"
                            }
                    )
            }
    )
    List<ReportActivityEmbeddable> activities = new ArrayList<>();

    @OneToMany(
            mappedBy = "report",
            cascade = CascadeType.PERSIST,
            fetch = FetchType.LAZY
    )
    List<ReportRevisionEntity> revisions = new ArrayList<>();

    @OneToMany(
            mappedBy = "report",
            cascade = CascadeType.PERSIST,
            fetch = FetchType.LAZY
    )
    List<ReportReviewEntity> reviews = new ArrayList<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    Instant updatedAt;

    @Column(name = "write_sequence", nullable = false)
    long writeSequence;

    @Version
    @Column(nullable = false)
    Long version;

    protected QuarterlyReportEntity() {
    }
}
