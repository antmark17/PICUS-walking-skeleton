package it.picus.providers.api;

import it.picus.matching.api.ProviderKey;

public interface ProviderCalendarLookup {
    void lock(ProviderKey provider);
}
