package it.picus.requests.application;

import it.picus.matching.api.ProposalRecipient;

/** Adattamento isolato al contratto identita G1, estendibile agli operatori quando disponibile. */
public interface CurrentProposalRecipientProvider {
    ProposalRecipient currentRecipient();
}
