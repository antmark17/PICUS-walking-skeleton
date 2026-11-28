package it.picus.requests.domain;

/** Gli stati terminali non consentono riapertura o nuove assegnazioni. */
public enum RequestStatus {
    DA_VALUTARE, IN_ELABORAZIONE, COMPLETATA, ANNULLATA, RIFIUTATA;

    public boolean terminal() { return this == COMPLETATA || this == ANNULLATA || this == RIFIUTATA; }
}
