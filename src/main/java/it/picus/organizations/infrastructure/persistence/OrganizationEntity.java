package it.picus.organizations.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.util.UUID;

/**
 * Rappresentazione JPA dell'anagrafica OPT.
 */
@Entity
@Table(name = "organizations")
public class OrganizationEntity {

    @Id
    @Column(nullable = false, updatable = false)
    UUID id;

    @Column(nullable = false)
    String name;

    @Column
    String address;

    @Column(name = "tax_code")
    String taxCode;

    @Column
    String city;

    @Column(name = "facility_code")
    String facilityCode;

    @Column(name = "assisted_count")
    Integer assistedCount;

    @Column(name = "activity_type")
    String activityType;

    @Version
    @Column(nullable = false)
    Long version;

    protected OrganizationEntity() {
    }
}