package it.picus.territory.infrastructure;

import it.picus.territory.domain.Municipality;
import jakarta.persistence.*;

@Entity
@Table(name = "territory_municipalities")
public class MunicipalityEntity {
    @Id @Column(length = 32) private String code;
    @Column(nullable = false, length = 120) private String name;
    @Version private Long version;
    protected MunicipalityEntity() {}
    MunicipalityEntity(Municipality municipality) { code = municipality.code(); name = municipality.name(); }
    Municipality toDomain() { return new Municipality(code, name); }
}
