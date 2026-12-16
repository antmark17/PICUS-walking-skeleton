package it.picus.requests.infrastructure;

import it.picus.matching.api.*;
import it.picus.providers.api.DeliveryMode;
import it.picus.requests.api.*;
import it.picus.requests.domain.Appointment;
import it.picus.requests.domain.AppointmentClosure;
import jakarta.persistence.*;
import java.time.*;
import java.util.UUID;
import org.hibernate.annotations.Check;

@Entity
@Table(name = "appointments", uniqueConstraints = @UniqueConstraint(name = "uk_appointment_active_request", columnNames = "active_request_id"),
        indexes = {@Index(name = "ix_appointment_provider_start", columnList = "provider_kind,provider_id,starts_at"),
                @Index(name = "ix_appointment_provider_date", columnList = "provider_id,appointment_date,status"),
                @Index(name = "ix_appointment_request", columnList = "request_id")})
@Check(constraints = "((status in ('PENDING_CONFIRMATION','CONFIRMED','PUBLISHED')) and active_request_id is not null and active_request_id=request_id) "
        + "or ((status in ('PERFORMED','CANCELLED','SUPERSEDED')) and active_request_id is null)")
public class AppointmentEntity {
    @Id private UUID id;
    @Column(name = "request_id", nullable = false) private UUID requestId;
    @Column(name = "requesting_opt_id", nullable = false) private UUID requestingOptId;
    @Column(name = "accepted_proposal_id", nullable = false) private UUID acceptedProposalId;
    @Enumerated(EnumType.STRING) @Column(name = "provider_kind", nullable = false, length = 32) private ProviderKind providerKind;
    @Column(name = "provider_id", nullable = false) private UUID providerId;
    @Enumerated(EnumType.STRING) @Column(name = "recipient_type", nullable = false, length = 32) private ProposalRecipient.Type recipientType;
    @Column(name = "recipient_id", nullable = false) private UUID recipientId;
    @Column(name = "measure_id", nullable = false) private UUID measureId;
    @Column(name = "measure_name", nullable = false) private String measureName;
    @Column(name = "offer_id", nullable = false) private UUID offerId;
    @Column(name = "availability_offer_version", nullable = false) private long availabilityOfferVersion;
    @Column(name = "appointment_date", nullable = false) private LocalDate date;
    @Column(name = "start_time", nullable = false) private LocalTime startTime;
    @Column(name = "end_time") private LocalTime endTime;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 16) private DeliveryMode mode;
    @Column(name = "municipality_code", nullable = false, length = 32) private String municipalityCode;
    @Column(name = "municipality_name", length = 120) private String municipalityName;
    @Column(nullable = false) private String venue;
    @Column(name = "latitude") private Double latitude;
    @Column(name = "longitude") private Double longitude;
    @Column(name = "position_approximate") private Boolean positionApproximate;
    @Column(name = "contact_name", nullable = false, length = 120) private String contactName;
    @Column(name = "contact_phone", nullable = false, length = 32) private String contactPhone;
    @Column(name = "video_url", nullable = false, length = 2048) private String videoUrl;
    @Column(name = "zone_id", nullable = false, length = 64) private String zoneId;
    @Column(name = "starts_at", nullable = false) private Instant startsAt;
    @Column(name = "ends_at") private Instant endsAt;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32) private AppointmentStatus status;
    @Column(name = "active_request_id") private UUID activeRequestId;
    @Column(name = "predecessor_id") private UUID predecessorId;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "confirmed_at") private Instant confirmedAt;
    @Column(name = "published_at") private Instant publishedAt;
    @Column(name = "closed_at") private Instant closedAt;
    @Column(name = "closed_by") private String closedBy;
    @Enumerated(EnumType.STRING) @Column(name = "closure_reason", length = 32) private LifecycleReason closureReason;
    @Version private Long version;
    protected AppointmentEntity() {}
    static AppointmentEntity from(Appointment value) {
        var entity = new AppointmentEntity();
        entity.id = value.id(); entity.requestId = value.requestId(); entity.requestingOptId = value.requestingOptId();
        entity.acceptedProposalId = value.acceptedProposalId(); entity.providerKind = value.provider().kind(); entity.providerId = value.provider().id();
        entity.recipientType = value.recipient().type(); entity.recipientId = value.recipient().id(); entity.measureId = value.measureId();
        entity.measureName = value.measureName(); entity.offerId = value.offerId(); entity.availabilityOfferVersion = value.availabilityOfferVersion();
        var details = value.details(); entity.date = details.date(); entity.startTime = details.startTime(); entity.endTime = details.endTime();
        entity.mode = details.mode(); entity.municipalityCode = details.municipalityCode(); entity.municipalityName = value.municipalityName();
        entity.venue = details.venue(); entity.contactName = details.contactName(); entity.contactPhone = details.contactPhone(); entity.videoUrl = details.videoUrl();
        if (details.position() != null) {
            entity.latitude = details.position().latitude(); entity.longitude = details.position().longitude();
            entity.positionApproximate = details.position().approximate();
        }
        entity.zoneId = value.zoneId(); entity.startsAt = value.startAt(); entity.endsAt = value.endAt().orElse(null);
        entity.status = value.status(); entity.activeRequestId = value.active() ? value.requestId() : null; entity.predecessorId = value.predecessorId();
        entity.createdAt = value.createdAt(); entity.confirmedAt = value.confirmedAt(); entity.publishedAt = value.publishedAt(); entity.version = value.version();
        if (value.closure() != null) {
            entity.closedAt = value.closure().recordedAt(); entity.closedBy = value.closure().recordedBy(); entity.closureReason = value.closure().reason();
        }
        return entity;
    }
    Appointment toDomain() {
        return new Appointment(id, requestId, requestingOptId, acceptedProposalId, new ProviderKey(providerKind, providerId),
                new ProposalRecipient(recipientType, recipientId), measureId, measureName, offerId, availabilityOfferVersion,
                new AppointmentDetails(date, startTime, endTime, mode, municipalityCode, venue, contactName, contactPhone, videoUrl,
                        latitude == null || longitude == null ? null
                                : new AppointmentPosition(latitude, longitude, Boolean.TRUE.equals(positionApproximate))),
                municipalityName, zoneId, status, predecessorId, createdAt, confirmedAt, publishedAt, version,
                closedAt == null ? null : new AppointmentClosure(closedAt, closedBy, closureReason));
    }
}
