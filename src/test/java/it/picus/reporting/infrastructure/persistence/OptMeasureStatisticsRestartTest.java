
package it.picus.reporting.infrastructure.persistence;

import it.picus.reporting.domain.BeneficiaryStatistics;
import it.picus.reporting.domain.OptMeasureStatistics;
import it.picus.reporting.domain.OptMeasureStatisticsRepository;
import it.picus.reporting.domain.ReportingPeriod;
import it.picus.reporting.domain.StoredOptMeasureStatistics;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

import java.nio.file.Files;
import java.nio.file.Path;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class OptMeasureStatisticsRestartTest {

    @TempDir
    Path temporaryDirectory;

    @TestConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(
            basePackageClasses =
                    OptMeasureStatisticsEntity.class
    )
    @EnableJpaRepositories(
            basePackageClasses =
                    SpringDataOptMeasureStatisticsRepository.class
    )
    @Import(
            JpaOptMeasureStatisticsRepositoryAdapter.class
    )
    static class RestartConfiguration {
    }

    @Test
    void preservesOptStatisticsAfterRestart() {

        UUID reportId = UUID.randomUUID();

        UUID organizationId =
                UUID.randomUUID();

        UUID measureId =
                UUID.randomUUID();

        ReportingPeriod period =
                new ReportingPeriod(2026, 4);

        Instant now =
                Instant.parse("2026-11-27T10:00:00Z");

        Path databasePath =
                temporaryDirectory.resolve(
                        "opt-statistics-restart"
                );

        String databaseUrl =
                "jdbc:h2:file:"
                        + databasePath.toAbsolutePath()
                                .toString()
                                .replace('\\', '/')
                        + ";DB_CLOSE_ON_EXIT=FALSE";

        BeneficiaryStatistics initialCounts =
                new BeneficiaryStatistics(
                        50,
                        8,
                        20,
                        25,
                        4,
                        null,
                        null,
                        null,
                        null
                );

        BeneficiaryStatistics updatedCounts =
                new BeneficiaryStatistics(
                        60,
                        10,
                        22,
                        30,
                        5,
                        12,
                        35,
                        13,
                        15
                );

        long finalVersion;

        // =============================================
        // PRIMO AVVIO
        // =============================================

        try (ConfigurableApplicationContext context =
                     startContext(databaseUrl)) {

            OptMeasureStatisticsRepository repository =
                    context.getBean(
                            OptMeasureStatisticsRepository.class
                    );

            StoredOptMeasureStatistics stored =
                    repository.create(
                            OptMeasureStatistics.create(
                                    reportId,
                                    organizationId,
                                    measureId,
                                    period,
                                    initialCounts,
                                    now
                            )
                    );

            stored = repository.save(
                    stored.statistics().update(
                            updatedCounts,
                            now.plusSeconds(60)
                    ),
                    stored.version()
            );

            finalVersion = stored.version();

            assertEquals(
                    updatedCounts,
                    stored.statistics().statistics()
            );

            assertTrue(finalVersion > 0);
        }

        assertTrue(
                Files.exists(
                        temporaryDirectory.resolve(
                                "opt-statistics-restart.mv.db"
                        )
                )
        );

        // =============================================
        // SECONDO AVVIO
        // =============================================

        try (ConfigurableApplicationContext context =
                     startContext(databaseUrl)) {

            OptMeasureStatisticsRepository repository =
                    context.getBean(
                            OptMeasureStatisticsRepository.class
                    );

            StoredOptMeasureStatistics loaded =
                    repository.findByKey(
                            organizationId,
                            measureId,
                            period
                    ).orElseThrow();

            OptMeasureStatistics statistics =
                    loaded.statistics();

            // Identificativi

            assertEquals(
                    reportId,
                    statistics.id()
            );

            assertEquals(
                    organizationId,
                    statistics.organizationId()
            );

            assertEquals(
                    measureId,
                    statistics.measureId()
            );

            // Periodo

            assertEquals(
                    period,
                    statistics.period()
            );

            // Conteggi aggregati

            assertEquals(
                    updatedCounts,
                    statistics.statistics()
            );

            assertEquals(
                    60,
                    statistics.statistics()
                            .totalDistinctBeneficiaries()
            );

            assertEquals(
                    10,
                    statistics.statistics()
                            .withDisability()
            );

            assertEquals(
                    Integer.valueOf(12),
                    statistics.statistics()
                            .minors()
            );

            // Timestamp e versione

            assertEquals(
                    now.plusSeconds(60),
                    statistics.updatedAt()
            );

            assertEquals(
                    finalVersion,
                    loaded.version()
            );

            // Ownership a livello di ricerca

            assertEquals(
                    1,
                    repository.findByOrganizationId(
                            organizationId
                    ).size()
            );

            assertTrue(
                    repository.findByOrganizationId(
                            UUID.randomUUID()
                    ).isEmpty()
            );

            // Verifica recupero tramite UUID

            assertEquals(
                    loaded,
                    repository.findById(
                            reportId
                    ).orElseThrow()
            );
        }
    }

    private ConfigurableApplicationContext startContext(
            String databaseUrl
    ) {

        return new SpringApplicationBuilder(
                RestartConfiguration.class
        )
                .web(WebApplicationType.NONE)
                .run(
                        "--spring.datasource.url=" + databaseUrl,
                        "--spring.datasource.username=sa",
                        "--spring.datasource.password=",
                        "--spring.datasource.driver-class-name=org.h2.Driver",
                        "--spring.jpa.hibernate.ddl-auto=update",
                        "--spring.jpa.open-in-view=false",
                        "--spring.sql.init.mode=never",
                        "--spring.h2.console.enabled=false",
                        "--spring.main.banner-mode=off"
                );
    }
}
