package it.picus.catalog.api;

import java.util.Optional;
import java.util.UUID;

/**
 * Port di lettura tra moduli, non un endpoint pubblico.
 * Include le misure inattive per preservare i riferimenti storici.
 * L'autorizzazione del caso d'uso resta a carico del servizio chiamante.
 */
public interface MeasureLookup {
    Optional<MeasureView> findById(UUID id);
    Optional<MeasureView> findByName(String name);
}
