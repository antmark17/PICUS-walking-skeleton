package it.picus.anncsu.api;

/**
 * House number of a street. {@code point} is {@code null} when ANNCSU holds no reliable coordinates for it.
 *
 * @param accessCount number of ANNCSU accesses merged into this civic (several entrances share a number)
 */
public record CivicRef(int number, String exponent, String label, GeoPoint point, int accessCount) {}
