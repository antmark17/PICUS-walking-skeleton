package it.picus.catalog.infrastructure;

import it.picus.catalog.domain.Measure;
import it.picus.catalog.domain.MeasureRepository;
import it.picus.requests.domain.ServiceRequest;
import it.picus.requests.domain.ServiceRequestRepository;
import it.picus.requests.domain.ProposalRepository;
import it.picus.requests.domain.ProviderProposal;
import it.picus.requests.domain.SearchCycle;
import it.picus.requests.domain.RequestEvent;
import it.picus.requests.domain.RequestEventRepository;
import it.picus.requests.api.*;
import it.picus.matching.api.*;
import it.picus.requests.infrastructure.JpaProposalRepositoryAdapter;
import it.picus.requests.infrastructure.JpaRequestEventRepositoryAdapter;
import it.picus.requests.infrastructure.JpaServiceRequestRepositoryAdapter;
import it.picus.requests.infrastructure.ServiceRequestMapper;
import it.picus.requests.infrastructure.JpaAppointmentRepositoryAdapter;
import it.picus.requests.domain.Appointment;
import it.picus.requests.domain.AppointmentRepository;
import it.picus.requests.domain.AppointmentChangeRequest;
import it.picus.providers.api.*;
import it.picus.providers.domain.*;
import it.picus.providers.infrastructure.JpaProviderOfferRepositoryAdapter;
import it.picus.territory.domain.*;
import it.picus.territory.infrastructure.JpaTerritoryRepositoryAdapter;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.Banner;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;
import it.picus.catalog.application.CatalogClockConfiguration;

class CatalogSchemaUpgradeTest {
    @TempDir Path directory;

