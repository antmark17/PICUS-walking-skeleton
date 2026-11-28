package it.picus.territory.api;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TerritoryUseCases {
    List<MunicipalityView> listMunicipalities();
    MunicipalityView registerMunicipality(String code, String name);
    void setBorder(String firstCode, String secondCode, boolean adjoining);
    OptTerritoryView assignOptMunicipality(UUID organizationId, Long expectedVersion, String code);
    Optional<OptTerritoryView> getMine();
    Optional<OptTerritoryView> getForBanco(UUID organizationId);
}
