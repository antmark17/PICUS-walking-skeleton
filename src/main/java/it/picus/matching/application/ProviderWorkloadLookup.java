package it.picus.matching.application;

import it.picus.matching.api.ProviderKey;
import java.time.Instant;
import java.util.Map;
import java.util.Set;

/**
 * Port verso gli appuntamenti: conteggi futuri/in corso al momento asOf,
 * esclusi annullati, sostituiti e completati. Uno zero deve essere esplicito;
 * una chiave assente indica dato non disponibile, non carico nullo.
 */
public interface ProviderWorkloadLookup {
    Map<ProviderKey, Long> activeAssignedAppointments(Set<ProviderKey> providers, Instant asOf);
}
