package it.picus.requests.api;

import it.picus.matching.api.ProviderKey;
import java.time.Instant;
import java.util.Map;
import java.util.Set;

/** Conteggi reali; un attivo gia iniziato senza fine nota rende il carico indeterminato. */
public interface AppointmentWorkloadLookup {
    Map<ProviderKey, Long> activeAssignedAppointments(Set<ProviderKey> providers, Instant asOf);
}
