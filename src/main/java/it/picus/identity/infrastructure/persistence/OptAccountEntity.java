package it.picus.identity.infrastructure.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.util.UUID;

/**
 * Account organizzativo persistente di una OPT.
 */
@Entity
@Table(name = "opt_accounts")
public class OptAccountEntity {

    @Id
    @Column(
            name = "organization_id",
            nullable = false,
            updatable = false
    )
    UUID organizationId;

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

    @Column(nullable = false)
    boolean enabled;

    @Version
    @Column(nullable = false)
    Long version;

    protected OptAccountEntity() {
    }
}