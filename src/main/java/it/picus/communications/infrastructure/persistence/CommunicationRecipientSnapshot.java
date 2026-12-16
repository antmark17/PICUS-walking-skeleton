package it.picus.communications.infrastructure.persistence;

import it.picus.identity.api.ActorRole;
import it.picus.identity.api.CommunicationRecipientDirectory.Recipient;
import jakarta.persistence.*;
import java.util.UUID;

@Embeddable
public class CommunicationRecipientSnapshot {
    @Enumerated(EnumType.STRING) @Column(name = "recipient_role", nullable = false, length = 20) ActorRole role;
    @Column(name = "recipient_id", nullable = false) UUID recipientId;
    @Column(name = "recipient_username", nullable = false, length = 64) String username;
    @Column(name = "recipient_name", nullable = false, length = 512) String displayName;
    protected CommunicationRecipientSnapshot() {}
    CommunicationRecipientSnapshot(Recipient r) {
        role = r.role(); recipientId = r.id(); username = r.username(); displayName = r.displayName();
    }
    Recipient toRecipient() { return new Recipient(role, recipientId, username, displayName); }
}
