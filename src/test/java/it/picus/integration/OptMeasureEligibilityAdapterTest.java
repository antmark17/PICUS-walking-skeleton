package it.picus.integration;

import it.picus.providers.api.OptOfferHistoricalEligibilityLookup;
import it.picus.reporting.api.OptMeasureEligibilityLookup;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OptMeasureEligibilityAdapterTest {

    private final UUID organizationId =
            UUID.randomUUID();

    private final UUID measureId =
            UUID.randomUUID();

    private final OptOfferHistoricalEligibilityLookup historical =
            mock(OptOfferHistoricalEligibilityLookup.class);

    private final OptMeasureEligibilityLookup adapter =
            new ReportingIntegrationConfiguration()
                    .reportingOptMeasureEligibilityLookup(
                            historical
                    );

    @Test
    void convertsFirstQuarterUsingRomeTimeZone() {

        Instant from =
                Instant.parse("2025-12-31T23:00:00Z");

        Instant to =
                Instant.parse("2026-03-31T22:00:00Z");

        when(historical.wasEligibleDuring(
                organizationId,
                measureId,
                from,
                to
        )).thenReturn(true);

        assertTrue(
                adapter.isReportable(
                        organizationId,
                        measureId,
                        2026,
                        1
                )
        );

        verify(historical).wasEligibleDuring(
                organizationId,
                measureId,
                from,
                to
        );
    }

    @Test
    void convertsFourthQuarterAcrossYearBoundary() {

        Instant from =
                Instant.parse("2026-09-30T22:00:00Z");

        Instant to =
                Instant.parse("2026-12-31T23:00:00Z");

        when(historical.wasEligibleDuring(
                organizationId,
                measureId,
                from,
                to
        )).thenReturn(true);

        assertTrue(
                adapter.isReportable(
                        organizationId,
                        measureId,
                        2026,
                        4
                )
        );

        verify(historical).wasEligibleDuring(
                organizationId,
                measureId,
                from,
                to
        );
    }

    @Test
    void preservesNegativeEligibilityResult() {

        when(historical.wasEligibleDuring(
                eq(organizationId),
                eq(measureId),
                any(Instant.class),
                any(Instant.class)
        )).thenReturn(false);

        assertFalse(
                adapter.isReportable(
                        organizationId,
                        measureId,
                        2026,
                        3
                )
        );
    }

    @Test
    void rejectsInvalidQuarter() {

        assertThrows(
                IllegalArgumentException.class,
                () -> adapter.isReportable(
                        organizationId,
                        measureId,
                        2026,
                        0
                )
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> adapter.isReportable(
                        organizationId,
                        measureId,
                        2026,
                        5
                )
        );

        verifyNoInteractions(historical);
    }

    @Test
    void downstreamAuthorizationCannotBeBypassed() {

        when(historical.wasEligibleDuring(
                eq(organizationId),
                eq(measureId),
                any(Instant.class),
                any(Instant.class)
        )).thenThrow(
                new AccessDeniedException("Denied")
        );

        assertThrows(
                AccessDeniedException.class,
                () -> adapter.isReportable(
                        organizationId,
                        measureId,
                        2026,
                        3
                )
        );
    }
}