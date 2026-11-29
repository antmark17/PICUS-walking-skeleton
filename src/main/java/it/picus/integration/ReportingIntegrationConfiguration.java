package it.picus.integration;

import it.picus.reporting.api.ActivityMode;
import it.picus.reporting.api.CompletedActivityDto;
import it.picus.reporting.api.CompletedActivityLookup;
import it.picus.reporting.api.MeasureLookup;
import it.picus.reporting.api.MeasureSummaryDto;
import it.picus.reporting.application.MunicipalityLookup;
import it.picus.territory.api.TerritoryUseCases;
import java.util.Objects;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/** Adatta i port esistenti senza dipendenze fra domini G1 e G2.
 * Il profilo demo di G1 mantiene i suoi sostituti isolati.
 */
@Configuration(proxyBeanMethods = false)
@Profile("!demo")
public class ReportingIntegrationConfiguration {
    @Bean
    MeasureLookup reportingMeasureLookup(it.picus.catalog.api.MeasureLookup catalog) {
        return id -> catalog.findById(id)
                .map(m -> new MeasureSummaryDto(m.id(), m.name(), m.active()));
    }

    @Bean
    MunicipalityLookup reportingMunicipalityLookup(TerritoryUseCases territory) {
        return name -> {
            if (name == null || name.isBlank()) return java.util.Optional.empty();
            // Non scegliere arbitrariamente un comune in caso di omonimia.
            var matches = territory.listMunicipalities().stream()
                    .filter(m -> m.name().equalsIgnoreCase(name.strip()))
                    .toList();
            return matches.size() == 1 ? java.util.Optional.of(matches.getFirst().name())
                    : java.util.Optional.empty();
        };
    }

    @Bean
    CompletedActivityLookup reportingCompletedActivityLookup(it.picus.requests.api.CompletedActivityLookup requests) {
        return (operatorId, from, to) -> {
            Objects.requireNonNull(operatorId, "operatorId");
            Objects.requireNonNull(from, "from");
            Objects.requireNonNull(to, "to");
            if (to.isBefore(from)) throw new IllegalArgumentException("Periodo invertito");
            // G1: estremi inclusivi. G2: estremo finale escluso.
            // G2 verifica il titolare e restituisce solo prestazioni verificate.
            return requests.listForOperator(operatorId, from, to.plusDays(1)).stream()
                    .map(a -> new CompletedActivityDto(a.appointmentId(), a.requestId(),
                            a.measureId(), a.measureName(), a.date(), a.startTime(), a.endTime(),
                            switch (a.mode()) {
                                case IN_PERSON -> ActivityMode.IN_PERSON;
                                case REMOTE -> ActivityMode.REMOTE;
                            }, a.municipalityName(), a.requestingOptId()))
                    .toList();
        };
    }
}
