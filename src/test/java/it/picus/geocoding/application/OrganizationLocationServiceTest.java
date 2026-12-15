package it.picus.geocoding.application;

import static org.assertj.core.api.Assertions.assertThat;

import it.picus.geocoding.api.AddressLocator;
import it.picus.geocoding.api.Coordinates;
import it.picus.geocoding.api.LocatedAddress;
import it.picus.geocoding.api.LocationSource;
import it.picus.geocoding.api.LocationStatus;
import it.picus.geocoding.api.OrganizationLocation;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class OrganizationLocationServiceTest {
    private final Map<UUID, OrganizationLocation> db = new HashMap<>();
    private final OrganizationLocationStore store = new OrganizationLocationStore() {
        public Optional<OrganizationLocation> find(UUID id) { return Optional.ofNullable(db.get(id)); }
        public void save(OrganizationLocation l) { db.put(l.organizationId(), l); }
    };
    private final AtomicInteger calls = new AtomicInteger();
    private LocatedAddress answer = located(40.8, 14.2);
    private final AddressLocator locator = q -> { calls.incrementAndGet(); return answer; };
    private final OrganizationLocationService service = new OrganizationLocationService(locator, store,
            Clock.fixed(Instant.parse("2026-12-15T10:00:00Z"), ZoneOffset.UTC));
    private final UUID id = UUID.randomUUID();

    private static LocatedAddress located(double lat, double lon) {
        return new LocatedAddress(LocationStatus.LOCATED, LocationSource.ANNCSU, new Coordinates(lat, lon), null, null, true,
                null, null, null, null, "ok");
    }

    private static LocatedAddress notLocated() {
        return new LocatedAddress(LocationStatus.NOT_LOCATED, LocationSource.NONE, null, null, null, false, null, null, null, null, "no");
    }

    @Test
    void storesTheServerComputedPosition() {
        OrganizationLocation l = service.refresh(id, "Napoli", "Via Toledo, 1", "NA");
        assertThat(l.hasPosition()).isTrue();
        assertThat(db.get(id).coordinates()).isEqualTo(new Coordinates(40.8, 14.2));
        assertThat(l.geocodedAt()).isEqualTo(Instant.parse("2026-12-15T10:00:00Z"));
    }

    @Test
    void sameAddressKeepsThePositionWithoutLookingItUpAgain() {
        service.refresh(id, "Napoli", "Via Toledo, 1", "NA");
        service.refresh(id, "NAPOLI", "via toledo 1", null);
        assertThat(calls).hasValue(1);
    }

    @Test
    void changedAddressNeverKeepsTheOldCoordinates() {
        service.refresh(id, "Napoli", "Via Toledo, 1", "NA");
        answer = notLocated();
        OrganizationLocation l = service.refresh(id, "Napoli", "Via Inesistente, 3", "NA");
        assertThat(l.hasPosition()).isFalse();
        assertThat(db.get(id).coordinates()).isNull();
        assertThat(service.current(id, "Napoli", "Via Toledo, 1")).isEmpty(); // the old text no longer matches
    }

    @Test
    void incompleteAddressIsStoredAsNotLocatedWithoutAnyLookup() {
        OrganizationLocation l = service.refresh(id, "Napoli", "", null);
        assertThat(l.status()).isEqualTo(LocationStatus.NOT_LOCATED);
        assertThat(calls).hasValue(0);
    }

    @Test
    void streetWithoutCivicIsStillLookedUp() {
        service.refresh(id, "Napoli", "Via Toledo", null);
        assertThat(calls).hasValue(1);
    }

    @Test
    void aFailingLocatorNeverPropagates() {
        OrganizationLocationService broken = new OrganizationLocationService(q -> { throw new IllegalStateException("down"); }, store);
        OrganizationLocation l = broken.refresh(id, "Napoli", "Via Toledo, 1", null);
        assertThat(l.status()).isEqualTo(LocationStatus.NOT_LOCATED);
    }

    @Test
    void unlocatedAddressIsRetriedOnTheNextSave() {
        answer = notLocated();
        service.refresh(id, "Napoli", "Via Toledo, 1", null);
        answer = located(1, 2);
        assertThat(service.refresh(id, "Napoli", "Via Toledo, 1", null).hasPosition()).isTrue();
        assertThat(calls).hasValue(2);
    }
}
