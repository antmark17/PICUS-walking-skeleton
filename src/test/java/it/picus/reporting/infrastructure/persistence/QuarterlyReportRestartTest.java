
package it.picus.reporting.infrastructure.persistence;

import it.picus.reporting.api.*;
import it.picus.reporting.domain.*;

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
import java.time.LocalDate;
import java.time.LocalTime;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class QuarterlyReportRestartTest {

    @TempDir
    Path temporaryDirectory;

    // Configurazione Spring isolata per la persistenza

    @TestConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = QuarterlyReportEntity.class)
    @EnableJpaRepositories(basePackageClasses = SpringDataQuarterlyReportRepository.class)
    @Import(JpaQuarterlyReportRepositoryAdapter.class)
    static class RestartConfiguration {
    }

    @Test
    void preservesReportsActivitiesAndHistoryAfterRestart() {

        UUID reportId = UUID.randomUUID();

        UUID operatorId = UUID.randomUUID();

        ReportingPeriod period = new ReportingPeriod(2026, 4);

        Instant now = Instant.parse("2026-11-27T10:00:00Z");

        LocalDate today = LocalDate.of(2026, 11, 27);

        Path databasePath = temporaryDirectory.resolve("reporting-restart");

        String databaseUrl = "jdbc:h2:file:"
                + databasePath.toAbsolutePath()
                        .toString()
                        .replace('\\', '/')
                + ";DB_CLOSE_ON_EXIT=FALSE";

        ReportActivity activity = new ReportActivity(
                UUID.randomUUID(),
                reportId,
                LocalDate.of(2026, 11, 10),
                LocalTime.of(9, 0),
                LocalTime.of(10, 30),
                UUID.randomUUID(),
                "Misura dimostrativa",
                "Napoli",
                ActivityMode.IN_PERSON,
                ActivityOrigin.DIRECT,
                null,
                null,
                null,
                5,
                BeneficiaryType.INDIVIDUAL);

        long finalVersion;

        // =============================================
        // PRIMO AVVIO
        // =============================================

        try (ConfigurableApplicationContext context = startContext(databaseUrl)) {

            QuarterlyReportRepository repository = context.getBean(
                    QuarterlyReportRepository.class);

            StoredQuarterlyReport stored = repository.create(
                    QuarterlyReport.createDraft(
                            reportId,
                            operatorId,
                            period,
                            now));

            // Salvataggio iniziale

            stored = repository.save(
                    stored.report().saveDraft(
                            List.of(activity),
                            statistics(10),
                            today,
                            now.plusSeconds(1)),
                    stored.version());

            // Prima revisione

            stored = repository.save(
                    stored.report().submit(
                            true,
                            now.plusSeconds(2)),
                    stored.version());

            stored = repository.save(
                    stored.report().startReview(
                            now.plusSeconds(3)),
                    stored.version());

            stored = repository.save(
                    stored.report().returnForCorrection(
                            "banco",
                            CorrectionReason.STATISTICHE_INCOERENTI,
                            now.plusSeconds(4)),
                    stored.version());

            // Correzione delle statistiche

            stored = repository.save(
                    stored.report().saveDraft(
                            List.of(activity),
                            statistics(20),
                            today,
                            now.plusSeconds(5)),
                    stored.version());

            // Seconda revisione

            stored = repository.save(
                    stored.report().submit(
                            true,
                            now.plusSeconds(6)),
                    stored.version());

            stored = repository.save(
                    stored.report().startReview(
                            now.plusSeconds(7)),
                    stored.version());

            stored = repository.save(
                    stored.report().verify(
                            "banco",
                            now.plusSeconds(8)),
                    stored.version());

            assertEquals(
                    ReportStatus.VERIFICATA,
                    stored.report().status());

            finalVersion = stored.version();
        }

        // Il primo contesto e' stato chiuso.
        // Il database deve esistere fisicamente.

        assertTrue(
                Files.exists(
                        temporaryDirectory.resolve(
                                "reporting-restart.mv.db")));

        // =============================================
        // SECONDO AVVIO
        // =============================================

        try (ConfigurableApplicationContext context = startContext(databaseUrl)) {

            QuarterlyReportRepository repository = context.getBean(
                    QuarterlyReportRepository.class);

            StoredQuarterlyReport loaded = repository.findById(reportId)
                    .orElseThrow();

            QuarterlyReport report = loaded.report();

            // Identita' e periodo

            assertEquals(reportId, report.id());

            assertEquals(
                    operatorId,
                    report.operatorId());

            assertEquals(period, report.period());

            // Stato e versione

            assertEquals(
                    ReportStatus.VERIFICATA,
                    report.status());

            assertEquals(
                    finalVersion,
                    loaded.version());

            assertTrue(report.accuracyConfirmed());

            // Attivita'

            assertEquals(
                    List.of(activity),
                    report.activities());

            // Statistiche correnti

            assertEquals(
                    20,
                    report.statistics()
                            .totalDistinctBeneficiaries());

            // Revisioni immutabili

            assertEquals(
                    2,
                    report.revisions().size());

            assertEquals(
                    10,
                    report.revisions()
                            .getFirst()
                            .statistics()
                            .totalDistinctBeneficiaries());

            assertEquals(
                    20,
                    report.revisions()
                            .getLast()
                            .statistics()
                            .totalDistinctBeneficiaries());

            // Storico verifiche

            assertEquals(
                    2,
                    report.reviews().size());

            assertEquals(
                    CorrectionReason.STATISTICHE_INCOERENTI,
                    report.reviews()
                            .getFirst()
                            .correctionReason());

            assertEquals(
                    ReportStatus.VERIFICATA,
                    report.reviews()
                            .getLast()
                            .outcome());

            // Ricerca per operatore e trimestre

            assertEquals(
                    reportId,
                    repository.findByOperatorAndPeriod(
                            operatorId,
                            period)
                            .orElseThrow()
                            .report()
                            .id());

            // La scheda verificata resta bloccata.

            assertThrows(
                    IllegalStateException.class,
                    () -> report.saveDraft(
                            List.of(activity),
                            statistics(30),
                            today,
                            now.plusSeconds(9)));
        }
    }

    // =============================================
    // METODI DI SUPPORTO
    // =============================================

    private ConfigurableApplicationContext startContext(
            String databaseUrl) {

        return new SpringApplicationBuilder(
                RestartConfiguration.class)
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
                        "--spring.main.banner-mode=off");
    }

    private BeneficiaryStatistics statistics(int total) {

        return new BeneficiaryStatistics(
                total,
                0,
                0,
                0,
                0,
                null,
                null,
                null,
                null);
    }
}
