package it.picus.requests.application;

import it.picus.matching.api.*;
import it.picus.organizations.domain.DemoOrganizationIds;
import it.picus.organizations.api.OrganizationLookup;
import it.picus.territory.api.TerritoryUseCases;
import it.picus.providers.api.*;
import it.picus.requests.api.*;
import it.picus.requests.domain.RequestStatus;
import it.picus.territory.application.DemoTerritorySeed;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.doReturn;

@SpringBootTest
@Transactional
class AppointmentFlowIntegrationTest extends AbstractAppointmentScenario {
    @Autowired MatchingUseCases matching;
    @Autowired AppointmentWorkloadLookup workload;
    @MockitoSpyBean OrganizationLookup organizations;
    @Autowired TerritoryUseCases territories;
    private UUID registerThirdOpt() {
        UUID id = UUID.randomUUID();
        doReturn(true).when(organizations).existsById(id);
        banco(); territories.assignOptMunicipality(id, null, DemoTerritorySeed.CENTRE);
        return id;
    }


    @Test void providerConfirmsBeforeBancoPublishesAndRequesterCannotSeeDraftDetails() {
        var created = create(first, inPerson(10, 11)).appointment();
        assertEquals(AppointmentStatus.PENDING_CONFIRMATION, created.status());
        optA();
        assertTrue(appointments.listPublishedMine().isEmpty());
        assertThrows(AppointmentNotFoundException.class, () -> appointments.getPublished(created.id()));
        assertThrows(AppointmentNotFoundException.class, () -> appointments.getAssigned(created.id()));
        banco();
        assertThrows(AppointmentConflictException.class, () -> appointments.publish(created.id(), created.version()));
        assertThrows(AccessDeniedException.class, () -> appointments.confirm(created.id(), created.version()));
        optB(); var confirmed = appointments.confirm(created.id(), created.version());
        assertEquals(AppointmentStatus.CONFIRMED, confirmed.status());
        assertEquals(created.id(), appointments.listAssigned().getFirst().id());
        assertThrows(AccessDeniedException.class, () -> appointments.publish(confirmed.id(), confirmed.version()));
        optA(); assertThrows(AppointmentNotFoundException.class, () -> appointments.getPublished(confirmed.id()));
        banco(); var published = appointments.publish(confirmed.id(), confirmed.version()).appointment();
        assertEquals(AppointmentStatus.PUBLISHED, published.status());
        assertEquals(RequestStatus.IN_ELABORAZIONE, requests.getForBanco(first.requestId()).status());
        optA(); var visible = appointments.getPublished(published.id());
        assertEquals("Sede dimostrativa", visible.details().venue());
        assertEquals(1, appointments.listPublishedMine().size());
        assertThrows(AppointmentConflictException.class, () -> { banco(); appointments.publish(published.id(), published.version()); });
    }
    @Test void chosenPositionIsPersistedSharedWithTheRequesterAndExportDoesNotChangeTheAppointment() {
        var base = inPerson(10, 11);
        var here = new AppointmentPosition(40.68, 14.76, true);
        var created = create(first, new AppointmentDetails(base.date(), base.startTime(), base.endTime(), base.mode(),
                base.municipalityCode(), base.venue(), base.contactName(), base.contactPhone(), null, here)).appointment();
        assertEquals(here, appointments.getForBanco(created.id()).appointment().details().position());
        optB(); var confirmed = appointments.confirm(created.id(), created.version());
        banco(); var published = appointments.publish(confirmed.id(), confirmed.version()).appointment();
        optA(); assertEquals(here, appointments.getPublished(created.id()).details().position());
        var controller = new it.picus.requests.web.AppointmentCalendarController(appointments);
        var file = controller.forOpt(created.id());
        assertTrue(new String(file.getBody(), java.nio.charset.StandardCharsets.UTF_8).contains("BEGIN:VEVENT"));
        assertEquals("text/calendar; charset=UTF-8", file.getHeaders().getFirst("Content-Type"));
        opt(java.util.UUID.randomUUID());
        assertThrows(org.springframework.security.access.AccessDeniedException.class, () -> controller.forOpt(created.id()), "OPT estranea");
        banco(); assertEquals(published, appointments.getForBanco(created.id()).appointment());
    }
    @Test void editsBeforeConfirmationUseVersioningAndAfterConfirmationCreateNewVersion() {
        var draft = create(first, remote(10, 11)).appointment();
        var edited = appointments.updateDetails(draft.id(), draft.version(), remote(11, 12)).appointment();
        assertEquals(draft.id(), edited.id()); assertTrue(edited.version() > draft.version());
        optB(); assertThrows(AppointmentConflictException.class, () -> appointments.confirm(draft.id(), draft.version()));
        var confirmed = appointments.confirm(edited.id(), edited.version());
        banco(); var replacement = appointments.updateDetails(confirmed.id(), confirmed.version(), remote(14, 15)).appointment();
        assertNotEquals(confirmed.id(), replacement.id());
        assertEquals(confirmed.id(), replacement.predecessorId().orElseThrow());
        assertEquals(AppointmentStatus.PENDING_CONFIRMATION, replacement.status());
        assertEquals(AppointmentStatus.SUPERSEDED, appointments.getForBanco(confirmed.id()).appointment().status());
        optB(); assertThrows(AppointmentConflictException.class, () -> appointments.confirm(confirmed.id(), confirmed.version()));
        var reconfirmed = appointments.confirm(replacement.id(), replacement.version());
        banco(); assertEquals(AppointmentStatus.PUBLISHED, appointments.publish(reconfirmed.id(), reconfirmed.version()).appointment().status());
    }
    @Test void publishedHistoryStaysVisibleButReplacementDetailsStayPrivateUntilRepublished() {
        var created = create(first, remote(10, 11)).appointment();
        optB(); var confirmed = appointments.confirm(created.id(), created.version());
        banco(); var published = appointments.publish(confirmed.id(), confirmed.version()).appointment();
        var replacement = appointments.updateDetails(published.id(), published.version(), remote(14, 15)).appointment();
        optA();
        assertEquals(AppointmentStatus.SUPERSEDED, appointments.getPublished(published.id()).status());
        assertEquals(LocalTime.of(10, 0), appointments.getPublished(published.id()).details().startTime());
        assertThrows(AppointmentNotFoundException.class, () -> appointments.getPublished(replacement.id()));
        assertEquals(1, appointments.listPublishedMine().size());
    }
    @Test void acceptedCurrentAssignmentAndSingleActiveAppointmentAreMandatory() {
        assertThrows(AppointmentConflictException.class, () -> appointments.create(first.requestId(), new CreateAppointmentCommand(UUID.randomUUID(), remote(10, 11))));
        var created = create(first, remote(10, 11)).appointment();
        assertThrows(AppointmentConflictException.class, () -> create(first, remote(12, 13)));
        optA();
        assertThrows(AccessDeniedException.class, () -> create(first, remote(12, 13)));
        assertThrows(AccessDeniedException.class, () -> appointments.updateDetails(created.id(), created.version(), remote(12, 13)));
        assertThrows(AccessDeniedException.class, () -> appointments.getForBanco(created.id()));
    }
    @Test void datesModesTownAndAvailabilityAreCheckedWithoutInventingEndTime() {
        assertThrows(IllegalArgumentException.class, () -> create(first, remote(8, 10)));
        assertThrows(IllegalArgumentException.class, () -> create(first, new AppointmentDetails(day.plusDays(1), LocalTime.of(10, 0), LocalTime.of(11, 0),
                DeliveryMode.REMOTE, null, null, null, null, "https://video.example.test")));
        assertThrows(IllegalArgumentException.class, () -> create(first, new AppointmentDetails(day, LocalTime.of(10, 0), LocalTime.of(11, 0),
                DeliveryMode.IN_PERSON, "UNKNOWN", "Sede", "Referente demo", "1234567", null)));
        var result = create(first, remote(10, null));
        assertNull(result.appointment().details().endTime());
        assertTrue(result.warnings().stream().anyMatch(warning -> warning.code() == AppointmentWarning.Code.END_TIME_UNSPECIFIED));
        var provider = new ProviderKey(ProviderKind.OPT, DemoOrganizationIds.OPT_B);
        assertFalse(workload.activeAssignedAppointments(Set.of(provider), day.atTime(11, 0).atZone(ZoneId.of("Europe/Rome")).toInstant()).containsKey(provider));
    }
    @Test void overlappingAppointmentsAcrossDifferentMeasuresAreWarnedButAllowed() {
        var firstAppointment = create(first, remote(10, 12)).appointment();
        Scenario second = scenario(DemoOrganizationIds.OPT_B, DemoOrganizationIds.OPT_A);
        var result = create(second, remote(11, 13));
        assertTrue(result.warnings().stream().anyMatch(warning -> warning.code() == AppointmentWarning.Code.PROVIDER_OVERLAP
                && warning.otherAppointmentId().orElseThrow().equals(firstAppointment.id())));
        var provider = new ProviderKey(ProviderKind.OPT, DemoOrganizationIds.OPT_B);
        assertEquals(2, workload.activeAssignedAppointments(Set.of(provider), day.minusDays(1).atStartOfDay(ZoneId.of("Europe/Rome")).toInstant()).get(provider));
        var candidates = matching.findCandidates(first.requestId());
        assertEquals(2, candidates.candidates().getFirst().activeAppointmentLoad().orElseThrow());
        assertFalse(candidates.missingDependencies().contains(MatchingDependency.PROVIDER_WORKLOAD));
    }
    @Test void publishedAppointmentRemainsConfirmableEvenIfGeneralOfferChangesLater() {
        var created = create(first, remote(10, 11)).appointment();
        optB(); offers.updateMine(first.offer().id(), first.offer().version(), new ProviderOfferCommand(first.measureId(), Set.of(DeliveryMode.REMOTE), null,
                List.of(new WeeklyAvailability(DayOfWeek.MONDAY, LocalTime.of(14, 0), LocalTime.of(17, 0))), List.of()));
        var confirmed = appointments.confirm(created.id(), created.version());
        banco(); assertEquals(AppointmentStatus.PUBLISHED, appointments.publish(confirmed.id(), confirmed.version()).appointment().status());
    }
    @Test void signalsDoNotCancelAndBancoCanReviseOrDismissWithAudit() {
        var created = create(first, remote(10, 11)).appointment();
        optA(); assertThrows(AppointmentNotFoundException.class, () -> appointments.signalChange(created.id(), created.version(), AppointmentChangeType.RESCHEDULE, AppointmentChangeReason.SCHEDULE_ISSUE));
        optB(); var change = appointments.signalChange(created.id(), created.version(), AppointmentChangeType.RESCHEDULE, AppointmentChangeReason.SCHEDULE_ISSUE);
        assertEquals(change.id(), appointments.signalChange(created.id(), created.version(), AppointmentChangeType.RESCHEDULE, AppointmentChangeReason.SCHEDULE_ISSUE).id());
        assertEquals(1, appointments.listMyChanges(created.id()).size());
        banco();
        assertEquals(AppointmentStatus.PENDING_CONFIRMATION, appointments.getForBanco(created.id()).appointment().status());
        var revised = appointments.reviseForChange(change.id(), change.version(), created.version(), remote(14, 15)).appointment();
        assertEquals(AppointmentChangeStatus.RESOLVED, appointments.listChangesForBanco(created.id()).getFirst().status());
        optB(); var another = appointments.signalChange(revised.id(), revised.version(), AppointmentChangeType.CANCEL, AppointmentChangeReason.OPT_WITHDRAWAL);
        banco(); var dismissed = appointments.dismissChange(another.id(), another.version(), ChangeDecisionReason.NO_CHANGE_NEEDED);
        assertEquals(AppointmentChangeStatus.DISMISSED, dismissed.status());
        assertEquals(AppointmentStatus.PENDING_CONFIRMATION, appointments.getForBanco(revised.id()).appointment().status());
    }
    @Test void requesterCanSignalUsingPublishedVersionWithoutChangingAppointmentStatus() {
        var created = create(first, remote(10, 11)).appointment();
        optB(); var confirmed = appointments.confirm(created.id(), created.version());
        banco(); var published = appointments.publish(confirmed.id(), confirmed.version()).appointment();
        optA(); var visible = appointments.getPublished(published.id());
        assertEquals(published.version(), visible.version());
        var signal = appointments.signalChange(visible.id(), visible.version(),
                AppointmentChangeType.RESCHEDULE, AppointmentChangeReason.SCHEDULE_ISSUE);
        assertEquals(AppointmentChangeStatus.OPEN, signal.status());
        assertEquals(signal.id(), appointments.listMyChanges(visible.id()).getFirst().id());
        banco();
        assertEquals(AppointmentStatus.PUBLISHED, appointments.getForBanco(visible.id()).appointment().status());
        assertEquals(signal.id(), appointments.listChangesForBanco(visible.id()).getFirst().id());
    }
    @Test void unrelatedKnownOptCannotReadConfirmOrSignalAnotherAppointment() {
        UUID otherOpt = registerThirdOpt();
        Scenario other = scenario(DemoOrganizationIds.OPT_A, otherOpt);
        var created = create(other, remote(10, 11)).appointment();
        optA(); var confirmed = appointments.confirm(created.id(), created.version());
        banco(); var published = appointments.publish(confirmed.id(), confirmed.version()).appointment();
        optB();
        assertThrows(AppointmentNotFoundException.class, () -> appointments.getAssigned(published.id()));
        assertThrows(AppointmentNotFoundException.class, () -> appointments.getPublished(published.id()));
        assertThrows(AppointmentNotFoundException.class, () -> appointments.confirm(published.id(), published.version()));
        assertThrows(AppointmentNotFoundException.class, () -> appointments.signalChange(published.id(), published.version(), AppointmentChangeType.CANCEL, AppointmentChangeReason.OPT_WITHDRAWAL));
        assertTrue(appointments.listPublishedMine().isEmpty());
    }

