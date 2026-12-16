package it.picus.communications.infrastructure.persistence;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "communication_messages")
public class CommunicationMessageEntity {
    @Id UUID id;
    @Column(nullable = false, length = 200) String subject;
    @Column(name = "message_body", nullable = false, length = 10000) String body;
    @Column(nullable = false, length = 64) String sender;
    @Column(name = "sent_at", nullable = false) Instant sentAt;
    @Column(name = "target_label", nullable = false, length = 160) String targetLabel;
    @ElementCollection
    @CollectionTable(name = "communication_recipients", joinColumns = @JoinColumn(name = "message_id"),
        uniqueConstraints = @UniqueConstraint(columnNames = {"message_id", "recipient_role", "recipient_id"}),
        indexes = @Index(name = "idx_communication_inbox", columnList = "recipient_role, recipient_id, recipient_username"))
    List<CommunicationRecipientSnapshot> recipients = new ArrayList<>();
    protected CommunicationMessageEntity() {}
}
