package it.picus.geocoding.infrastructure;

import it.picus.geocoding.api.Coordinates;
import it.picus.geocoding.api.GeocodeLevel;
import it.picus.geocoding.api.LocationSource;
import it.picus.geocoding.api.LocationStatus;
import it.picus.geocoding.api.OrganizationLocation;
import it.picus.geocoding.api.Reliability;
import it.picus.geocoding.application.OrganizationLocationStore;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class JpaOrganizationLocationStore implements OrganizationLocationStore {

    private final SpringDataOrganizationLocationRepository repository;

    public JpaOrganizationLocationStore(SpringDataOrganizationLocationRepository repository) { this.repository = repository; }

    @Override
    public Optional<OrganizationLocation> find(UUID id) {
        return repository.findById(id).map(e -> new OrganizationLocation(e.organizationId, e.fingerprint,
                LocationStatus.valueOf(e.status), LocationSource.valueOf(e.source),
                e.latitude == null ? null : new Coordinates(e.latitude, e.longitude),
                e.level == null ? null : GeocodeLevel.valueOf(e.level),
                e.reliability == null ? null : Reliability.valueOf(e.reliability),
                e.exact, e.confidence, e.provinceCode, e.anncsuStatus, e.geocodedAt, e.updatedAt, e.reason));
    }

    @Override
    public void save(OrganizationLocation l) {
        OrganizationLocationEntity e = repository.findById(l.organizationId()).orElseGet(OrganizationLocationEntity::new);
        e.organizationId = l.organizationId();
        e.fingerprint = l.fingerprint();
        e.reason = l.reason() == null ? null : (l.reason().length() > 320 ? l.reason().substring(0, 320) : l.reason());
        e.status = l.status().name();
        e.source = l.source().name();
        e.latitude = l.coordinates() == null ? null : l.coordinates().latitude();
        e.longitude = l.coordinates() == null ? null : l.coordinates().longitude();
        e.level = l.level() == null ? null : l.level().name();
        e.reliability = l.reliability() == null ? null : l.reliability().name();
        e.exact = l.exact();
        e.confidence = l.confidence();
        e.provinceCode = l.provinceCode();
        e.anncsuStatus = l.anncsuStatus();
        e.geocodedAt = l.geocodedAt();
        e.updatedAt = l.updatedAt();
        repository.saveAndFlush(e);
    }
}
