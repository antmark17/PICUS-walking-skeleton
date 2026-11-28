package it.picus.requests.api;

public class AppointmentConflictException extends IllegalStateException {
    public AppointmentConflictException(String message) { super(message); }
    public AppointmentConflictException(String message, Throwable cause) { super(message, cause); }
}
