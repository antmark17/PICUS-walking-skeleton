package it.picus.providers.application;

import it.picus.catalog.api.MeasureValidityLookup;

import it.picus.identity.api.ActorRole;
import it.picus.identity.api.AuthenticatedActor;
import it.picus.identity.api.CurrentActorProvider;

import it.picus.organizations.api.OrganizationLookup;

import it.picus.providers.api.OptOfferHistoricalEligibilityLookup;
import it.picus.providers.api.ProviderOfferStatus;

import it.picus.providers.domain.ProviderOffer;
import it.picus.providers.domain.ProviderOfferEvent;
import it.picus.providers.domain.ProviderOfferRepository;

import java.time.Clock;
import java.time.Instant;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Verifica la validita storica delle offerte OPT
 * ai fini della rendicontazione trimestrale.
 *
 * Non utilizza l'idoneita corrente del matching
 * come prova della validita passata.
 */
@Service
@Transactional(readOnly = true)
public class OptOfferHistoricalEligibilityService
        implements OptOfferHistoricalEligibilityLookup {

    private final ProviderOfferRepository repository;

    private final MeasureValidityLookup measureValidity;

    private final CurrentActorProvider actors;

    private final OrganizationLookup organizations;

    private final Clock clock;

    public OptOfferHistoricalEligibilityService(

            ProviderOfferRepository repository,

            MeasureValidityLookup measureValidity,

            CurrentActorProvider actors,

            OrganizationLookup organizations,

            @Qualifier("providerOfferClock") Clock clock

    ) {

        this.repository = repository;

        this.measureValidity = measureValidity;

        this.actors = actors;

        this.organizations = organizations;

        this.clock = clock;
    }

    @Override
    public boolean wasEligibleDuring(

            UUID organizationId,

            UUID measureId,

            Instant fromInclusive,

            Instant toExclusive

    ) {

        Objects.requireNonNull(
                organizationId,
                "organizationId");

        Objects.requireNonNull(
                measureId,
                "measureId");

        Objects.requireNonNull(
                fromInclusive,
                "fromInclusive");

        Objects.requireNonNull(
                toExclusive,
                "toExclusive");

        requireAuthorizedOrganization(
                organizationId);

        if (!fromInclusive.isBefore(toExclusive)) {

            throw new IllegalArgumentException(
                    "Intervallo temporale non valido");
        }

        if (!organizations.existsById(organizationId)) {

            return false;
        }

        Instant effectiveEnd = earlier(toExclusive, clock.instant());

        if (!fromInclusive.isBefore(effectiveEnd)) {

            return false;
        }

        var offer = repository
                .findByOrganizationIdAndMeasureId(
                        organizationId,
                        measureId);

        if (offer.isEmpty()) {

            return false;
        }

        ProviderOffer current = offer.orElseThrow();

        if (!organizationId.equals(
                current.organizationId())

                || !measureId.equals(
                        current.measureId())) {

            throw new IllegalStateException(
                    "Offerta incoerente con la ricerca");
        }

        List<ProviderOfferEvent> history = repository.history(current.id());

        if (history.isEmpty()) {

            return false;
        }

        validateHistory(
                current,
                history);

        // Una proposta di modifica PENDING non interrompe la versione gia
        // approvata. Soltanto sospensione o rifiuto dell'offerta iniziale
        // chiudono l'intervallo; una nuova APPROVED lo apre o lo conferma.
        Instant approvedFrom = null;
        for (ProviderOfferEvent event : history) {
            if (event.status() == ProviderOfferStatus.APPROVED) {
                if (approvedFrom == null) approvedFrom = event.occurredAt();
                continue;
            }
            if ((event.status() == ProviderOfferStatus.SUSPENDED
                    || (event.status() == ProviderOfferStatus.REJECTED && !event.approvedVersionRetained()))
                    && approvedFrom != null) {
                if (overlapsActiveMeasure(measureId, approvedFrom, event.occurredAt(), fromInclusive, effectiveEnd)) {
                    return true;
                }
                approvedFrom = null;
            }
        }
        if (approvedFrom != null
                && overlapsActiveMeasure(measureId, approvedFrom, effectiveEnd, fromInclusive, effectiveEnd)) {
            return true;
        }

        return false;
    }

    private boolean overlapsActiveMeasure(UUID measureId, Instant approvedFrom, Instant approvedUntil,
            Instant requestedFrom, Instant requestedUntil) {
        Instant overlapStart = later(approvedFrom, requestedFrom);
        Instant overlapEnd = earlier(approvedUntil, requestedUntil);
        return overlapStart.isBefore(overlapEnd)
                && measureValidity.wasActiveDuring(measureId, overlapStart, overlapEnd);
    }

    // =============================================
    // CONTROLLO OWNERSHIP E AUTORIZZAZIONE
    // =============================================

    private void requireAuthorizedOrganization(
            UUID organizationId) {

        AuthenticatedActor actor = actors.currentActor();

        if (actor == null) {

            throw new AccessDeniedException(
                    "Attore non autenticato");
        }

        if (actor.role() == ActorRole.BANCO) {

            return;
        }

        if (actor.role() != ActorRole.OPT) {

            throw new AccessDeniedException(
                    "Consultazione non consentita");
        }

        UUID authenticatedOrganization = actor.organizationId()
                .orElseThrow(
                        () -> new AccessDeniedException(
                                "OPT non identificata"));

        if (!authenticatedOrganization.equals(
                organizationId)) {

            throw new AccessDeniedException(
                    "Offerte riservate alla OPT proprietaria");
        }
    }

    // =============================================
    // VALIDAZIONE STORICO OFFERTE
    // =============================================

    private void validateHistory(
            ProviderOffer offer,
            List<ProviderOfferEvent> history) {

        for (int i = 0; i < history.size(); i++) {

            ProviderOfferEvent current = history.get(i);

            if (!offer.id().equals(current.offerId())

                    || current.offerVersion() < 0

                    || current.status() == null

                    || current.occurredAt() == null) {

                throw new IllegalStateException(
                        "Evento offerta non valido");
            }

            if (i == 0 && current.offerVersion() != 0) {

                throw new IllegalStateException(
                        "Storico iniziale dell'offerta mancante");
            }

            if (i > 0) {

                ProviderOfferEvent previous = history.get(i - 1);

                if (current.offerVersion() != previous.offerVersion() + 1

                        || current.occurredAt()
                                .isBefore(previous.occurredAt())) {

                    throw new IllegalStateException(
                            "Storico offerta incompleto o incoerente");
                }
            }
        }

        ProviderOfferEvent last = history.getLast();

        boolean retainedRevisionRejection = last.status() == ProviderOfferStatus.REJECTED
                && last.approvedVersionRetained()
                && offer.status() == ProviderOfferStatus.APPROVED;

        if (offer.version() == null

                || last.offerVersion() != offer.version()

                || (last.status() != offer.status() && !retainedRevisionRejection)) {

            throw new IllegalStateException(
                    "Storico offerta non allineato allo stato persistito");
        }
    }
    // =============================================
    // SUPPORTO INTERVALLI TEMPORALI
    // =============================================

    private static Instant earlier(
            Instant first,
            Instant second) {

        return first.isBefore(second)
                ? first
                : second;
    }

    private static Instant later(
            Instant first,
            Instant second) {

        return first.isAfter(second)
                ? first
                : second;
    }
}
