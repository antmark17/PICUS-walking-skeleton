package it.picus.geocoding.infrastructure;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

interface SpringDataGeocodeCacheRepository extends JpaRepository<GeocodeCacheEntity, Long> {
    Optional<GeocodeCacheEntity> findByCacheKey(String cacheKey);
}
