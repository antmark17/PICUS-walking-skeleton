package it.picus.reporting.infrastructure.persistence;

import it.picus.reporting.api.ActivityMode;
import it.picus.reporting.api.ActivityOrigin;
import it.picus.reporting.api.BeneficiaryType;

import jakarta.persistence.*;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

@Embeddable
public class ReportActivityEmbeddable {

    @Column(name = "activity_id", nullable = false)
    UUID activityId;

    @Column(name = "activity_position", nullable = false)
    int position;

    @Column(name = "activity_date", nullable = false)
    LocalDate date;

    @Column(name = "start_time", nullable = false)
    LocalTime startTime;

    @Column(name = "end_time", nullable = false)
    LocalTime endTime;

    @Column(name = "measure_id", nullable = false)
    UUID measureId;

    @Column(name = "measure_description", nullable = false)
    String measureDescription;

    @Column(name = "municipality")
    String municipality;

    @Enumerated(EnumType.STRING)
    @Column(name = "activity_mode", nullable = false)
    ActivityMode mode;

    @Enumerated(EnumType.STRING)
    @Column(name = "activity_origin", nullable = false)
    ActivityOrigin origin;

    @Column(name = "organization_id")
    UUID organizationId;

    @Column(name = "request_id")
    UUID requestId;

    @Column(name = "appointment_id")
    UUID appointmentId;

    @Column(name = "beneficiaries_count", nullable = false)
    int beneficiariesCount;

    @Enumerated(EnumType.STRING)
    @Column(name = "beneficiary_type", nullable = false)
    BeneficiaryType beneficiaryType;

    protected ReportActivityEmbeddable() {
    }
}
