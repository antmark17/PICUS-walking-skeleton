package it.picus.identity.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Internal read port. No credential material is exposed. The calling use case authorizes access. */
public interface CommunicationRecipientDirectory {
    record Recipient(ActorRole role, UUID id, String username, String displayName) {}
    List<Recipient> listEligible(ActorRole role);
    Optional<Recipient> findEligible(ActorRole role, UUID id);
}
