package it.picus.requests.infrastructure;

import it.picus.matching.api.ProposalRecipient;
import it.picus.requests.api.*;
import it.picus.requests.domain.AppointmentChangeRequest;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "appointment_change_requests", indexes = @Index(name = "ix_change_request_status", columnList = "request_id,status"))
public class AppointmentChangeEntity {
    @Id private UUID id;
    @Column(name = "request_id", nullable = false) private UUID requestId;
    @Column(name = "appointment_id", nullable = false) private UUID appointmentId;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 32) private AppointmentChangeType type;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 40) private AppointmentChangeReason reason;
    @Enumerated(EnumType.STRING) @Column(nullable = false, length = 16) private AppointmentChangeStatus status;
    @Enumerated(EnumType.STRING) @Column(name = "author_type", length = 32) private ProposalRecipient.Type authorType;
    @Column(name = "author_id") private UUID authorId;
    @Column(name = "author_username", nullable = false) private String authorUsername;
    @Column(name = "created_at", nullable = false) private Instant createdAt;
    @Column(name = "decided_at") private Instant decidedAt;
    @Enumerated(EnumType.STRING) @Column(name = "decision_reason", length = 32) private ChangeDecisionReason decisionReason;
    @Version private Long version;
    protected AppointmentChangeEntity() {}
    static AppointmentChangeEntity from(AppointmentChangeRequest value) {
        var entity = new AppointmentChangeEntity();
        entity.id = value.id(); entity.requestId = value.requestId(); entity.appointmentId = value.appointmentId();
        entity.type = value.type(); entity.reason = value.reason(); entity.status = value.status();
        entity.authorType = value.authorRecipient() == null ? null : value.authorRecipient().type();
        entity.authorId = value.authorRecipient() == null ? null : value.authorRecipient().id();
        entity.authorUsername = value.authorUsername(); entity.createdAt = value.createdAt(); entity.decidedAt = value.decidedAt();
        entity.decisionReason = value.decisionReason(); entity.version = value.version();
        return entity;
    }
    AppointmentChangeRequest toDomain() {
        return new AppointmentChangeRequest(id, requestId, appointmentId, type, reason, status,
                authorType == null ? null : new ProposalRecipient(authorType, authorId), authorUsername, createdAt, decidedAt, decisionReason, version);
    }
}
