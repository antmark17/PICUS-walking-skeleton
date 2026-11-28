package it.picus.requests.infrastructure;

import it.picus.requests.api.RequestEventType;
import it.picus.requests.domain.RequestEvent;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Persistable;

@Entity
@Table(name = "request_events", uniqueConstraints =
        @UniqueConstraint(name = "uk_request_event_order", columnNames = {"request_id", "event_order"}))
public class RequestEventEntity implements Persistable<UUID> {
    @Id private UUID id;
    @Column(name = "request_id", nullable = false, updatable = false) private UUID requestId;
    @Column(name = "event_order", nullable = false, updatable = false) private long sequence;
    @Enumerated(EnumType.STRING) @Column(name = "event_type", nullable = false, length = 40, updatable = false) private RequestEventType type;
    @Column(name = "entity_id", nullable = false, updatable = false) private UUID entityId;
    @Column(name = "actor_username", nullable = false, updatable = false) private String actorUsername;
    @Column(name = "actor_role", nullable = false, length = 32, updatable = false) private String actorRole;
    @Column(name = "occurred_at", nullable = false, updatable = false) private Instant occurredAt;
    @Column(name = "reason_code", length = 64, updatable = false) private String reasonCode;
    protected RequestEventEntity() {}
    @Override public UUID getId() { return id; }
    @Override @Transient public boolean isNew() { return true; }
    RequestEventEntity(RequestEvent event, long sequence) {
        id = event.id(); requestId = event.requestId(); this.sequence = sequence; type = event.type(); entityId = event.entityId();
        actorUsername = event.actorUsername(); actorRole = event.actorRole(); occurredAt = event.occurredAt(); reasonCode = event.reasonCode();
    }
    RequestEvent toDomain() { return new RequestEvent(id, requestId, sequence, type, entityId, actorUsername, actorRole, occurredAt, reasonCode); }
}
