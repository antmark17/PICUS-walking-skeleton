package it.picus.territory.api;

public class TerritoryConflictException extends IllegalStateException {
    public TerritoryConflictException(String message) { super(message); }
    public TerritoryConflictException(String message, Throwable cause) { super(message, cause); }
}
