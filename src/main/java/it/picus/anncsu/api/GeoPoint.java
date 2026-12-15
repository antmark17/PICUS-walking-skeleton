package it.picus.anncsu.api;

/** WGS84-compatible position (ANNCSU uses ETRF2000, which coincides with WGS84 within centimetres-decimetres). */
public record GeoPoint(double latitude, double longitude, CoordinatePrecision precision) {}
