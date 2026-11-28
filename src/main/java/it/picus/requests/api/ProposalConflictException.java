package it.picus.requests.api;

public class ProposalConflictException extends IllegalStateException {
    public ProposalConflictException(String message) { super(message); }
    public ProposalConflictException(String message, Throwable cause) { super(message, cause); }
}
