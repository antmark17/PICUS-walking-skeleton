package it.picus.catalog.infrastructure;

import it.picus.catalog.domain.Measure;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import java.util.UUID;

@Entity
@Table(name = "catalog_measures", uniqueConstraints =
        @UniqueConstraint(name = "uk_catalog_measure_name", columnNames = "name_key"))
public class MeasureEntity {
    @Id private UUID id;
    @Column(nullable = false, length = 120) private String name;
    @Column(name = "name_key", nullable = false, length = 120) private String nameKey;
    @Column(nullable = false, length = 2000) private String description;
    @Column(nullable = false) private boolean active;
    @Column(name = "remote_allowed", nullable = false) private boolean remoteAllowed;
    @Version private Long version;

    protected MeasureEntity() {}

    static MeasureEntity from(Measure measure) {
        MeasureEntity entity = new MeasureEntity();
        entity.id = measure.id();
        entity.name = measure.name();
        entity.nameKey = measure.nameKey();
        entity.description = measure.description();
        entity.active = measure.active();
        entity.remoteAllowed = measure.remoteAllowed();
        entity.version = measure.version();
        return entity;
    }

    Measure toDomain() {
        return new Measure(id, name, description, active, remoteAllowed, version);
    }
}
