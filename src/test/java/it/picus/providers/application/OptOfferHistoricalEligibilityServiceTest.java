package it.picus.providers.application;

import it.picus.catalog.application.MeasureValidityService;
import it.picus.catalog.domain.MeasureActivationEvent;
import it.picus.catalog.domain.MeasureActivationHistoryRepository;

import it.picus.identity.api.*;
import it.picus.organizations.api.OrganizationLookup;

import it.picus.providers.api.ProviderOfferStatus;
import it.picus.providers.domain.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.security.access.AccessDeniedException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OptOfferHistoricalEligibilityServiceTest {

    private final UUID optA = UUID.randomUUID();

    private final UUID optB = UUID.randomUUID();

    private final UUID measureId = UUID.randomUUID();

    private final UUID offerId = UUID.randomUUID();

    private final ProviderOfferRepository offers =
            mock(ProviderOfferRepository.class);

    private final MeasureActivationHistoryRepository measures =
            mock(MeasureActivationHistoryRepository.class);

    private final CurrentActorProvider actors =
            mock(CurrentActorProvider.class);

    private final OrganizationLookup organizations =
            mock(OrganizationLookup.class);

    private final Clock clock =
            Clock.fixed(
                    Instant.parse("2027-01-01T00:00:00Z"),
                    ZoneOffset.UTC
            );

    private final MeasureValidityService measureValidity =
            new MeasureValidityService(
                    measures,
                    clock
            );

    private final OptOfferHistoricalEligibilityService service =
            new OptOfferHistoricalEligibilityService(
                    offers,
                    measureValidity,
                    actors,
                    organizations,
                    clock
            );

    @BeforeEach
    void setUp() {

        loginOpt(optA);

        when(organizations.existsById(optA))
                .thenReturn(true);

        when(organizations.existsById(optB))
                .thenReturn(true);

        measureEvents(
                measureEvent(
                        0,
                        true,
                        "2026-07-01T00:00:00Z"
                )
        );
    }

    // TEST 1 - Offerta approvata e misura attiva

    @Test
    void acceptsApprovedOfferWithActiveMeasure() {

        offerEvents(
                offerEvent(
                        0,
                        ProviderOfferStatus.PENDING_APPROVAL,
                        "2026-07-01T00:00:00Z"
                ),
                offerEvent(
                        1,
                        ProviderOfferStatus.APPROVED,
                        "2026-07-10T00:00:00Z"
                )
        );

        assertTrue(q3());
    }

    // TEST 2 - Sospensione successiva

    @Test
    void preservesValidityBeforeSuspension() {

        offerEvents(
                offerEvent(
                        0,
                        ProviderOfferStatus.PENDING_APPROVAL,
                        "2026-07-01T00:00:00Z"
                ),
                offerEvent(
                        1,
                        ProviderOfferStatus.APPROVED,
                        "2026-07-10T00:00:00Z"
                ),
                offerEvent(
                        2,
                        ProviderOfferStatus.SUSPENDED,
                        "2026-10-01T00:00:00Z"
                )
        );

        assertTrue(q3());

        assertFalse(q4());
    }

    // TEST 3 - Misura disattivata successivamente

    @Test
    void preservesValidityBeforeMeasureDeactivation() {

        offerEvents(
                offerEvent(
                        0,
                        ProviderOfferStatus.PENDING_APPROVAL,
                        "2026-07-01T00:00:00Z"
                ),
                offerEvent(
                        1,
                        ProviderOfferStatus.APPROVED,
                        "2026-07-10T00:00:00Z"
                )
        );

        measureEvents(
                measureEvent(
                        0,
                        true,
                        "2026-07-01T00:00:00Z"
                ),
                measureEvent(
                        1,
                        false,
                        "2026-10-01T00:00:00Z"
                )
        );

        assertTrue(q3());

        assertFalse(q4());
    }

    // TEST 4 - Nessuna sovrapposizione temporale

    @Test
    void rejectsNonOverlappingValidity() {

        measureEvents(
                measureEvent(
                        0,
                        true,
                        "2026-07-01T00:00:00Z"
                ),
                measureEvent(
                        1,
                        false,
                        "2026-08-01T00:00:00Z"
                )
        );

        offerEvents(
                offerEvent(
                        0,
                        ProviderOfferStatus.PENDING_APPROVAL,
                        "2026-07-01T00:00:00Z"
                ),
                offerEvent(
                        1,
                        ProviderOfferStatus.APPROVED,
                        "2026-08-01T00:00:00Z"
                )
        );

        assertFalse(q3());
    }

    // TEST 5 - Offerta mai approvata

    @Test
    void rejectsPendingOrRejectedOffers() {

        offerEvents(
                offerEvent(
                        0,
                        ProviderOfferStatus.PENDING_APPROVAL,
                        "2026-07-01T00:00:00Z"
                )
        );

        assertFalse(q3());

        offerEvents(
                offerEvent(
                        0,
                        ProviderOfferStatus.PENDING_APPROVAL,
                        "2026-07-01T00:00:00Z"
                ),
                offerEvent(
                        1,
                        ProviderOfferStatus.REJECTED,
                        "2026-07-10T00:00:00Z"
                )
        );

        assertFalse(q3());
    }

    // TEST 6 - Riapprovazione dopo nuova presentazione

    @Test
    void supportsReapprovalWithoutCountingSuspendedPeriod() {

        offerEvents(
                offerEvent(
                        0,
                        ProviderOfferStatus.PENDING_APPROVAL,
                        "2026-07-01T00:00:00Z"
                ),
                offerEvent(
                        1,
                        ProviderOfferStatus.APPROVED,
                        "2026-07-10T00:00:00Z"
                ),
                offerEvent(
                        2,
                        ProviderOfferStatus.SUSPENDED,
                        "2026-08-01T00:00:00Z"
                ),
                offerEvent(
                        3,
                        ProviderOfferStatus.PENDING_APPROVAL,
                        "2026-08-15T00:00:00Z"
                ),
                offerEvent(
                        4,
                        ProviderOfferStatus.APPROVED,
                        "2026-09-01T00:00:00Z"
                )
        );

        assertTrue(q3());

        assertFalse(
                eligible(
                        optA,
                        "2026-08-01T00:00:00Z",
                        "2026-09-01T00:00:00Z"
                )
        );

        assertTrue(
                eligible(
                        optA,
                        "2026-09-01T00:00:00Z",
                        "2026-10-01T00:00:00Z"
                )
        );
    }

    @Test
    void pendingRevisionDoesNotInterruptPreviouslyApprovedEligibility() {

        offerEvents(
                offerEvent(0, ProviderOfferStatus.PENDING_APPROVAL, "2026-07-01T00:00:00Z"),
                offerEvent(1, ProviderOfferStatus.APPROVED, "2026-07-10T00:00:00Z"),
                offerEvent(2, ProviderOfferStatus.PENDING_APPROVAL, "2026-08-01T00:00:00Z")
        );

        assertTrue(eligible(optA, "2026-08-15T00:00:00Z", "2026-09-01T00:00:00Z"));
    }

    @Test
    void rejectedRevisionKeepsHistoricalEligibilityWhenApprovedVersionWasRetained() {

        offerEvents(
                offerEvent(0, ProviderOfferStatus.PENDING_APPROVAL, "2026-07-01T00:00:00Z"),
                offerEvent(1, ProviderOfferStatus.APPROVED, "2026-07-10T00:00:00Z"),
                offerEvent(2, ProviderOfferStatus.PENDING_APPROVAL, "2026-08-01T00:00:00Z"),
                offerEvent(3, ProviderOfferStatus.REJECTED, "2026-08-10T00:00:00Z", true)
        );

        assertTrue(eligible(optA, "2026-08-15T00:00:00Z", "2026-09-01T00:00:00Z"));
    }

    // TEST 7 - Nessuna offerta disponibile

    @Test
    void rejectsMissingOffer() {

        when(offers.findByOrganizationIdAndMeasureId(
                optA,
                measureId
        )).thenReturn(Optional.empty());

        assertFalse(q3());
    }

    // TEST 8 - Storico offerta incompleto

    @Test
    void rejectsIncompleteOfferHistory() {

        offerEvents(
                offerEvent(
                        0,
                        ProviderOfferStatus.PENDING_APPROVAL,
                        "2026-07-01T00:00:00Z"
                ),
                offerEvent(
                        2,
                        ProviderOfferStatus.APPROVED,
                        "2026-07-10T00:00:00Z"
                )
        );

        assertThrows(
                IllegalStateException.class,
                this::q3
        );
    }

    // TEST 9 - Ownership tra OPT

    @Test
    void deniesAccessToAnotherOrganization() {

        assertThrows(
                AccessDeniedException.class,
                () -> eligible(
                        optB,
                        "2026-07-01T00:00:00Z",
                        "2026-10-01T00:00:00Z"
                )
        );

        verifyNoInteractions(offers);
    }

    // TEST 10 - Autorizzazioni Banco e Operatore

    @Test
    void allowsBancoButDeniesOperator() {

        offerEvents(
                offerEvent(
                        0,
                        ProviderOfferStatus.PENDING_APPROVAL,
                        "2026-07-01T00:00:00Z"
                ),
                offerEvent(
                        1,
                        ProviderOfferStatus.APPROVED,
                        "2026-07-10T00:00:00Z"
                )
        );

        when(actors.currentActor()).thenReturn(
                new AuthenticatedActor(
                        "banco",
                        ActorRole.BANCO,
                        Optional.empty(),
                        Optional.empty()
                )
        );

        assertTrue(q3());

        when(actors.currentActor()).thenReturn(
                new AuthenticatedActor(
                        "operator",
                        ActorRole.OPERATORE,
                        Optional.empty(),
                        Optional.of(UUID.randomUUID())
                )
        );

        assertThrows(
                AccessDeniedException.class,
                this::q3
        );
    }

    // =============================================
    // METODI DI SUPPORTO
    // =============================================

    private boolean q3() {

        return eligible(
                optA,
                "2026-07-01T00:00:00Z",
                "2026-10-01T00:00:00Z"
        );
    }

    private boolean q4() {

        return eligible(
                optA,
                "2026-10-01T00:00:00Z",
                "2027-01-01T00:00:00Z"
        );
    }

    private boolean eligible(
            UUID organizationId,
            String from,
            String to
    ) {

        return service.wasEligibleDuring(
                organizationId,
                measureId,
                Instant.parse(from),
                Instant.parse(to)
        );
    }

    private void loginOpt(UUID organizationId) {

        when(actors.currentActor()).thenReturn(
                new AuthenticatedActor(
                        "opt",
                        ActorRole.OPT,
                        Optional.of(organizationId),
                        Optional.empty()
                )
        );
    }

    private void offerEvents(
            ProviderOfferEvent... events
    ) {

        List<ProviderOfferEvent> history =
                List.of(events);

        ProviderOfferEvent last =
                history.getLast();

        ProviderOffer offer =
                mock(ProviderOffer.class);

        when(offer.id()).thenReturn(offerId);

        when(offer.organizationId()).thenReturn(optA);

        when(offer.measureId()).thenReturn(measureId);

        when(offer.version()).thenReturn(
                last.offerVersion()
        );

        when(offer.status()).thenReturn(
                last.approvedVersionRetained() ? ProviderOfferStatus.APPROVED : last.status()
        );

        when(offers.findByOrganizationIdAndMeasureId(
                optA,
                measureId
        )).thenReturn(Optional.of(offer));

        when(offers.history(offerId))
                .thenReturn(history);
    }

    private ProviderOfferEvent offerEvent(
            long version,
            ProviderOfferStatus status,
            String occurredAt
    ) {

        return offerEvent(version, status, occurredAt, false);
    }

    private ProviderOfferEvent offerEvent(
            long version,
            ProviderOfferStatus status,
            String occurredAt,
            boolean approvedVersionRetained
    ) {

        return new ProviderOfferEvent(
                UUID.randomUUID(),
                offerId,
                version,
                status,
                "test",
                "BANCO",
                Instant.parse(occurredAt),
                null,
                approvedVersionRetained
        );
    }

    private void measureEvents(
            MeasureActivationEvent... events
    ) {

        when(measures.history(measureId))
                .thenReturn(List.of(events));
    }

    private MeasureActivationEvent measureEvent(
            long version,
            boolean active,
            String observedAt
    ) {

        return MeasureActivationEvent.recordState(
                measureId,
                version,
                active,
                Instant.parse(observedAt)
        );
    }
}
