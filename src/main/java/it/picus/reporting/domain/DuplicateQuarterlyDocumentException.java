package it.picus.reporting.domain;

/** Replacement policy is not yet approved: no destructive overwrite. */
public class DuplicateQuarterlyDocumentException extends RuntimeException {
    public DuplicateQuarterlyDocumentException() { super("Documento gia ricevuto per operatore e trimestre"); }
}