    @Test void upgradesOldFileDatabaseAndPreservesHistoryAndCatalogAfterRestart() throws Exception {
        String url = "jdbc:h2:file:" + directory.resolve("legacy").toAbsolutePath().toString().replace('\\', '/')
                + ";DB_CLOSE_ON_EXIT=FALSE";
        UUID oldId = UUID.randomUUID();
        UUID organizationId = UUID.randomUUID();
        Instant created = Instant.parse("2026-01-10T09:30:00Z");
        try (var connection = DriverManager.getConnection(url, "sa", "");
             var statement = connection.createStatement()) {
            statement.execute("create table service_requests (id uuid primary key, organization_id uuid not null, "
                    + "misura_richiesta varchar(255) not null, status enum ('DA_VALUTARE','IN_ELABORAZIONE') not null, "
                    + "created_at timestamp(6) with time zone not null, updated_at timestamp(6) with time zone not null)");
            try (var insert = connection.prepareStatement("insert into service_requests values (?, ?, ?, ?, ?, ?)")) {
                insert.setObject(1, oldId);
                insert.setObject(2, organizationId);
                insert.setString(3, "Misura storica senza catalogo");
                insert.setString(4, "IN_ELABORAZIONE");
                insert.setObject(5, OffsetDateTime.parse("2026-01-10T09:30:00Z"));
                insert.setObject(6, OffsetDateTime.parse("2026-01-10T09:30:00Z"));
                insert.executeUpdate();
            }
        }

        UUID measureId;
        UUID newRequestId;
        UUID offerId;
        UUID proposalId;
        UUID appointmentId;
        UUID changeId;
        try (var context = open(url)) {
            var requests = context.getBean(ServiceRequestRepository.class);
            var old = requests.findById(oldId).orElseThrow();
            assertEquals(organizationId, old.getOrganizationId());
            assertEquals(created, old.getCreatedAt());
            assertEquals(created, old.getUpdatedAt());
            assertEquals("IN_ELABORAZIONE", old.getStatus().name());
            assertTrue(old.getMeasureId().isEmpty());
            var measures = context.getBean(MeasureRepository.class);
            Measure measure = measures.save(Measure.create("Misura successiva", "Descrizione", true));
            measureId = measure.id();
            newRequestId = requests.save(ServiceRequest.createForMeasure(organizationId, measureId, measure.name())).getId();
            var territories = context.getBean(TerritoryRepository.class);
            territories.addMunicipality(new Municipality("UPGRADE-A", "Comune sintetico A"));
            territories.addMunicipality(new Municipality("UPGRADE-B", "Comune sintetico B"));
            territories.setBorder("UPGRADE-A", "UPGRADE-B", true);
            territories.saveOptTerritory(new OptTerritory(organizationId, "UPGRADE-A", null));
            var offers = context.getBean(ProviderOfferRepository.class);
            var offer = offers.save(ProviderOffer.submit(organizationId, measureId, Set.of(DeliveryMode.REMOTE), null,
                    List.of(new WeeklyAvailability(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(12, 0))), List.of(), created));
            offer = offers.save(offer.decide(ProviderOfferStatus.APPROVED, "banco", null, created));
            offerId = offer.id();
            offers.appendEvent(new ProviderOfferEvent(UUID.randomUUID(), offer.id(), offer.version(), offer.status(), "banco", "BANCO", created, null));
            long selectedVersion = offer.version();
            proposalId = new TransactionTemplate(context.getBean(PlatformTransactionManager.class)).execute(transaction -> {
                requests.findByIdForUpdate(newRequestId).orElseThrow();
                var proposals = context.getBean(ProposalRepository.class);
                proposals.saveCycle(new SearchCycle(newRequestId, 1, null));
                var pending = proposals.save(ProviderProposal.pending(newRequestId, 1, offerId, selectedVersion,
                        new ProviderKey(ProviderKind.OPT, organizationId),
                        new ProposalRecipient(ProposalRecipient.Type.OPT_ORGANIZATION, organizationId), 1,
                        ProposalSelectionReason.FOLLOW_RECOMMENDATION, Set.of(), false, created));
                var accepted = proposals.save(pending.accept(created));
                var audit = context.getBean(RequestEventRepository.class);
                audit.append(RequestEvent.create(newRequestId, RequestEventType.PROPOSAL_CREATED, pending.id(), "banco", "BANCO", created, null));
                audit.append(RequestEvent.create(newRequestId, RequestEventType.PROPOSAL_ACCEPTED, pending.id(), "opt", "OPT", created, null));
                return accepted.id();
            });
            appointmentId = new TransactionTemplate(context.getBean(PlatformTransactionManager.class)).execute(transaction -> {
                var root = requests.findByIdForUpdate(newRequestId).orElseThrow();
                var assignment = context.getBean(ProposalRepository.class).findById(proposalId).orElseThrow();
                var appointments = context.getBean(AppointmentRepository.class);
                var details = new AppointmentDetails(LocalDate.of(2026, 1, 12), LocalTime.of(9, 0), LocalTime.of(10, 0),
                        DeliveryMode.REMOTE, null, null, null, null, "https://video.example.test/upgrade");
                var appointment = appointments.save(Appointment.create(root, assignment, details, null, selectedVersion, ZoneId.of("Europe/Rome"), null, created));
                appointment = appointments.save(appointment.confirm(created));
                appointment = appointments.save(appointment.publish(created));
                return appointment.id();
            });
            var appointments = context.getBean(AppointmentRepository.class);
            changeId = appointments.saveChange(AppointmentChangeRequest.open(appointments.findById(appointmentId).orElseThrow(),
                    AppointmentChangeType.RESCHEDULE, AppointmentChangeReason.SCHEDULE_ISSUE,
                    new ProposalRecipient(ProposalRecipient.Type.OPT_ORGANIZATION, organizationId), "opt", created)).id();
            measures.save(measure.withDetails("Nome aggiornato", "Nuova descrizione", true).withActive(false));
        }

        // Simula il database dello step precedente, comprese colonne ENUM native e assenza dei nuovi metadati.
        try (var connection = DriverManager.getConnection(url, "sa", ""); var statement = connection.createStatement()) {
            statement.execute("alter table appointments drop column closed_at");
            statement.execute("alter table appointments drop column closed_by");
            statement.execute("alter table appointments drop column closure_reason");
            statement.execute("alter table provider_proposals alter column reason enum ('PROVIDER_UNAVAILABLE','SCHEDULE_NOT_COMPATIBLE','CANNOT_TAKE_ASSIGNMENT','NO_RESPONSE','OFFER_CHANGED','BANCO_REASSESSMENT','AVAILABILITY_RECHECK','REQUEST_COMPLETED')");
            statement.execute("alter table appointment_change_requests alter column decision_reason enum ('DETAILS_REVISED','NO_CHANGE_NEEDED','DUPLICATE_SIGNAL')");
            statement.execute("alter table request_events alter column event_type enum ('REQUEST_SUBMITTED','PROCESSING_STARTED','SEARCH_CYCLE_STARTED','SEARCH_CYCLE_RESTARTED','PROPOSAL_CREATED','PROPOSAL_ACCEPTED','PROPOSAL_DECLINED','PROPOSAL_WITHDRAWN','ASSIGNMENT_CLOSED','APPOINTMENT_CREATED','APPOINTMENT_DETAILS_UPDATED','APPOINTMENT_CONFIRMED','APPOINTMENT_PUBLISHED','APPOINTMENT_SUPERSEDED','APPOINTMENT_CHANGE_REPORTED','APPOINTMENT_CHANGE_RESOLVED','APPOINTMENT_CHANGE_DISMISSED') not null");
        }
        try (var context = open(url)) {
            var requests = context.getBean(ServiceRequestRepository.class);
            assertEquals(2, requests.findAll().size());
            assertEquals("Misura storica senza catalogo", requests.findById(oldId).orElseThrow().getMisuraRichiesta());
            assertEquals(created, requests.findById(oldId).orElseThrow().getCreatedAt());
            assertEquals(measureId, requests.findById(newRequestId).orElseThrow().getMeasureId().orElseThrow());
            assertEquals("Misura successiva", requests.findById(newRequestId).orElseThrow().getMisuraRichiesta());
            Measure reloaded = context.getBean(MeasureRepository.class).findById(measureId).orElseThrow();
            assertEquals("Nome aggiornato", reloaded.name());
            assertFalse(reloaded.active());
            assertTrue(reloaded.remoteAllowed());
            assertEquals(1, reloaded.version());
            var territories = context.getBean(TerritoryRepository.class);
            assertEquals(Set.of("UPGRADE-B"), territories.adjacentCodes("UPGRADE-A"));
            assertEquals(Set.of("UPGRADE-A"), territories.adjacentCodes("UPGRADE-B"));
            assertEquals("UPGRADE-A", territories.findOptTerritory(organizationId).orElseThrow().municipalityCode());
            var offers = context.getBean(ProviderOfferRepository.class);
            var offer = offers.findById(offerId).orElseThrow();
            assertEquals(ProviderOfferStatus.APPROVED, offer.status());
            assertEquals(LocalTime.of(9, 0), offer.availability().getFirst().start());
            assertEquals(1, offers.history(offerId).size());
            var proposals = context.getBean(ProposalRepository.class);
            assertEquals(proposalId, proposals.findActive(newRequestId).orElseThrow().id());
            assertEquals(ProposalStatus.ACCEPTED, proposals.findById(proposalId).orElseThrow().status());
            assertEquals(1, proposals.findCycle(newRequestId).orElseThrow().number());
            assertEquals(List.of(1L, 2L), context.getBean(RequestEventRepository.class).findForRequest(newRequestId)
                    .stream().map(RequestEvent::sequence).toList());
            var appointments = context.getBean(AppointmentRepository.class);
            var appointment = appointments.findActive(newRequestId).orElseThrow();
            assertEquals(appointmentId, appointment.id());
            assertEquals(AppointmentStatus.PUBLISHED, appointment.status());
            assertEquals("Europe/Rome", appointment.zoneId());
            assertEquals("https://video.example.test/upgrade", appointment.details().videoUrl());
            assertEquals(created, appointment.confirmedAt());
            assertEquals(created, appointment.publishedAt());
            assertEquals(2L, appointment.version());
            assertEquals(appointmentId, appointments.findPublishedForOpt(organizationId).getFirst().id());
            assertEquals(changeId, appointments.findOpenChangesForRequest(newRequestId).getFirst().id());
            assertEquals(AppointmentChangeStatus.OPEN, appointments.findChange(changeId).orElseThrow().status());
            new TransactionTemplate(context.getBean(PlatformTransactionManager.class)).executeWithoutResult(transaction -> {
                var old = requests.findByIdForUpdate(oldId).orElseThrow();
                old.finish(it.picus.requests.domain.RequestStatus.ANNULLATA, created.plusSeconds(60));
                requests.save(old);
                var root = requests.findByIdForUpdate(newRequestId).orElseThrow();
                root.startProcessing();
                Instant verifiedAt = Instant.parse("2026-01-12T10:00:00Z");
                var current = appointments.findByIdForUpdate(appointmentId).orElseThrow();
                appointments.save(current.perform(verifiedAt, "banco"));
                var assignment = proposals.findByIdForUpdate(proposalId).orElseThrow();
                proposals.save(assignment.close(ProposalReason.REQUEST_COMPLETED, verifiedAt));
                var change = appointments.findChangeForUpdate(changeId).orElseThrow();
                appointments.saveChange(change.decide(AppointmentChangeStatus.DISMISSED, ChangeDecisionReason.NO_CHANGE_NEEDED, verifiedAt));
                root.finish(it.picus.requests.domain.RequestStatus.COMPLETATA, verifiedAt);
                requests.save(root);
                context.getBean(RequestEventRepository.class).append(RequestEvent.create(newRequestId,
                        RequestEventType.APPOINTMENT_PERFORMED, appointmentId, "banco", "BANCO", verifiedAt, "PERFORMANCE_VERIFIED"));
            });
        }
        try (var context = open(url)) {
            var requests = context.getBean(ServiceRequestRepository.class);
            assertEquals(it.picus.requests.domain.RequestStatus.ANNULLATA, requests.findById(oldId).orElseThrow().getStatus());
            assertEquals(it.picus.requests.domain.RequestStatus.COMPLETATA, requests.findById(newRequestId).orElseThrow().getStatus());
            var appointments = context.getBean(AppointmentRepository.class);
            assertTrue(appointments.findActive(newRequestId).isEmpty());
            var performed = appointments.findById(appointmentId).orElseThrow();
            assertEquals(AppointmentStatus.PERFORMED, performed.status());
            assertEquals(Instant.parse("2026-01-12T10:00:00Z"), performed.closure().recordedAt());
            assertEquals("banco", performed.closure().recordedBy());
            assertEquals(LifecycleReason.PERFORMANCE_VERIFIED, performed.closure().reason());
            assertEquals(List.of(appointmentId), appointments.findPerformed(Set.of(ProviderKind.OPT), organizationId,
                    LocalDate.of(2026, 1, 1), LocalDate.of(2026, 4, 1)).stream().map(Appointment::id).toList());
            assertEquals(ProposalStatus.CLOSED, context.getBean(ProposalRepository.class).findById(proposalId).orElseThrow().status());
            assertEquals(RequestEventType.APPOINTMENT_PERFORMED, context.getBean(RequestEventRepository.class).findForRequest(newRequestId).getLast().type());
        }
    }

