package it.picus.geocoding.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Additive table: one row per organisation, written only by the server after its own verification. */
@Entity
@Table(name = "organization_locations")
public class OrganizationLocationEntity {
    @Id @Column(name = "organization_id", nullable = false, updatable = false) UUID organizationId;
    @Column(nullable = false, length = 600) String fingerprint;
    @Column(nullable = false, length = 24) String status;
    @Column(nullable = false, length = 12) String source;
    Double latitude;
    Double longitude;
    @Column(length = 16) String level;
    @Column(length = 8) String reliability;
    @Column(nullable = false) boolean exact;
    Double confidence;
    @Column(name = "province_code", length = 4) String provinceCode;
    @Column(name = "anncsu_status", length = 32) String anncsuStatus;
    @Column(name = "geocoded_at") Instant geocodedAt;
    @Column(name = "updated_at", nullable = false) Instant updatedAt;
    @Column(length = 320) String reason;

    protected OrganizationLocationEntity() {}
}
