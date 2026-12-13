package it.picus.providers.application;

import it.picus.catalog.api.MeasureLookup;
import it.picus.catalog.api.MeasureUnavailableException;
import it.picus.identity.api.*;
import it.picus.organizations.api.OrganizationLookup;
import it.picus.providers.api.*;
import it.picus.providers.domain.*;
import it.picus.territory.api.TerritoryLookup;
import java.time.Clock;
import java.util.*;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;

@Service
@Transactional(readOnly = true)
public class ProviderOfferService implements ProviderOfferUseCases, ProviderOfferLookup, ProviderOfferSelectionLookup,
        OptMeasureReportingLookup {
    private final ProviderOfferRepository repository;
    private final CurrentActorProvider actors;
    private final OrganizationLookup organizations;
    private final MeasureLookup measures;
    private final TerritoryLookup territories;
    private final Clock clock;
    public ProviderOfferService(ProviderOfferRepository repository, CurrentActorProvider actors,
            OrganizationLookup organizations, MeasureLookup measures, TerritoryLookup territories,
            @Qualifier("providerOfferClock") Clock clock) {
        this.repository = repository; this.actors = actors; this.organizations = organizations;
        this.measures = measures; this.territories = territories; this.clock = clock;
    }

    @Override @Transactional public ProviderOfferView submitOffer(ProviderOfferCommand command) {
        AuthenticatedActor actor = actor();
        UUID organizationId = requireOpt(actor);
        Objects.requireNonNull(command, "command");
        if (command.measureId() == null) throw new MeasureUnavailableException();
        ProviderOffer offer = ProviderOffer.submit(organizationId, command.measureId(), command.modes(),
                command.venue(), command.availability(), command.unavailability(), clock.instant());
        requireReady(offer);
        if (repository.findByOrganizationIdAndMeasureId(organizationId, offer.measureId()).isPresent()) {
            throw new ProviderOfferConflictException("Offerta gia presente: aggiorna quella esistente");
        }
        return view(saveWithEvent(offer, actor));
    }

    @Override @Transactional public ProviderOfferView updateMine(UUID offerId, long expectedVersion, ProviderOfferCommand command) {
        AuthenticatedActor actor = actor();
        UUID organizationId = requireOpt(actor);
        ProviderOffer current = requireOwned(offerId, organizationId);
        checkVersion(current, expectedVersion);
        Objects.requireNonNull(command, "command");
        if (!current.measureId().equals(command.measureId())) throw new IllegalArgumentException("La misura dell'offerta non puo cambiare");
        ProviderOffer next = current.resubmit(command.modes(), command.venue(), command.availability(), command.unavailability(), clock.instant());
        requireReady(next);
        return view(next == current ? current : saveWithEvent(next, actor));
    }

    @Override @Transactional public ProviderOfferView suspendMine(UUID offerId, long expectedVersion) {
        AuthenticatedActor actor = actor();
        ProviderOffer current = requireOwned(offerId, requireOpt(actor));
        checkVersion(current, expectedVersion);
        ProviderOffer next = current.decide(ProviderOfferStatus.SUSPENDED, actor.username(), OfferReviewReason.OPT_WITHDRAWAL, clock.instant());
        return view(next == current ? current : saveWithEvent(next, actor));
    }

    @Override public List<ProviderOfferView> listMine() {
        return repository.findByOrganizationId(requireOpt(actor())).stream().map(this::view).toList();
    }
    @Override public List<ProviderOfferView> listForBanco() {
        requireBanco();
        return repository.findAll().stream().map(this::view).toList();
    }
    @Override public ProviderOfferView getOffer(UUID offerId) { return view(requireVisible(offerId, actor())); }
    @Override public List<OfferEventView> getHistory(UUID offerId) {
        requireVisible(offerId, actor());
        return repository.history(offerId).stream().map(event -> new OfferEventView(event.id(), event.offerId(),
                event.offerVersion(), event.status(), event.actorUsername(), event.actorRole(), event.occurredAt(),
                Optional.ofNullable(event.reason()), event.approvedVersionRetained())).toList();
    }

    @Override @Transactional public ProviderOfferView approve(UUID offerId, long expectedVersion) {
        AuthenticatedActor actor = requireBanco();
        ProviderOffer current = requireOffer(offerId);
        checkVersion(current, expectedVersion);
        requireReady(current);
        return view(saveWithEvent(current.decide(ProviderOfferStatus.APPROVED, actor.username(), null, clock.instant()), actor));
    }
    @Override @Transactional public ProviderOfferView reject(UUID offerId, long expectedVersion, OfferReviewReason reason) {
        AuthenticatedActor actor = requireBanco();
        if (reason != OfferReviewReason.DETAILS_TO_REVIEW && reason != OfferReviewReason.CAPACITY_NOT_CONFIRMED) {
            throw new IllegalArgumentException("Motivo di rifiuto obbligatorio e pertinente");
        }
        ProviderOffer current = requireOffer(offerId);
        checkVersion(current, expectedVersion);
        boolean approvedVersionRetained = current.approvedVersion() != null;
        ProviderOffer next = current.decide(ProviderOfferStatus.REJECTED, actor.username(), reason, clock.instant());
        return view(saveWithEvent(next, actor, ProviderOfferStatus.REJECTED, reason, approvedVersionRetained));
    }
    @Override @Transactional public ProviderOfferView suspendForBanco(UUID offerId, long expectedVersion) {
        AuthenticatedActor actor = requireBanco();
        ProviderOffer current = requireOffer(offerId);
        checkVersion(current, expectedVersion);
        ProviderOffer next = current.decide(ProviderOfferStatus.SUSPENDED, actor.username(), OfferReviewReason.BANCO_SUSPENSION, clock.instant());
        return view(next == current ? current : saveWithEvent(next, actor));
    }

    @Override public List<ProviderOfferView> findEligibleForMeasure(UUID measureId) {
        Objects.requireNonNull(measureId, "measureId");
        return repository.findApprovedByMeasure(measureId).stream().filter(this::eligible)
                .map(this::selectionView).toList();
    }
    @Override public Optional<ProviderOfferView> findEligibleById(UUID offerId) {
        return repository.findById(Objects.requireNonNull(offerId, "offerId")).filter(this::eligible)
                .map(this::selectionView);
    }
    @Override @Transactional(propagation = Propagation.MANDATORY)
    public Optional<ProviderOfferView> lockEligible(UUID offerId) {
        return repository.findByIdForUpdate(Objects.requireNonNull(offerId, "offerId")).filter(this::eligible)
                .map(this::selectionView);
    }

    @Override public boolean wasApprovedDuring(UUID organizationId, UUID measureId,
            java.time.LocalDate fromInclusive, java.time.LocalDate toExclusive) {
        Objects.requireNonNull(organizationId, "organizationId"); Objects.requireNonNull(measureId, "measureId");
        Objects.requireNonNull(fromInclusive, "fromInclusive"); Objects.requireNonNull(toExclusive, "toExclusive");
        if (!toExclusive.isAfter(fromInclusive)) throw new IllegalArgumentException("Periodo non valido");
        var offer = repository.findByOrganizationIdAndMeasureId(organizationId, measureId);
        if (offer.isEmpty()) return false;
        var zone = java.time.ZoneId.of("Europe/Rome");
        var from = fromInclusive.atStartOfDay(zone).toInstant();
        var to = toExclusive.atStartOfDay(zone).toInstant();
        java.time.Instant approvedFrom = null;
        for (var event : repository.history(offer.get().id())) {
            if (!event.occurredAt().isBefore(to)) break;
            if (event.status() == ProviderOfferStatus.APPROVED && approvedFrom == null) {
                approvedFrom = event.occurredAt();
            } else if ((event.status() == ProviderOfferStatus.SUSPENDED
                    || (event.status() == ProviderOfferStatus.REJECTED && !event.approvedVersionRetained()))
                    && approvedFrom != null) {
                if (event.occurredAt().isAfter(from) && approvedFrom.isBefore(to)) return true;
                approvedFrom = null;
            }
        }
        return approvedFrom != null && approvedFrom.isBefore(to);
    }

    private ProviderOffer saveWithEvent(ProviderOffer offer, AuthenticatedActor actor) {
        return saveWithEvent(offer, actor, offer.status(), offer.reason(), false);
    }
    private ProviderOffer saveWithEvent(ProviderOffer offer, AuthenticatedActor actor,
            ProviderOfferStatus eventStatus, OfferReviewReason eventReason, boolean approvedVersionRetained) {
        try {
            ProviderOffer saved = repository.save(offer);
            repository.appendEvent(new ProviderOfferEvent(UUID.randomUUID(), saved.id(), saved.version(), eventStatus,
                    actor.username(), actor.role().name(), clock.instant(), eventReason, approvedVersionRetained));
            return saved;
        } catch (OptimisticLockingFailureException | DataIntegrityViolationException ex) {
            throw new ProviderOfferConflictException("Offerta modificata contemporaneamente: aggiorna i dati", ex);
        }
    }
    private void requireReady(ProviderOffer offer) {
        var measure = measures.findById(offer.measureId()).filter(value -> value.active()).orElseThrow(MeasureUnavailableException::new);
        if (offer.modes().contains(DeliveryMode.REMOTE) && !measure.remoteAllowed()) {
            throw new IllegalArgumentException("La misura non consente erogazione da remoto");
        }
        if (!organizations.existsById(offer.organizationId())) throw new IllegalArgumentException("OPT non riconosciuta");
        String code = territories.findOptMunicipalityCode(offer.organizationId())
                .orElseThrow(() -> new IllegalArgumentException("Comune OPT da configurare dal Banco"));
        if (territories.findMunicipality(code).isEmpty()) throw new IllegalArgumentException("Comune OPT non registrato");
    }
    private boolean eligible(ProviderOffer offer) {
        ProviderOffer approved = offer.approvedForSelection().orElse(null);
        if (approved == null || !organizations.existsById(approved.organizationId())) return false;
        var measure = measures.findById(approved.measureId());
        var code = territories.findOptMunicipalityCode(approved.organizationId());
        return measure.filter(value -> value.active()
                && (!approved.modes().contains(DeliveryMode.REMOTE) || value.remoteAllowed())).isPresent()
                && code.flatMap(territories::findMunicipality).isPresent();
    }
    private ProviderOfferView selectionView(ProviderOffer offer) {
        return view(offer.approvedForSelection().orElseThrow());
    }
    private ProviderOfferView view(ProviderOffer offer) {
        return new ProviderOfferView(offer.id(), offer.organizationId(), offer.measureId(),
                territories.findOptMunicipalityCode(offer.organizationId()), offer.modes(),
                offer.venue().isEmpty() ? Optional.empty() : Optional.of(offer.venue()), offer.availability(), offer.unavailability(),
                offer.status(), eligible(offer), offer.version(), offer.submittedAt(), Optional.ofNullable(offer.decidedAt()),
                Optional.ofNullable(offer.decidedBy()), Optional.ofNullable(offer.reason()));
    }
    private ProviderOffer requireOffer(UUID id) {
        if (id == null) throw new ProviderOfferNotFoundException();
        return repository.findById(id).orElseThrow(ProviderOfferNotFoundException::new);
    }
    private ProviderOffer requireOwned(UUID id, UUID organizationId) {
        ProviderOffer offer = requireOffer(id);
        if (!offer.organizationId().equals(organizationId)) throw new ProviderOfferNotFoundException();
        return offer;
    }
    private ProviderOffer requireVisible(UUID id, AuthenticatedActor actor) {
        if (actor.role() == ActorRole.BANCO) return requireOffer(id);
        return requireOwned(id, requireOpt(actor));
    }
    private void checkVersion(ProviderOffer offer, long version) {
        if (version < 0 || offer.version() == null || offer.version() != version) {
            throw new ProviderOfferConflictException("Offerta modificata: aggiorna i dati");
        }
    }
    private AuthenticatedActor actor() { return Objects.requireNonNull(actors.currentActor(), "currentActor"); }
    private AuthenticatedActor requireBanco() {
        AuthenticatedActor actor = actor();
        if (actor.role() != ActorRole.BANCO) throw new AccessDeniedException("Approvazione riservata al Banco");
        return actor;
    }
    private UUID requireOpt(AuthenticatedActor actor) {
        if (actor.role() != ActorRole.OPT) throw new AccessDeniedException("Operazione riservata alle OPT");
        UUID id = actor.organizationId().orElseThrow(() -> new AccessDeniedException("OPT non identificata"));
        if (!organizations.existsById(id)) throw new AccessDeniedException("OPT non riconosciuta");
        return id;
    }
}
