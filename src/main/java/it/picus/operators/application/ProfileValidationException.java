package it.picus.operators.application;

/** Dato del profilo mancante o non valido: il messaggio e mostrabile al Banco. */
public class ProfileValidationException extends IllegalArgumentException {
    public ProfileValidationException(String message) {
        super(message);
    }
}
