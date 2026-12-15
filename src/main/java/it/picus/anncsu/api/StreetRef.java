package it.picus.anncsu.api;

/** @param streetId ANNCSU national progressive (unique together with the municipality) */
public record StreetRef(String istatCode, long streetId, String name, String locality, int civicCount) {}
