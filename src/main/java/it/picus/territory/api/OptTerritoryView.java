package it.picus.territory.api;

import java.util.UUID;

public record OptTerritoryView(UUID organizationId, String municipalityCode, long version) {}
