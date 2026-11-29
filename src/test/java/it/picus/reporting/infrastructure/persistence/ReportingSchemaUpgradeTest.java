package it.picus.reporting.infrastructure.persistence;

import it.picus.reporting.api.*;
import it.picus.reporting.domain.*;

import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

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

import static org.junit.jupiter.api.Assertions.*;

class ReportingSchemaUpgradeTest {

    @TempDir
    Path directory;

    private final Instant now =
            Instant.parse("2026-11-27T10:00:00Z");

    private final LocalDate today =
            LocalDate.of(2026, 11, 27);

    private final ReportingPeriod period =
            new ReportingPeriod(2026, 4);

    @Test
    void upgradesLegacyDatabaseAndPreservesReports()
            throws Exception {

        String url = "jdbc:h2:file:"
                + directory.resolve("reporting-legacy")
                        .toAbsolutePath()
                        .toString()
                        .replace('\\', '/')
                + ";DB_CLOSE_ON_EXIT=FALSE";

        UUID originalReportId = UUID.randomUUID();

        UUID incompleteReportId = UUID.randomUUID();

        ReportActivity originalActivity =
                createActivity(
                        originalReportId,
                        LocalTime.of(10, 0)
                );

        ReportActivity incompleteActivity =
                createActivity(
                        incompleteReportId,
                        null
                );

        // =============================================
        // PRIMO AVVIO - DATI PREESISTENTI
        // =============================================

        try (var context = open(url)) {

            var repository = context.getBean(
                    QuarterlyReportRepository.class
            );

            StoredQuarterlyReport stored =
                    repository.create(

                            QuarterlyReport.createDraft(

                                    originalReportId,

                                    UUID.randomUUID(),

                                    period,

                                    now
                            )
                    );

            stored = repository.save(

                    stored.report().saveDraft(

                            List.of(originalActivity),

                            BeneficiaryStatistics.empty(),

                            today,

                            now.plusSeconds(60)
                    ),

                    stored.version()
            );

            repository.save(

                    stored.report().submit(

                            true,

                            now.plusSeconds(120)
                    ),

                    stored.version()
            );

            // Verifica schema nuovo.

            assertEquals(
                    "YES",
                    nullable(url, "REPORT_ACTIVITIES")
            );

            assertEquals(
                    "NO",
                    nullable(url, "REPORT_REVISION_ACTIVITIES")
            );
        }

        // =============================================
        // SIMULAZIONE DEL VECCHIO SCHEMA
        // =============================================

        try (
                var connection =
                        DriverManager.getConnection(
                                url,
                                "sa",
                                ""
                        );

                var statement =
                        connection.createStatement()
        ) {

            statement.execute(

                    "ALTER TABLE report_activities "
                    + "ALTER COLUMN end_time SET NOT NULL"
            );
        }

        assertEquals(
                "NO",
                nullable(url, "REPORT_ACTIVITIES")
        );

        // =============================================
        // SECONDO AVVIO - MIGRAZIONE AUTOMATICA
        // =============================================

        try (var context = open(url)) {

            assertEquals(
                    "YES",
                    nullable(url, "REPORT_ACTIVITIES")
            );

            assertEquals(
                    "NO",
                    nullable(url, "REPORT_REVISION_ACTIVITIES")
            );

            var repository = context.getBean(
                    QuarterlyReportRepository.class
            );

            var original = repository.findById(
                    originalReportId
            ).orElseThrow();

            // La scheda precedente e' conservata.

            assertEquals(

                    ReportStatus.INVIATA,

                    original.report().status()
            );

            assertEquals(

                    List.of(originalActivity),

                    original.report().activities()
            );

            assertEquals(

                    List.of(originalActivity),

                    original.report()
                            .latestSubmittedRevision()
                            .orElseThrow()
                            .activities()
            );

            // Creazione di una nuova bozza.

            StoredQuarterlyReport draft =
                    repository.create(

                            QuarterlyReport.createDraft(

                                    incompleteReportId,

                                    UUID.randomUUID(),

                                    period,

                                    now
                            )
                    );

            // Salvataggio senza orario finale.

            StoredQuarterlyReport saved =
                    repository.save(

                            draft.report().saveDraft(

                                    List.of(incompleteActivity),

                                    BeneficiaryStatistics.empty(),

                                    today,

                                    now.plusSeconds(60)
                            ),

                            draft.version()
                    );

            assertNull(

                    saved.report()
                            .activities()
                            .getFirst()
                            .endTime()
            );

            assertEquals(

                    ReportStatus.BOZZA,

                    saved.report().status()
            );

            assertTrue(

                    saved.report()
                            .revisions()
                            .isEmpty()
            );
        }

        // =============================================
        // TERZO AVVIO - VERIFICA PERSISTENZA
        // =============================================

        try (var context = open(url)) {

            var repository = context.getBean(
                    QuarterlyReportRepository.class
            );

            var original = repository.findById(
                    originalReportId
            ).orElseThrow();

            var incomplete = repository.findById(
                    incompleteReportId
            ).orElseThrow();

            assertEquals(

                    List.of(originalActivity),

                    original.report().activities()
            );

            assertEquals(

                    List.of(incompleteActivity),

                    incomplete.report().activities()
            );

            assertNull(

                    incomplete.report()
                            .activities()
                            .getFirst()
                            .endTime()
            );

            assertFalse(

                    incomplete.report()
                            .activities()
                            .getFirst()
                            .hasKnownDuration()
            );

            // La bozza incompleta non puo'
            // diventare una revisione definitiva.

            assertThrows(

                    IllegalArgumentException.class,

                    () -> incomplete.report().submit(

                            true,

                            now.plusSeconds(180)
                    )
            );

            assertTrue(

                    incomplete.report()
                            .revisions()
                            .isEmpty()
            );

            assertEquals(
                    "YES",
                    nullable(url, "REPORT_ACTIVITIES")
            );

            assertEquals(
                    "NO",
                    nullable(url, "REPORT_REVISION_ACTIVITIES")
            );
        }
    }

