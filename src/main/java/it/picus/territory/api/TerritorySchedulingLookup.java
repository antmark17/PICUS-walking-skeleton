package it.picus.territory.api;

import java.util.UUID;

/** Mutex persistente per il calendario OPT: stessa riga per tutte le misure, nella transazione applicativa.
 * I calendari personali sono coordinati da ProviderCalendarLookup sulle offerte professionali. */
public interface TerritorySchedulingLookup {
    OptTerritoryView lockOptTerritory(UUID organizationId);
}
