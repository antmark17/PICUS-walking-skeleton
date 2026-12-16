package it.picus.territory.api;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Letture interne tra moduli: il caso d'uso chiamante gestisce l'autorizzazione. */
public interface TerritoryLookup {
    Optional<MunicipalityView> findMunicipality(String code);
    Optional<String> findOptMunicipalityCode(UUID organizationId);
    Set<String> adjacentCodes(String code);
    boolean isLocal(String firstCode, String secondCode);

    /** The official code of the same place, for comparisons; stored records keep their own code. */
    default String canonicalCode(String code) { return code; }
}
