
package it.picus.reporting.application;

import it.picus.reporting.api.OptMeasureStatisticsDto;
import it.picus.reporting.domain.OptMeasureStatistics;
import it.picus.reporting.domain.StoredOptMeasureStatistics;

final class OptStatisticsDtoMapper {

    private OptStatisticsDtoMapper() {
    }

    static OptMeasureStatisticsDto toDto(
            StoredOptMeasureStatistics stored
    ) {

        OptMeasureStatistics statistics =
                stored.statistics();

        return new OptMeasureStatisticsDto(

                statistics.id(),

                statistics.organizationId(),

                statistics.measureId(),

                statistics.period().year(),

                statistics.period().quarter(),

                ReportingDtoMapper.toDto(
                        statistics.statistics()
                ),

                statistics.updatedAt(),

                stored.version()
        );
    }
}
