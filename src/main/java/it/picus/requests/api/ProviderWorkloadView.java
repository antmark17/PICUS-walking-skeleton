package it.picus.requests.api;

import it.picus.matching.api.ProposalRecipient;
import java.time.Instant;
import java.util.OptionalLong;

/** Conteggio corrente degli appuntamenti attivi, non ricostruzione storica o totale rendicontato. */
public record ProviderWorkloadView(ProposalRecipient recipient, Instant calculatedAt, OptionalLong activeAppointments) {}