    // =============================================
    // CREAZIONE ATTIVITA' DI TEST
    // =============================================

    private ReportActivity createActivity(

            UUID reportId,

            LocalTime endTime

    ) {

        return new ReportActivity(

                UUID.randomUUID(),

                reportId,

                LocalDate.of(2026, 11, 10),

                LocalTime.of(9, 0),

                endTime,

                UUID.randomUUID(),

                "Misura storica di test",

                "Napoli",

                ActivityMode.IN_PERSON,

                ActivityOrigin.PICUS,

                null,

                UUID.randomUUID(),

                UUID.randomUUID(),

                5,

                BeneficiaryType.INDIVIDUAL
        );
    }

    // =============================================
    // CONTROLLO DELLO SCHEMA H2
    // =============================================

    private String nullable(

            String url,

            String tableName

    ) throws Exception {

        try (
                var connection =
                        DriverManager.getConnection(
                                url,
                                "sa",
                                ""
                        );

                var statement =
                        connection.prepareStatement(

                                """
                                SELECT IS_NULLABLE
                                FROM INFORMATION_SCHEMA.COLUMNS
                                WHERE TABLE_SCHEMA = 'PUBLIC'
                                  AND TABLE_NAME = ?
                                  AND COLUMN_NAME = 'END_TIME'
                                """
                        )
        ) {

            statement.setString(1, tableName);

            try (var result = statement.executeQuery()) {

                assertTrue(result.next());

                return result.getString(1);
            }
        }
    }

    // =============================================
    // AVVIO CONTESTO DATABASE
    // =============================================

    private ConfigurableApplicationContext open(
            String url
    ) {

        return new SpringApplicationBuilder(
                DatabaseOnlyConfiguration.class
        )

                .web(WebApplicationType.NONE)

                .run(

                        "--spring.datasource.url=" + url,

                        "--spring.datasource.username=sa",

                        "--spring.datasource.password=",

                        "--spring.datasource.driver-class-name=org.h2.Driver",

                        "--spring.jpa.hibernate.ddl-auto=update",

                        "--spring.jpa.open-in-view=false",

                        "--spring.sql.init.mode=always",

                        "--spring.h2.console.enabled=false",

                        "--spring.main.banner-mode=off",

                        "--logging.level.root=ERROR"
                );
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration

    @EntityScan(
            basePackageClasses =
                    QuarterlyReportEntity.class
    )

    @EnableJpaRepositories(
            basePackageClasses =
                    SpringDataQuarterlyReportRepository.class
    )

    @Import(
            JpaQuarterlyReportRepositoryAdapter.class
    )

    static class DatabaseOnlyConfiguration {
    }
}