
package it.picus.operators.infrastructure.persistence;

import it.picus.operators.api.OperatorType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.util.UUID;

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

    @Version
    @Column(nullable = false)
    Long version;

    /**
     * Costruttore richiesto da JPA.
     */
    protected OperatorEntity() {
    }
}
