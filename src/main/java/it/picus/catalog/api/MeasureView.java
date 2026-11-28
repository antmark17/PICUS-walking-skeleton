package it.picus.catalog.api;

import java.util.UUID;

/** DTO pubblico, utilizzabile anche dai futuri adapter per G1. */
public record MeasureView(UUID id, String name, String description,
                          boolean active, boolean remoteAllowed, long version) {}
