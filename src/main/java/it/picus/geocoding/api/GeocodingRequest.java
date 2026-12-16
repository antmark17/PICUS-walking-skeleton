package it.picus.geocoding.api;

/**
 * The only data ever sent to the provider: municipality, province, street and house number of an organisation.
 *
 * @param housenumber e.g. {@code 12} or {@code 12A}; {@code null} when unknown or "senza numero civico"
 */
public record GeocodingRequest(String municipality, String provinceCode, String provinceName, String street, String housenumber) {}