    private ConfigurableApplicationContext open(String url) {
        return new SpringApplicationBuilder(DatabaseOnlyConfiguration.class)
                .web(WebApplicationType.NONE).bannerMode(Banner.Mode.OFF)
                .run("--spring.datasource.url=" + url, "--spring.datasource.username=sa",
                        "--spring.datasource.password=", "--spring.datasource.driver-class-name=org.h2.Driver",
                        "--spring.jpa.hibernate.ddl-auto=update", "--picus.catalog.demo-enabled=false",
                        "--logging.level.root=ERROR");
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EntityScan(basePackages = {"it.picus.catalog.infrastructure", "it.picus.requests.infrastructure", "it.picus.providers.infrastructure", "it.picus.territory.infrastructure"})
    @EnableJpaRepositories(basePackages = {"it.picus.catalog.infrastructure", "it.picus.requests.infrastructure", "it.picus.providers.infrastructure", "it.picus.territory.infrastructure"})
    @Import({JpaMeasureRepositoryAdapter.class, JpaServiceRequestRepositoryAdapter.class, ServiceRequestMapper.class,
            JpaProviderOfferRepositoryAdapter.class, JpaTerritoryRepositoryAdapter.class,
            JpaProposalRepositoryAdapter.class, JpaRequestEventRepositoryAdapter.class, JpaAppointmentRepositoryAdapter.class, JpaMeasureActivationHistoryRepositoryAdapter.class,
            CatalogClockConfiguration.class})
    static class DatabaseOnlyConfiguration {}
}
