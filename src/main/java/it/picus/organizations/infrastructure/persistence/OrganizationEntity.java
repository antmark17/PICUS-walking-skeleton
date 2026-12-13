package it.picus.organizations.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.util.UUID;

/**
 * Rappresentazione JPA dell'anagrafica OPT.
 * Utilizzata esclusivamente nel modulo Organizations.
 */
@Entity
@Table(name = "organizations")
public class OrganizationEntity {

    @Id
    @Column(nullable = false, updatable = false)
    UUID id;

    @Column(nullable = false)
    String name;

    @Version
    @Column(nullable = false)
    Long version;

    protected OrganizationEntity() {
    }
}