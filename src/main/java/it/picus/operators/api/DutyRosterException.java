package it.picus.operators.api;

/** Intervallo non valido o non piu aggiornato: il messaggio e mostrabile all'operatore. */
public class DutyRosterException extends RuntimeException {
    public DutyRosterException(String message) {
        super(message);
    }
}
