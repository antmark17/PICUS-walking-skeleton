package it.picus.geocoding.infrastructure;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;

/** One geocoding outcome per normalised address. Additive table: created by the schema update, nothing is altered. */
@Entity
@Table(name = "geocode_cache",
        uniqueConstraints = @UniqueConstraint(name = "uk_geocode_cache_key", columnNames = "cache_key"),
        indexes = @Index(name = "ix_geocode_cache_expires", columnList = "expires_at"))
public class GeocodeCacheEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
    @Column(name = "cache_key", nullable = false, length = 600) String cacheKey;
    @Column(nullable = false, length = 24) String status;
    Double latitude;
    Double longitude;
    @Column(length = 16) String level;
    @Column(length = 8) String reliability;
    Double confidence;
    @Column(name = "confidence_street") Double confidenceStreet;
    @Column(name = "confidence_building") Double confidenceBuilding;
    @Column(name = "result_type", length = 40) String resultType;
    @Column(name = "match_type", length = 40) String matchType;
    @Column(length = 600) String formatted;
    @Column(nullable = false, length = 20) String provider;
    @Column(length = 600) String attribution;
    @Column(name = "province_verified", nullable = false) boolean provinceVerified;
    @Column(length = 300) String message;
    @Column(name = "geocoded_at", nullable = false) Instant geocodedAt;
    @Column(name = "expires_at", nullable = false) Instant expiresAt;
    @Column(name = "algo_version") Integer algoVersion;

    protected GeocodeCacheEntity() {}
}
