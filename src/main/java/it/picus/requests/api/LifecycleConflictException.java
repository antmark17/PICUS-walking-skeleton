package it.picus.requests.api;

public class LifecycleConflictException extends IllegalStateException {
    public LifecycleConflictException(String message) { super(message); }
    public LifecycleConflictException(String message, Throwable cause) { super(message, cause); }
}
