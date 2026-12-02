package it.picus.requests.api;

import it.picus.matching.api.ProviderKey;
import it.picus.matching.api.ProposalRecipient;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public record ProposalView(UUID id, UUID requestId, long cycle, UUID offerId, long offerVersion,
        ProviderKey provider, ProposalRecipient recipient, ProposalStatus status, long version,
        Instant createdAt, Optional<Instant> answeredAt, Optional<Instant> endedAt, Optional<ProposalReason> reason) {}
