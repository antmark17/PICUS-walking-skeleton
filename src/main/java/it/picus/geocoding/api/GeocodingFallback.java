package it.picus.geocoding.api;

/** Secondary geocoder, to be consulted only when ANNCSU has no usable coordinates. Never throws. */
public interface GeocodingFallback {
    /** @return true when a provider key is configured and the fallback is enabled */
    boolean isActive();

    GeocodingResult geocode(GeocodingRequest request);
}
