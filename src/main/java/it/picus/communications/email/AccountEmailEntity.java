package it.picus.communications.email;

import it.picus.identity.api.ActorRole;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/** Indirizzo di un account: la chiave e l'organizzazione o l'operatore titolare. */
@Entity
@Table(name = "account_emails", indexes = @Index(name = "ix_account_email_token", columnList = "token_hash"))
public class AccountEmailEntity {
    @Id @Column(name = "owner_id") UUID ownerId;
    @Enumerated(EnumType.STRING) @Column(name = "owner_role", nullable = false, length = 16) ActorRole role;
    @Column(nullable = false, length = 254) String address;
    @Column(name = "verified_at") Instant verifiedAt;
    @Column(name = "token_hash", length = 64) String tokenHash;
    @Column(name = "token_expires_at") Instant tokenExpiresAt;
    @Column(name = "token_issued_at") Instant tokenIssuedAt;
    @Column(name = "notify_communications", nullable = false) boolean notifyCommunications = true;
    @Column(name = "notify_proposals", nullable = false) boolean notifyProposals = true;
    @Version Long version;

    protected AccountEmailEntity() {}

    AccountEmailEntity(UUID ownerId, ActorRole role) {
        this.ownerId = ownerId;
        this.role = role;
    }
}
