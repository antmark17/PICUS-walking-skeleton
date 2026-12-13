
package it.picus.operators.infrastructure.persistence;

import it.picus.operators.api.OperatorType;

import jakarta.persistence.Column;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.util.UUID;
import java.util.Set;
import java.util.HashSet;

/**
 * Rappresentazione JPA dell'anagrafica operatore.
 * Utilizzata esclusivamente nel modulo Operators.
 */
@Entity
@Table(name = "operators")
public class OperatorEntity {

    @Id
    @Column(nullable = false, updatable = false)
    UUID id;

    @Column(name = "first_name", nullable = false)
    String firstName;

    @Column(name = "last_name", nullable = false)
    String lastName;

    @Enumerated(EnumType.STRING)
    @Column(name = "operator_type", nullable = false)
    OperatorType type;

    @Column
    String email;

    @Column
    String phone;

    @Column(nullable = false)
    boolean active;

    @Column(name = "organization_id")
    UUID organizationId;

    @Column(name = "municipality_code", length = 32)
    String municipalityCode;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "operator_declared_measures", joinColumns = @JoinColumn(name = "operator_id"))
    @Column(name = "measure_id", nullable = false)
    Set<UUID> measureIds = new HashSet<>();

    @Version
    @Column(nullable = false)
    Long version;

    /**
     * Costruttore richiesto da JPA.
     */
    protected OperatorEntity() {
    }
}
