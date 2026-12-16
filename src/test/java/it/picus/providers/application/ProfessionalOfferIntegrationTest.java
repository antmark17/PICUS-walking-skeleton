package it.picus.providers.application;

import it.picus.catalog.application.DemoCatalogSeed;
import it.picus.identity.api.*;
import it.picus.matching.api.ProviderKind;
import it.picus.operators.api.*;
import it.picus.providers.api.*;
import it.picus.territory.application.DemoTerritorySeed;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@SpringBootTest
@Transactional
class ProfessionalOfferIntegrationTest {
    @Autowired ProfessionalOfferUseCases offers;
    @Autowired ProfessionalOfferLookup lookup;
    @Autowired ProfessionalOfferSelectionLookup selection;
    @MockitoBean CurrentActorProvider actors;
    @MockitoBean OperatorDirectory operators;
    private final UUID operatorId = UUID.randomUUID();

    @BeforeEach void prepare() {
        when(operators.findById(operatorId)).thenReturn(Optional.of(new OperatorSummary(operatorId, "Mario", "Rossi",
                OperatorType.INTERNO_BANCO, "mario@example.test", null, true, Optional.empty(), true)));
        operator();
    }

    @Test void personalAndRemoteOffersUseTypedIdentityAndBancoApproval() {
        var personal = offers.submitMine(command(ProviderKind.PROGRAM_OPERATOR));
        assertEquals(ProviderKind.PROGRAM_OPERATOR, personal.kind());
        assertEquals(operatorId, personal.operatorId());
        assertFalse(personal.eligible());
        banco();
        var remote = offers.registerRemoteForBanco(operatorId, command(ProviderKind.PICUS_REMOTE));
        assertNotEquals(personal.id(), remote.id());
        assertEquals(ProviderKind.PICUS_REMOTE, remote.kind());
        assertTrue(offers.approve(personal.id(), personal.version()).eligible());
        var approvedRemote = offers.approve(remote.id(), remote.version());
        assertTrue(approvedRemote.eligible());
        assertEquals(1, lookup.findEligibleForMeasure(DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT, ProviderKind.PROGRAM_OPERATOR).size());
        assertEquals(1, lookup.findEligibleForMeasure(DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT, ProviderKind.PICUS_REMOTE).size());
        assertEquals(List.of(ProviderOfferStatus.PENDING_APPROVAL, ProviderOfferStatus.APPROVED),
                offers.getHistory(approvedRemote.id()).stream().map(OfferEventView::status).toList());
    }

    @Test void inactiveOrExternalOptOperatorCannotOwnPersonalSupply() {
        when(operators.findById(operatorId)).thenReturn(Optional.of(new OperatorSummary(operatorId, "Mario", "Rossi",
                OperatorType.ESTERNO_OPT, "mario@example.test", null, true, Optional.of(UUID.randomUUID()), false)));
        assertThrows(IllegalArgumentException.class, () -> offers.submitMine(command(ProviderKind.PROGRAM_OPERATOR)));
        when(operators.findById(operatorId)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> offers.submitMine(command(ProviderKind.PROGRAM_OPERATOR)));
    }

    @Test void remoteIsBancoManagedAndStrictlyRemote() {
        assertThrows(AccessDeniedException.class, () -> offers.registerRemoteForBanco(operatorId, command(ProviderKind.PICUS_REMOTE)));
        banco();
        assertThrows(IllegalArgumentException.class, () -> offers.registerRemoteForBanco(operatorId,
                new ProfessionalOfferCommand(DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT, null,
                        Set.of(DeliveryMode.IN_PERSON), "Sede", slots(), List.of())));
        assertThrows(IllegalArgumentException.class, () -> offers.registerRemoteForBanco(operatorId,
                new ProfessionalOfferCommand(DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT, DemoTerritorySeed.CENTRE,
                        Set.of(DeliveryMode.REMOTE), null, slots(), List.of())));
    }

