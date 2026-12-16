package it.picus.geocoding.api;

public enum LocationStatus {
    /** Address-level (building) position with at least medium reliability. */
    LOCATED,
    /** Only a street- or municipality-level (or low-reliability) position: never present it as the exact address. */
    LOCATED_APPROXIMATE,
    /** Ambiguous input: the user must pick among the candidates of {@code anncsu}. */
    NEEDS_CONFIRMATION,
    NOT_LOCATED
}
