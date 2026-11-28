package it.picus.providers.api;

public class ProviderOfferConflictException extends IllegalStateException {
    public ProviderOfferConflictException(String message) { super(message); }
    public ProviderOfferConflictException(String message, Throwable cause) { super(message, cause); }
}
