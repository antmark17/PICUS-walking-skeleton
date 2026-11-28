package it.picus.providers.api;

/** Anche per un identificativo di un'altra OPT, senza divulgarne i dettagli. */
public class ProviderOfferNotFoundException extends RuntimeException {
    public ProviderOfferNotFoundException() { super("Offerta non trovata"); }
}
