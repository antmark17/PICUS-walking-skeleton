package it.picus.requests.api;

public class AppointmentNotFoundException extends RuntimeException {
    public AppointmentNotFoundException() { super("Appuntamento non trovato"); }
}
