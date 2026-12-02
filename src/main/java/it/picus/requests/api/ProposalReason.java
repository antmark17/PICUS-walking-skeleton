package it.picus.requests.api;

/** Motivi codificati: nessuna nota libera sugli assistiti. */
public enum ProposalReason {
    PROVIDER_UNAVAILABLE, SCHEDULE_NOT_COMPATIBLE, CANNOT_TAKE_ASSIGNMENT,
    NO_RESPONSE, OFFER_CHANGED, BANCO_REASSESSMENT, AVAILABILITY_RECHECK, REQUEST_COMPLETED, REQUEST_CANCELLED, NO_SHOW
}
