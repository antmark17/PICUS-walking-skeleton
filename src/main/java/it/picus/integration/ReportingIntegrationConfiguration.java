package it.picus.integration;

import it.picus.reporting.api.*;
import it.picus.reporting.application.MunicipalityLookup;
import it.picus.territory.api.TerritoryUseCases;
import java.time.LocalDate;
import java.util.Objects;
import org.springframework.context.annotation.*;

@Configuration(proxyBeanMethods = false)
@Profile("!demo")
public class ReportingIntegrationConfiguration {
    @Bean MeasureLookup reportingMeasureLookup(it.picus.catalog.api.MeasureLookup catalog) {
        return id -> catalog.findById(id).map(m -> new MeasureSummaryDto(m.id(), m.name(), m.active()));
    }
    @Bean MunicipalityLookup reportingMunicipalityLookup(TerritoryUseCases territory) {
        return name -> {
            if (name == null || name.isBlank()) return java.util.Optional.empty();
            var matches = territory.listMunicipalities().stream().filter(m -> m.name().equalsIgnoreCase(name.strip())).toList();
            return matches.size() == 1 ? java.util.Optional.of(matches.getFirst().name()) : java.util.Optional.empty();
        };
    }
    @Bean CompletedActivityLookup reportingCompletedActivityLookup(it.picus.requests.api.CompletedActivityLookup requests) {
        return (operatorId, from, to) -> {
            Objects.requireNonNull(operatorId); Objects.requireNonNull(from); Objects.requireNonNull(to);
            if (to.isBefore(from)) throw new IllegalArgumentException("Periodo invertito");
            return requests.listForOperator(operatorId, from, to.plusDays(1)).stream().map(a -> new CompletedActivityDto(
                    a.appointmentId(), a.requestId(), a.measureId(), a.measureName(), a.date(), a.startTime(), a.endTime(),
                    a.mode() == it.picus.providers.api.DeliveryMode.IN_PERSON ? ActivityMode.IN_PERSON : ActivityMode.REMOTE,
                    a.municipalityName(), a.requestingOptId())).toList();
        };
    }
    @Bean OptMeasureEligibilityLookup reportingOptMeasureEligibilityLookup(
            it.picus.providers.api.OptMeasureReportingLookup offers) {
        return (organizationId, measureId, year, quarter) -> {
            if (quarter < 1 || quarter > 4) throw new IllegalArgumentException("Trimestre non valido");
            LocalDate from = LocalDate.of(year, (quarter - 1) * 3 + 1, 1);
            return offers.wasApprovedDuring(organizationId, measureId, from, from.plusMonths(3));
        };
    }
}
