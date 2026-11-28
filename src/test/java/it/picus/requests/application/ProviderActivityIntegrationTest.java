package it.picus.requests.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import it.picus.catalog.api.MeasureCommand;
import it.picus.matching.api.ProposalRecipient;
import it.picus.organizations.domain.DemoOrganizationIds;
import it.picus.requests.api.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Transactional
class ProviderActivityIntegrationTest extends AbstractLifecycleScenario {
    @Autowired ProviderActivityUseCases activities;
    @Autowired CompletedActivityLookup completed;
    @Autowired RequestReadUseCases reads;
    @Autowired ObjectMapper json;
    private ActivityPeriod period() { return new ActivityPeriod(day, day.plusDays(1)); }
    private ProposalRecipient provider() { return new ProposalRecipient(ProposalRecipient.Type.OPT_ORGANIZATION, DemoOrganizationIds.OPT_B); }

    @Test void returnsOnlyVerifiedPerformanceWithStableMeasureSnapshotAndMinimalReadOnlyDto() throws Exception {
        var published = published(); assertTrue(activities.listForBanco(provider(), period()).isEmpty());
        afterAppointment(); lifecycle.confirmPerformed(published.id(), published.version(), true);
        var before = reads.getForBanco(first.requestId());
        var measure = catalog.listForBanco().stream().filter(value -> value.id().equals(first.measureId())).findFirst().orElseThrow();
        catalog.updateMeasure(measure.id(), measure.version(), new MeasureCommand("Nome nuovo " + UUID.randomUUID(), "Descrizione modificata", true));
        var result = activities.listForBanco(provider(), period()); assertEquals(1, result.size());
        var activity = result.getFirst();
        assertEquals(published.id(), activity.appointmentId()); assertEquals(first.requestId(), activity.requestId());
        assertEquals(published.measureName(), activity.measureName());
        assertEquals(Optional.of(Duration.ofHours(1)), activity.duration());
        assertEquals(Optional.of(DemoOrganizationIds.OPT_A), activity.requestingOptId());
        assertEquals(time.get(), activity.verifiedAt()); assertTrue(activity.municipalityCode().isEmpty());
        String serialized = json.writeValueAsString(activity);
        for (var field : List.of("videoUrl", "contactName", "contactPhone", "venue", "closedBy", "actorUsername")) assertFalse(serialized.contains(field));
        assertEquals(before, reads.getForBanco(first.requestId()));
        assertThrows(UnsupportedOperationException.class, result::clear);
    }
    @Test void periodUsesServiceDateWithInclusiveStartExclusiveEndRatherThanVerificationDate() {
        var published = published();
        time.set(day.plusMonths(2).atStartOfDay(ZoneId.of("Europe/Rome")).toInstant());
        lifecycle.confirmPerformed(published.id(), published.version(), true);
        assertEquals(1, activities.listForBanco(provider(), new ActivityPeriod(day, day.plusDays(1))).size());
        assertTrue(activities.listForBanco(provider(), new ActivityPeriod(day.minusDays(1), day)).isEmpty());
        assertTrue(activities.listForBanco(provider(), new ActivityPeriod(day.plusDays(1), day.plusDays(2))).isEmpty());
        var requester = new ProposalRecipient(ProposalRecipient.Type.OPT_ORGANIZATION, DemoOrganizationIds.OPT_A);
        assertTrue(activities.listForBanco(requester, period()).isEmpty());
    }
    @Test void absentEndMeansUnknownDurationAndInPersonKeepsMunicipality() {
        var pending = create(first, remote(10, null)).appointment();
        optB(); var confirmed = appointments.confirm(pending.id(), pending.version()); banco();
        var published = appointments.publish(confirmed.id(), confirmed.version()).appointment(); afterAppointment();
        lifecycle.confirmPerformed(published.id(), published.version(), true);
        var activity = activities.listForBanco(provider(), period()).getFirst();
        assertTrue(activity.endTime().isEmpty()); assertTrue(activity.duration().isEmpty());
        var second = scenario(DemoOrganizationIds.OPT_B, DemoOrganizationIds.OPT_A);
        var presence = create(second, inPerson(14, 15)).appointment(); optB();
        var confirmedPresence = appointments.confirm(presence.id(), presence.version()); banco();
        var publishedPresence = appointments.publish(confirmedPresence.id(), confirmedPresence.version()).appointment(); atTime(16, 0);
        lifecycle.confirmPerformed(publishedPresence.id(), publishedPresence.version(), true);
        var presentActivity = activities.listForBanco(provider(), period()).stream().filter(a -> a.appointmentId().equals(presence.id())).findFirst().orElseThrow();
        assertTrue(presentActivity.municipalityCode().isPresent()); assertTrue(presentActivity.municipalityName().isPresent());
    }
    @Test void ownershipUsesProviderIdentityAndOptCannotImpersonateAnOperatorWithSameUuid() {
        var published = published(); afterAppointment(); lifecycle.confirmPerformed(published.id(), published.version(), true);
        optA(); assertTrue(activities.listMine(period()).isEmpty());
        assertThrows(AccessDeniedException.class, () -> activities.listForBanco(provider(), period()));
        assertThrows(AccessDeniedException.class, () -> activities.workloadForBanco(provider()));
        assertThrows(AccessDeniedException.class, () -> completed.listForOperator(DemoOrganizationIds.OPT_B, day, day.plusDays(1)));
        optB(); assertEquals(1, activities.listMine(period()).size());
        assertThrows(AccessDeniedException.class, () -> completed.listForOperator(DemoOrganizationIds.OPT_B, day, day.plusDays(1)));
        banco(); assertTrue(completed.listForOperator(DemoOrganizationIds.OPT_B, day, day.plusDays(1)).isEmpty());
        assertThrows(AccessDeniedException.class, () -> activities.listMine(period()));
    }
    @Test void workloadIsCurrentDerivedFromActorAndUnknownEndIsNotConvertedToZero() {
        var pending = create(first, remote(10, null)).appointment();
        optB(); var future = activities.myWorkload();
        assertEquals(provider(), future.recipient()); assertEquals(time.get(), future.calculatedAt());
        assertEquals(1, future.activeAppointments().orElseThrow());
        atTime(10, 30); assertTrue(activities.myWorkload().activeAppointments().isEmpty());
        var confirmed = appointments.confirm(pending.id(), pending.version()); banco();
        var published = appointments.publish(confirmed.id(), confirmed.version()).appointment(); afterAppointment();
        lifecycle.confirmPerformed(published.id(), published.version(), true);
        assertEquals(0, activities.workloadForBanco(provider()).activeAppointments().orElseThrow());
        optA(); assertEquals(0, activities.myWorkload().activeAppointments().orElseThrow());
    }
    @Test void cancelledAndSupersededAppointmentsNeverEnterReporting() {
        var old = published(); var next = appointments.updateDetails(old.id(), old.version(), remote(14, 15)).appointment();
        assertTrue(activities.listForBanco(provider(), period()).isEmpty());
        lifecycle.cancelAppointment(next.id(), next.version(), LifecycleReason.SCHEDULE_REPLAN);
        assertTrue(activities.listForBanco(provider(), period()).isEmpty());
        assertEquals(AppointmentStatus.SUPERSEDED, appointments.getForBanco(old.id()).appointment().status());
    }
}
