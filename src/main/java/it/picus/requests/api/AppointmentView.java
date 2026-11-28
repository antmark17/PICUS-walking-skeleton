package it.picus.requests.api;

import it.picus.matching.api.ProviderKey;
import it.picus.matching.api.ProposalRecipient;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Dati operativi per Banco o erogatore assegnato; non usato per l'OPT richiedente. */
public record AppointmentView(UUID id, UUID requestId, UUID acceptedProposalId, ProviderKey provider,
        ProposalRecipient recipient, UUID measureId, String measureName, AppointmentDetails details,
        Optional<String> municipalityName, String zoneId, AppointmentStatus status, long version,
        Optional<UUID> predecessorId, Instant createdAt, Optional<Instant> confirmedAt, Optional<Instant> publishedAt,
        Optional<AppointmentClosureView> closure) {}
