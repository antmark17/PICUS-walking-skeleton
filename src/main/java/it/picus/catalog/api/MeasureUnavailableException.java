package it.picus.catalog.api;

/** Errore di selezione, gestibile come errore del form da G3. */
public class MeasureUnavailableException extends IllegalArgumentException {
    public MeasureUnavailableException() {
        super("Seleziona una misura valida e attiva");
    }
}
