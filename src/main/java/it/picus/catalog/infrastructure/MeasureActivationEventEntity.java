package it.picus.catalog.infrastructure;

import it.picus.catalog.domain.MeasureActivationEvent;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Transient;

import org.springframework.data.domain.Persistable;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "catalog_measure_activation_events",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_measure_activation_version",
                columnNames = {
                        "measure_id",
                        "measure_version"
                }
        )
)
public class MeasureActivationEventEntity
        implements Persistable<UUID> {

    @Id
    private UUID id;

    @Column(
            name = "measure_id",
            nullable = false,
            updatable = false
    )
    private UUID measureId;

    @Column(
            name = "measure_version",
            nullable = false,
            updatable = false
    )
    private long measureVersion;

    @Column(
            nullable = false,
            updatable = false
    )
    private boolean active;

    @Column(
            name = "observed_at",
            nullable = false,
            updatable = false
    )
    private Instant observedAt;

    protected MeasureActivationEventEntity() {
    }

    MeasureActivationEventEntity(
            MeasureActivationEvent event
    ) {

        this.id = event.id();

        this.measureId = event.measureId();

        this.measureVersion = event.measureVersion();

        this.active = event.active();

        this.observedAt = event.observedAt();
    }

    @Override
    public UUID getId() {
        return id;
    }

    @Override
    @Transient
    public boolean isNew() {
        return true;
    }

    MeasureActivationEvent toDomain() {

        return new MeasureActivationEvent(

                id,

                measureId,

                measureVersion,

                active,

                observedAt
        );
    }
}