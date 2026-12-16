package it.picus.geocoding.api;

import it.picus.anncsu.api.AddressResolution;
import java.time.Instant;

/**
 * Final answer for a registry: where the address is, who says so, and how far it can be trusted.
 *
 * @param exact true only for building-level positions of {@link Reliability#HIGH} (ANNCSU 1-4, Geoapify high confidence)
 * @param fallback diagnostic outcome of the Geoapify call, or {@code null} when it was not consulted
 */
public record LocatedAddress(
        LocationStatus status,
        LocationSource source,
        Coordinates coordinates,
        GeocodeLevel level,
        Reliability reliability,
        boolean exact,
        Double confidence,
        Instant geocodedAt,
        AddressResolution anncsu,
        GeocodingResult fallback,
        String message) {}
