
package it.picus.identity.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.util.UUID;

@Entity
@Table(name = "operator_accounts")
public class OperatorAccountEntity {

    @Id
    @Column(
            name = "operator_id",
            nullable = false,
            updatable = false
    )
    UUID operatorId;

    @Column(
            nullable = false,
            unique = true,
            length = 64
    )
    String username;

    @Column(
            name = "password_hash",
            nullable = false,
            length = 100
    )
    String passwordHash;

    // Null per le righe V34 gia presenti: equivale a non revocato.
    @Column(name = "revoked")
    Boolean revoked;

    @Version
    @Column(nullable = false)
    Long version;

    protected OperatorAccountEntity() {
    }
}
