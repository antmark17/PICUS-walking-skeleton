package it.picus.integration;

import it.picus.geocoding.api.Coordinates;
import it.picus.geocoding.api.LocationSource;
import it.picus.geocoding.api.LocationStatus;
import it.picus.geocoding.api.OrganizationLocation;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OrganizationGeographyTest {
    private static OrganizationLocation location(LocationStatus status, boolean exact, boolean position) {
        return new OrganizationLocation(UUID.randomUUID(), "f", status, LocationSource.NONE,
                position ? new Coordinates(40.6, 15.0) : null, null, null, exact, null, "SA", null, null, Instant.EPOCH, null);
    }

    @Test void onlyAnExactLocatedPositionIsPrecise() {
        assertEquals("precise", OrganizationGeography.precision(location(LocationStatus.LOCATED, true, true)));
        assertEquals("approx", OrganizationGeography.precision(location(LocationStatus.LOCATED, false, true)));
        assertEquals("approx", OrganizationGeography.precision(location(LocationStatus.LOCATED_APPROXIMATE, true, true)));
    }

    @Test void withoutCoordinatesNothingIsPlotted() {
        assertEquals("confirm", OrganizationGeography.precision(location(LocationStatus.NEEDS_CONFIRMATION, false, false)));
        assertEquals("none", OrganizationGeography.precision(location(LocationStatus.NOT_LOCATED, false, false)));
        assertEquals("none", OrganizationGeography.precision(null));
    }
}
