package it.picus.requests.api;

import it.picus.matching.api.ProposalRecipient;
import java.util.UUID;

/** Evento interno, emesso nella stessa transazione della proposta. */
public record ProposalSubmitted(UUID proposalId, ProposalRecipient recipient, String measureName) {}
