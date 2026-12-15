package it.picus.organizations.official;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Where an organization comes from. No row = demonstration or manually created; this keeps official data separable. */
@Entity
@Table(name = "organization_origins")
public class OrganizationOriginEntity {
    @Id @Column(name = "organization_id", nullable = false, updatable = false) UUID organizationId;
    @Column(nullable = false, length = 40) String origin;
    @Column(name = "source_key", nullable = false, unique = true, length = 400) String sourceKey;
    @Column(name = "source_ref", length = 120) String sourceRef;
    @Column(name = "province_code", length = 4) String provinceCode;
    @Column(name = "imported_at", nullable = false) Instant importedAt;

    protected OrganizationOriginEntity() {}

    OrganizationOriginEntity(UUID id, String origin, String sourceKey, String sourceRef, String provinceCode, Instant at) {
        this.organizationId = id; this.origin = origin; this.sourceKey = sourceKey; this.sourceRef = sourceRef; this.provinceCode = provinceCode; this.importedAt = at;
    }

    public UUID organizationId() { return organizationId; }
    public String origin() { return origin; }
    public String sourceKey() { return sourceKey; }
    public String provinceCode() { return provinceCode; }
}
