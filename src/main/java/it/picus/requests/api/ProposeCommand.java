package it.picus.requests.api;

import java.util.UUID;

/** Il client seleziona l'offerta; destinatario, provider e stato sono risolti lato server. */
public record ProposeCommand(UUID offerId, long expectedOfferVersion, long expectedCycle,
        ProposalSelectionReason selectionReason, boolean incompleteSearchAcknowledged) {}
