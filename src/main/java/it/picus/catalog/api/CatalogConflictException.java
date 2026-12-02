package it.picus.catalog.api;

/** Nome gia utilizzato o aggiornamento concorrente: feedback di conflitto. */
public class CatalogConflictException extends IllegalStateException {
    public CatalogConflictException(String message) {
        super(message);
    }

    public CatalogConflictException(String message, Throwable cause) {
        super(message, cause);
    }
}
