package it.picus.communications.infrastructure.persistence;

import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "communication_attachments", indexes = @Index(name = "idx_communication_attachment_message", columnList = "message_id"))
public class CommunicationAttachmentEntity {
    @Id UUID id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "message_id", nullable = false, updatable = false) CommunicationMessageEntity message;
    @Column(nullable = false, length = 120) String filename;
    @Column(name = "byte_count", nullable = false) long size;
    @Lob @Column(name = "file_content", nullable = false) byte[] content;
    protected CommunicationAttachmentEntity() {}
}