    @Test void reschedulingPendingAppointmentPreservesPredecessor() {
        var created = create(first, remote(10, 11)).appointment();

        optB();
        var change = appointments.signalChange(
                created.id(),
                created.version(),
                AppointmentChangeType.RESCHEDULE,
                AppointmentChangeReason.SCHEDULE_ISSUE);

        banco();

        var revised = appointments.reviseForChange(
                change.id(),
                change.version(),
                created.version(),
                remote(14, 15)).appointment();

        assertNotEquals(created.id(), revised.id());
        assertEquals(created.id(), revised.predecessorId().orElseThrow());

        var previous = appointments.getForBanco(created.id()).appointment();

        assertEquals(AppointmentStatus.SUPERSEDED, previous.status());
        assertEquals(created.details(), previous.details());
        assertEquals(AppointmentStatus.PENDING_CONFIRMATION, revised.status());
        assertEquals(LocalTime.of(14, 0), revised.details().startTime());

        assertEquals(AppointmentChangeStatus.RESOLVED,
                appointments.listChangesForBanco(created.id()).getFirst().status());

        assertThrows(AppointmentConflictException.class,
                () -> create(first, remote(15, 16)));

        assertThrows(AppointmentConflictException.class,
                () -> appointments.publish(revised.id(), revised.version()));

        optB();
        var confirmed = appointments.confirm(revised.id(), revised.version());

        banco();
        var published = appointments.publish(
                confirmed.id(), confirmed.version()).appointment();

        assertEquals(AppointmentStatus.PUBLISHED, published.status());
    }
}
