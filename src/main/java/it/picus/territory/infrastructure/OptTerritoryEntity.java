package it.picus.territory.infrastructure;

import it.picus.territory.domain.OptTerritory;
import jakarta.persistence.*;
import java.util.UUID;

@Entity
@Table(name = "opt_territories")
public class OptTerritoryEntity {
    @Id @Column(name = "organization_id") private UUID organizationId;
    @Column(name = "municipality_code", nullable = false, length = 32) private String municipalityCode;
    @Version private Long version;
    protected OptTerritoryEntity() {}
    OptTerritoryEntity(OptTerritory territory) {
        organizationId = territory.organizationId(); municipalityCode = territory.municipalityCode(); version = territory.version();
    }
    OptTerritory toDomain() { return new OptTerritory(organizationId, municipalityCode, version); }
}
