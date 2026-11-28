package it.picus.territory.domain;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface TerritoryRepository {
    Municipality addMunicipality(Municipality municipality);
    Optional<Municipality> findMunicipality(String code);
    List<Municipality> listMunicipalities();
    void setBorder(String firstCode, String secondCode, boolean adjoining);
    Set<String> adjacentCodes(String code);
    OptTerritory saveOptTerritory(OptTerritory territory);
    Optional<OptTerritory> findOptTerritory(UUID organizationId);
    Optional<OptTerritory> findOptTerritoryForUpdate(UUID organizationId);
}
