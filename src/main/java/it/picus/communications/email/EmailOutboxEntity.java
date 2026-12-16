package it.picus.communications.email;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/** Messaggio da consegnare: scritto con l'operazione che lo genera, spedito dopo. */
@Entity
@Table(name = "email_outbox", indexes = @Index(name = "ix_outbox_due", columnList = "sent_at,next_attempt_at"))
public class EmailOutboxEntity {
    @Id UUID id;
    @Column(nullable = false, length = 254) String recipient;
    @Column(nullable = false, length = 200) String subject;
    @Column(nullable = false, length = 2000) String body;
    @Column(name = "created_at", nullable = false) Instant createdAt;
    @Column(nullable = false) int attempts;
    @Column(name = "next_attempt_at", nullable = false) Instant nextAttemptAt;
    @Column(name = "sent_at") Instant sentAt;
    @Column(name = "last_error", length = 200) String lastError;

    protected EmailOutboxEntity() {}

    EmailOutboxEntity(String recipient, String subject, String body, Instant now) {
        this.id = UUID.randomUUID();
        this.recipient = recipient;
        this.subject = subject;
        this.body = body;
        this.createdAt = now;
        this.nextAttemptAt = now;
    }
}
