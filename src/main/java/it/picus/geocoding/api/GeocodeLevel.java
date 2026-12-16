package it.picus.geocoding.api;

/** What a geocoded position designates. Only {@link #BUILDING} designates the address itself. */
public enum GeocodeLevel {
    BUILDING, STREET, MUNICIPALITY
}
