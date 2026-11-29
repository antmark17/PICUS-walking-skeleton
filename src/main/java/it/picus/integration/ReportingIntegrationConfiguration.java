package it.picus.integration;

import it.picus.reporting.api.ActivityMode;
import it.picus.reporting.api.CompletedActivityDto;
import it.picus.reporting.api.CompletedActivityLookup;
import it.picus.reporting.api.MeasureLookup;
import it.picus.reporting.api.MeasureSummaryDto;
import it.picus.reporting.api.OptMeasureEligibilityLookup;

import it.picus.reporting.application.MunicipalityLookup;

import it.picus.providers.api.OptOfferHistoricalEligibilityLookup;
import it.picus.territory.api.TerritoryUseCases;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import java.util.Objects;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * Adatta i port esistenti senza dipendenze
 * fra domini G1 e G2.
 *
 * Il profilo demo di G1 mantiene
 * i suoi sostituti isolati.
 */
@Configuration(proxyBeanMethods = false)
@Profile("!demo")
public class ReportingIntegrationConfiguration {

    private static final ZoneId REPORTING_ZONE =
            ZoneId.of("Europe/Rome");

    // =============================================
    // CATALOGO MISURE
    // =============================================

    @Bean
    MeasureLookup reportingMeasureLookup(
            it.picus.catalog.api.MeasureLookup catalog
    ) {

        return id -> catalog.findById(id)
                .map(m -> new MeasureSummaryDto(
                        m.id(),
                        m.name(),
                        m.active()
                ));
    }

    // =============================================
    // COMUNI
    // =============================================

    @Bean
    MunicipalityLookup reportingMunicipalityLookup(
            TerritoryUseCases territory
    ) {

        return name -> {

            if (name == null || name.isBlank()) {

                return java.util.Optional.empty();
            }

            var matches = territory
                    .listMunicipalities()
                    .stream()
                    .filter(m -> m.name()
                            .equalsIgnoreCase(name.strip()))
                    .toList();

            return matches.size() == 1

                    ? java.util.Optional.of(
                            matches.getFirst().name()
                    )

                    : java.util.Optional.empty();
        };
    }

    // =============================================
    // PRESTAZIONI COMPLETATE
    // =============================================

    @Bean
    CompletedActivityLookup reportingCompletedActivityLookup(
            it.picus.requests.api.CompletedActivityLookup requests
    ) {

        return (operatorId, from, to) -> {

            Objects.requireNonNull(
                    operatorId,
                    "operatorId"
            );

            Objects.requireNonNull(from, "from");

            Objects.requireNonNull(to, "to");

            if (to.isBefore(from)) {

                throw new IllegalArgumentException(
                        "Periodo invertito"
                );
            }

            // G1: estremi inclusivi.
            // G2: estremo finale escluso.
            // G2 verifica titolarita e prestazioni verificate.

            return requests
                    .listForOperator(
                            operatorId,
                            from,
                            to.plusDays(1)
                    )
                    .stream()
                    .map(a -> new CompletedActivityDto(

                            a.appointmentId(),

                            a.requestId(),

                            a.measureId(),

                            a.measureName(),

                            a.date(),

                            a.startTime(),

                            a.endTime(),

                            switch (a.mode()) {

                                case IN_PERSON ->
                                        ActivityMode.IN_PERSON;

                                case REMOTE ->
                                        ActivityMode.REMOTE;
                            },

                            a.municipalityName(),

                            a.requestingOptId()
                    ))
                    .toList();
        };
    }

    // =============================================
    // IDONEITA TRIMESTRALE OPT
    // =============================================

    @Bean
    OptMeasureEligibilityLookup reportingOptMeasureEligibilityLookup(

            OptOfferHistoricalEligibilityLookup historicalEligibility

    ) {

        return (organizationId, measureId, year, quarter) -> {

            Objects.requireNonNull(
                    organizationId,
                    "organizationId"
            );

            Objects.requireNonNull(
                    measureId,
                    "measureId"
            );

            if (quarter < 1 || quarter > 4) {

                throw new IllegalArgumentException(
                        "Trimestre non valido"
                );
            }

            int firstMonth =
                    (quarter - 1) * 3 + 1;

            LocalDate startDate =
                    LocalDate.of(
                            year,
                            firstMonth,
                            1
                    );

            LocalDate endDate =
                    startDate.plusMonths(3);

            Instant fromInclusive =
                    startDate
                            .atStartOfDay(REPORTING_ZONE)
                            .toInstant();

            Instant toExclusive =
                    endDate
                            .atStartOfDay(REPORTING_ZONE)
                            .toInstant();

            return historicalEligibility.wasEligibleDuring(

                    organizationId,

                    measureId,

                    fromInclusive,

                    toExclusive
            );
        };
    }
}