    @Test void professionalCalendarLocksAllKindsForSamePerson() {
        offers.submitMine(command(ProviderKind.PROGRAM_OPERATOR));
        banco(); offers.registerRemoteForBanco(operatorId, command(ProviderKind.PICUS_REMOTE));
        assertDoesNotThrow(() -> selection.lockCalendar(operatorId));
    }
    @Test void uniquenessVersionsOwnershipAndReapprovalAreEnforced() {
        var pending = offers.submitMine(command(ProviderKind.PROGRAM_OPERATOR));
        assertThrows(ProviderOfferConflictException.class, () -> offers.submitMine(command(ProviderKind.PROGRAM_OPERATOR)));
        banco(); var approved = offers.approve(pending.id(), pending.version());
        operator();
        var changed = offers.updateMine(approved.id(), approved.version(), new ProfessionalOfferCommand(
                approved.measureId(), DemoTerritorySeed.NEIGHBOR, Set.of(DeliveryMode.IN_PERSON), "Nuova sede",
                slots(), List.of()));
        assertEquals(ProviderOfferStatus.PENDING_APPROVAL, changed.status());
        assertTrue(changed.eligible(), "La versione professionale approvata deve restare operativa");
        assertEquals(DemoTerritorySeed.CENTRE, lookup.findEligibleById(changed.id()).orElseThrow()
                .municipalityCode().orElseThrow());
        assertEquals(approved.version(), lookup.findEligibleById(changed.id()).orElseThrow().version());
        banco();
        assertThrows(ProviderOfferConflictException.class, () -> offers.approve(changed.id(), approved.version()));
        assertTrue(offers.approve(changed.id(), changed.version()).eligible());
        UUID other = UUID.randomUUID();
        when(operators.findById(other)).thenReturn(Optional.of(new OperatorSummary(other, "Altro", "Operatore",
                OperatorType.INTERNO_BANCO, "other@example.test", null, true, Optional.empty(), true)));
        when(actors.currentActor()).thenReturn(new AuthenticatedActor("other", ActorRole.OPERATORE,
                Optional.empty(), Optional.of(other)));
        assertThrows(ProviderOfferNotFoundException.class,
                () -> offers.updateMine(changed.id(), changed.version(), command(ProviderKind.PROGRAM_OPERATOR)));
    }

    @Test void rejectedProfessionalRevisionRestoresApprovedDetails() {
        var pending = offers.submitMine(command(ProviderKind.PROGRAM_OPERATOR));
        banco(); var approved = offers.approve(pending.id(), pending.version());
        operator(); var revision = offers.updateMine(approved.id(), approved.version(), new ProfessionalOfferCommand(
                approved.measureId(), DemoTerritorySeed.NEIGHBOR, Set.of(DeliveryMode.IN_PERSON), "Nuova sede",
                slots(), List.of()));
        banco(); var restored = offers.reject(revision.id(), revision.version(), OfferReviewReason.CAPACITY_NOT_CONFIRMED);

        assertEquals(ProviderOfferStatus.APPROVED, restored.status());
        assertTrue(restored.version() > revision.version(), "Persistence version must advance after rejection");
        assertEquals(DemoTerritorySeed.CENTRE, restored.municipalityCode().orElseThrow());
        assertEquals("Sede professionista", restored.venue().orElseThrow());
        assertTrue(lookup.findEligibleById(restored.id()).isPresent());
        assertEquals(approved.version(), lookup.findEligibleById(restored.id()).orElseThrow().version());
        var rejection = offers.getHistory(restored.id()).getLast();
        assertEquals(ProviderOfferStatus.REJECTED, rejection.status());
        assertTrue(rejection.approvedVersionRetained());
        assertEquals(OfferReviewReason.CAPACITY_NOT_CONFIRMED, rejection.reason().orElseThrow());
    }

    private ProfessionalOfferCommand command(ProviderKind kind) {
        return new ProfessionalOfferCommand(DemoCatalogSeed.PSYCHOLOGICAL_SUPPORT,
                kind == ProviderKind.PROGRAM_OPERATOR ? DemoTerritorySeed.CENTRE : null,
                Set.of(kind == ProviderKind.PICUS_REMOTE ? DeliveryMode.REMOTE : DeliveryMode.IN_PERSON),
                kind == ProviderKind.PROGRAM_OPERATOR ? "Sede professionista" : null, slots(), List.of());
    }
    private List<WeeklyAvailability> slots() {
        return List.of(new WeeklyAvailability(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(13, 0)));
    }
    private void operator() { when(actors.currentActor()).thenReturn(new AuthenticatedActor("operator", ActorRole.OPERATORE,
            Optional.empty(), Optional.of(operatorId))); }
    private void banco() { when(actors.currentActor()).thenReturn(new AuthenticatedActor("banco", ActorRole.BANCO, Optional.empty())); }
}
