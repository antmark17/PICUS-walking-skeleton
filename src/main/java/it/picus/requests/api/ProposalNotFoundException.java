package it.picus.requests.api;

public class ProposalNotFoundException extends RuntimeException {
    public ProposalNotFoundException() { super("Proposta non trovata"); }
}
